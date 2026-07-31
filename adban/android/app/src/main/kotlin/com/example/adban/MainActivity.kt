package com.example.adban

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        // 注册 ADBan 无障碍桥接插件
        flutterEngine.plugins.add(AccessibilityBridgePlugin())
    }
}
