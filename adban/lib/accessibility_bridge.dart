import 'package:flutter/services.dart';

/// 无障碍服务状态快照。
class AccessibilityStatus {
  /// 系统设置中本服务是否已被用户开启。
  final bool serviceEnabled;

  /// App 内总开关是否处于「启用」状态。
  final bool masterEnabled;

  /// 是否仍受电池优化约束（true 表示会被系统限制后台运行）。
  final bool batteryOptimized;

  const AccessibilityStatus({
    required this.serviceEnabled,
    required this.masterEnabled,
    required this.batteryOptimized,
  });

  factory AccessibilityStatus.fromMap(Map<dynamic, dynamic> map) {
    return AccessibilityStatus(
      serviceEnabled: map['serviceEnabled'] as bool? ?? false,
      masterEnabled: map['masterEnabled'] as bool? ?? true,
      batteryOptimized: map['batteryOptimized'] as bool? ?? true,
    );
  }
}

/// 与原生侧 `AccessibilityBridgePlugin` 通信的封装。
class AccessibilityBridge {
  static const _channel = MethodChannel('adban/accessibility');

  static Future<AccessibilityStatus> getStatus() async {
    final result = await _channel.invokeMethod<Map>('getStatus');
    if (result == null) {
      return const AccessibilityStatus(
        serviceEnabled: false,
        masterEnabled: true,
        batteryOptimized: true,
      );
    }
    return AccessibilityStatus.fromMap(result);
  }

  static Future<bool> isServiceEnabled() async {
    return (await _channel.invokeMethod<bool>('isServiceEnabled')) ?? false;
  }

  static Future<void> setMasterEnabled(bool enabled) async {
    await _channel.invokeMethod<void>('setMasterEnabled', {'enabled': enabled});
  }

  static Future<void> openAccessibilitySettings() async {
    await _channel.invokeMethod<void>('openAccessibilitySettings');
  }

  static Future<bool> isIgnoringBatteryOptimizations() async {
    return (await _channel.invokeMethod<bool>('isIgnoringBatteryOptimizations')) ??
        false;
  }

  static Future<void> requestIgnoreBatteryOptimizations() async {
    await _channel.invokeMethod<void>('requestIgnoreBatteryOptimizations');
  }
}
