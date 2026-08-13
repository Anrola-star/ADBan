package com.example.adban

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.LinkedList
import java.util.regex.Pattern

/**
 * ADBan 无障碍服务。
 *
 * 运行在独立进程 `:adban`（见 AndroidManifest 中 `android:process=":adban"`），
 * 这样关闭 Flutter UI 进程不会影响本服务，实现常驻。
 *
 * 设计要点：
 * - 监听前台窗口变化（TYPE_WINDOW_STATE_CHANGED）与窗口内容变化
 *   （TYPE_WINDOW_CONTENT_CHANGED）。
 * - 当前台应用切换时，开启一个为期 [ACTIVE_WINDOW_MS] 毫秒的「活跃监测窗口」，
 *   在此窗口内主动扫描无障碍节点树，查找「跳过 / Skip / 关闭广告」按钮并自动点击。
 * - 活跃窗口之外，对内容变化事件直接 return，保持静默以降低 CPU 与电量占用。
 * - 成功点击后进入 [COOLDOWN_MS] 冷却，避免对同一按钮重复点击。
 * - 总开关状态保存在 [masterEnabled] 静态字段，由 [MASTER_CHANGED广播]
 *   实时更新（跨进程），并在 [onServiceConnected] 时从 SharedPreferences 读取初始值。
 */
class AdBanAccessibilityService : AccessibilityService() {

    companion object {
        /** 前台应用切换后的「活跃监测窗口」时长（毫秒）。 */
        private const val ACTIVE_WINDOW_MS = 8000L

        /** 成功点击后的冷却时长（毫秒），避免重复点击。 */
        private const val COOLDOWN_MS = 1500L

        /**
         * 跳过按钮文本匹配模式（不区分大小写）。
         * 覆盖：跳过、跳过 03、跳过广告、skip、skip ad、关闭广告 等。
         */
        private val SKIP_PATTERN: Pattern = Pattern.compile(
            "(?i).*(跳过|skip|关闭广告).*"
        )

        /** 总开关的内存状态（由广播实时更新，跨进程共享）。 */
        @Volatile
        var masterEnabled: Boolean = true
    }

    @Volatile private var currentPackage: String? = null
    @Volatile private var monitorUntilMs: Long = 0L
    @Volatile private var cooldownUntilMs: Long = 0L

    /** 接收主进程发来的总开关变更广播。 */
    private val masterReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AccessibilityBridge.ACTION_MASTER_CHANGED) {
                masterEnabled = intent.getBooleanExtra(
                    AccessibilityBridge.EXTRA_ENABLED, true
                )
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 从 SharedPreferences 读取初始值（跨进程首次读取会从磁盘加载）
        masterEnabled = AccessibilityBridge.isMasterEnabled(this)
        // 注册广播接收器，监听总开关变更
        val filter = IntentFilter(AccessibilityBridge.ACTION_MASTER_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(masterReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(masterReceiver, filter)
        }
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        try {
            unregisterReceiver(masterReceiver)
        } catch (_: Exception) {
            // 未注册时忽略
        }
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {
        // 系统中断时无需处理
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        // 总开关关闭时静默
        if (!masterEnabled) return

        val packageName = event.packageName?.toString() ?: return
        // 忽略本应用自身的窗口（注意：这里是包名与自身包名比较，不能写成 packageName == packageName）
        if (packageName == this.packageName) return

        val now = System.currentTimeMillis()
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                // 前台包名变化：开启活跃监测窗口
                if (packageName != currentPackage) {
                    currentPackage = packageName
                    monitorUntilMs = now + ACTIVE_WINDOW_MS
                    cooldownUntilMs = 0L
                }
                // 部分开屏广告在 window state 变化时已可见，立即尝试一次
                tryScanAndClick(now)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // 仅在活跃窗口内处理内容变化，平时静默降低占用
                if (now > monitorUntilMs) return
                tryScanAndClick(now)
            }
        }
    }

    /** 在活跃窗口内扫描并点击跳过按钮。 */
    private fun tryScanAndClick(now: Long) {
        if (now < cooldownUntilMs) return
        val root = rootInActiveWindow ?: return
        val target = findSkipNode(root) ?: return
        if (performClick(target)) {
            cooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS
        }
    }

    /** BFS 遍历节点树，返回首个匹配「跳过/Skip」文本的节点。 */
    private fun findSkipNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = LinkedList<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.poll()
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val candidate = if (text.isNotEmpty()) text else desc
            if (candidate.isNotEmpty() && SKIP_PATTERN.matcher(candidate).matches()) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    /**
     * 执行点击：优先对节点本身或其可点击祖先执行 ACTION_CLICK；
     * 若整条链都不可点击，则回退到在节点中心做手势点击。
     */
    private fun performClick(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable) {
                return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            n = n.parent
        }
        return dispatchGestureTap(node)
    }

    /** 在节点屏幕中心位置执行一次手势点击（API 24+）。 */
    private fun dispatchGestureTap(node: AccessibilityNodeInfo): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val cx = rect.exactCenterX()
        val cy = rect.exactCenterY()
        val path = Path().apply {
            moveTo(cx, cy)
            lineTo(cx + 1f, cy)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 50L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }
}
