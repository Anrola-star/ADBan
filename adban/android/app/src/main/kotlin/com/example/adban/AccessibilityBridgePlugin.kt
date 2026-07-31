package com.example.adban

import android.content.Context
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * 把 [AccessibilityBridge] 暴露给 Flutter 侧的 MethodChannel 插件。
 *
 * 方法：
 * - getStatus -> {serviceEnabled, masterEnabled, batteryOptimized}
 * - isServiceEnabled -> bool
 * - setMasterEnabled(enabled: bool) -> bool
 * - openAccessibilitySettings -> bool
 * - isIgnoringBatteryOptimizations -> bool
 * - requestIgnoreBatteryOptimizations -> bool
 *
 * 注意：不再暴露 `running` 字段。服务运行在独立进程 `:adban`，
 * 主进程无法可靠查询其运行态，改以系统设置中的启用状态为准。
 */
class AccessibilityBridgePlugin : FlutterPlugin, MethodChannel.MethodCallHandler {

    private var context: Context? = null
    private var channel: MethodChannel? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        context = binding.applicationContext
        channel = MethodChannel(binding.binaryMessenger, CHANNEL_NAME).also {
            it.setMethodCallHandler(this)
        }
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val ctx = context ?: run {
            result.error("no_context", "Application context is null", null)
            return
        }
        when (call.method) {
            "getStatus" -> {
                val serviceEnabled = AccessibilityBridge.isServiceEnabled(ctx)
                val map = mapOf(
                    "serviceEnabled" to serviceEnabled,
                    "masterEnabled" to AccessibilityBridge.isMasterEnabled(ctx),
                    "batteryOptimized" to !AccessibilityBridge.isIgnoringBatteryOptimizations(ctx)
                )
                result.success(map)
            }
            "isServiceEnabled" ->
                result.success(AccessibilityBridge.isServiceEnabled(ctx))
            "setMasterEnabled" -> {
                val enabled = call.argument<Boolean>("enabled") ?: false
                AccessibilityBridge.setMasterEnabled(ctx, enabled)
                result.success(true)
            }
            "openAccessibilitySettings" -> {
                AccessibilityBridge.openAccessibilitySettings(ctx)
                result.success(true)
            }
            "isIgnoringBatteryOptimizations" ->
                result.success(AccessibilityBridge.isIgnoringBatteryOptimizations(ctx))
            "requestIgnoreBatteryOptimizations" -> {
                AccessibilityBridge.requestIgnoreBatteryOptimizations(ctx)
                result.success(true)
            }
            else -> result.notImplemented()
        }
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel?.setMethodCallHandler(null)
        channel = null
        context = null
    }

    private companion object {
        const val CHANNEL_NAME = "adban/accessibility"
    }
}
