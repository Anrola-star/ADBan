package com.example.adban

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils

/**
 * Flutter ↔ Native 之间的桥接工具。
 *
 * 注意：无障碍服务运行在独立进程 `:adban` 中，与 Flutter UI（主进程）不共享
 * SharedPreferences 内存缓存。因此总开关的更新通过两条路径同步：
 * 1. 写入 SharedPreferences（供服务进程启动时读取初始值）
 * 2. 发送广播（供正在运行的服务进程实时更新内存中的开关状态）
 */
object AccessibilityBridge {
    private const val PREFS_NAME = "adban_prefs"
    private const val KEY_MASTER_ENABLED = "master_enabled"

    /** 总开关变更广播 action。 */
    const val ACTION_MASTER_CHANGED = "com.example.adban.MASTER_CHANGED"
    const val EXTRA_ENABLED = "enabled"

    /** 默认开启：用户授权服务后即生效。 */
    fun isMasterEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MASTER_ENABLED, true)
    }

    fun setMasterEnabled(context: Context, enabled: Boolean) {
        // 1. 持久化：供服务进程下次启动时读取
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MASTER_ENABLED, enabled)
            .apply()
        // 2. 广播：通知正在运行的服务进程（独立进程）实时更新
        val intent = Intent(ACTION_MASTER_CHANGED).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_ENABLED, enabled)
        }
        context.sendBroadcast(intent)
    }

    /** 检查系统设置中本服务是否已被启用。 */
    fun isServiceEnabled(context: Context): Boolean {
        val expected = "${context.packageName}/${AdBanAccessibilityService::class.java.name}"
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        for (entry in splitter) {
            if (entry.equals(expected, ignoreCase = true)) return true
            // 兼容某些系统返回的简短类名形式
            if (entry.endsWith("/${AdBanAccessibilityService::class.java.simpleName}", ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    /** 跳转到系统无障碍设置页。 */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** 当前 App 是否已加入电池优化白名单。 */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** 弹出系统弹窗申请加入电池优化白名单，避免后台服务被杀死。 */
    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
