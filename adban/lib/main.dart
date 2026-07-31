import 'package:flutter/material.dart';

import 'accessibility_bridge.dart';

void main() {
  runApp(const MainApp());
}

class MainApp extends StatefulWidget {
  const MainApp({super.key});

  @override
  State<MainApp> createState() => _MainAppState();
}

class _MainAppState extends State<MainApp> with WidgetsBindingObserver {
  AccessibilityStatus _status = const AccessibilityStatus(
    serviceEnabled: false,
    masterEnabled: true,
    batteryOptimized: true,
  );
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refresh();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  /// 从系统设置返回时刷新状态。
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _refresh();
    }
  }

  Future<void> _refresh() async {
    final status = await AccessibilityBridge.getStatus();
    if (!mounted) return;
    setState(() {
      _status = status;
      _loading = false;
    });
  }

  Future<void> _toggleMaster(bool value) async {
    await AccessibilityBridge.setMasterEnabled(value);
    await _refresh();
  }

  Future<void> _openSettings() async {
    await AccessibilityBridge.openAccessibilitySettings();
  }

  Future<void> _requestBatteryOptimization() async {
    await AccessibilityBridge.requestIgnoreBatteryOptimizations();
  }

  @override
  Widget build(BuildContext context) {
    final serviceOk = _status.serviceEnabled;
    final masterOn = _status.masterEnabled;

    return MaterialApp(
      title: 'ADBan',
      theme: ThemeData(
        colorSchemeSeed: const Color(0xFF2196F3),
        useMaterial3: true,
      ),
      home: Scaffold(
        backgroundColor: const Color(0xFFF6F7F9),
        appBar: AppBar(title: const Text('ADBan · 广告跳过')),
        body: RefreshIndicator(
          onRefresh: _refresh,
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              _statusCard(serviceOk, masterOn),
              const SizedBox(height: 16),
              if (!serviceOk) _permissionCard(),
              if (!serviceOk) const SizedBox(height: 16),
              if (serviceOk && _status.batteryOptimized) _batteryCard(),
              if (serviceOk && _status.batteryOptimized)
                const SizedBox(height: 16),
              _settingsCard(serviceOk, masterOn),
              const SizedBox(height: 16),
              _infoCard(),
            ],
          ),
        ),
      ),
    );
  }

  Widget _statusCard(bool serviceOk, bool masterOn) {
    final color = serviceOk
        ? (masterOn ? const Color(0xFF4CAF50) : const Color(0xFFFFA726))
        : const Color(0xFF9E9E9E);
    final label = serviceOk
        ? (masterOn ? '运行中 · 拦截中' : '已开启 · 已暂停')
        : '未开启';
    final sub = serviceOk
        ? (masterOn ? '前台应用启动后 8 秒内将自动跳过广告' : '总开关已关闭，不会执行点击')
        : '请前往系统设置开启无障碍服务';

    return Card(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Row(
          children: [
            Container(
              width: 12,
              height: 12,
              decoration: BoxDecoration(color: color, shape: BoxShape.circle),
            ),
            const SizedBox(width: 16),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _loading ? '加载中…' : label,
                    style: const TextStyle(
                      fontSize: 18,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(sub, style: const TextStyle(color: Colors.black54)),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _permissionCard() {
    return Card(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              '开启无障碍服务',
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 8),
            const Text(
              'ADBan 需要无障碍权限来检测并点击其他应用中的「跳过」按钮。\n'
              '点击下方按钮，在系统列表中找到「ADBan」并开启。\n'
              '服务运行在独立进程，关闭本 App 不会停止它。',
              style: TextStyle(color: Colors.black54, height: 1.5),
            ),
            const SizedBox(height: 12),
            FilledButton.icon(
              onPressed: _openSettings,
              icon: const Icon(Icons.accessibility_new),
              label: const Text('前往开启'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _batteryCard() {
    return Card(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      color: const Color(0xFFFFF8E1),
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Row(
              children: [
                Icon(Icons.battery_alert, color: Color(0xFFFFA726)),
                SizedBox(width: 8),
                Text(
                  '建议关闭电池优化',
                  style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
                ),
              ],
            ),
            const SizedBox(height: 8),
            const Text(
              '部分手机系统会因电池优化在后台杀死无障碍服务进程。\n'
              '建议将 ADBan 加入电池优化白名单以保证常驻。',
              style: TextStyle(color: Colors.black54, height: 1.5),
            ),
            const SizedBox(height: 12),
            FilledButton.tonalIcon(
              onPressed: _requestBatteryOptimization,
              icon: const Icon(Icons.power_settings_new),
              label: const Text('申请加入白名单'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _settingsCard(bool serviceOk, bool masterOn) {
    return Card(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              '总开关',
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
            ),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('启用广告跳过'),
              subtitle: Text(masterOn ? '已启用' : '已暂停'),
              value: masterOn,
              onChanged: serviceOk ? _toggleMaster : null,
            ),
            if (!serviceOk)
              Padding(
                padding: const EdgeInsets.only(top: 4),
                child: Text(
                  '服务未开启，开关暂时不可用',
                  style: TextStyle(color: Colors.red.shade400, fontSize: 12),
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _infoCard() {
    return Card(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      child: const Padding(
        padding: EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              '工作原理',
              style: TextStyle(fontSize: 14, fontWeight: FontWeight.w600),
            ),
            SizedBox(height: 8),
            Text(
              '· 服务运行在独立进程 :adban，关闭 App 不影响其运行\n'
              '· 仅在前台应用切换后的前 8 秒内主动扫描「跳过」按钮\n'
              '· 平时静默，不消耗 CPU\n'
              '· 检测到「跳过 / Skip / 关闭广告」按钮时自动点击\n'
              '· 点击后 1.5 秒冷却，避免重复点击\n'
              '· 不会收集或上传任何数据，纯本地运行',
              style: TextStyle(color: Colors.black54, height: 1.6),
            ),
          ],
        ),
      ),
    );
  }
}
