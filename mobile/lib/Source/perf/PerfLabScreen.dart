// Đường dẫn: lib/Source/perf/PerfLabScreen.dart
//
// MÀN HÌNH "HIỆU NĂNG & DEMO" (vào từ Cài đặt)
//  1. Sinh / xóa dữ liệu demo trên server (hàng nghìn phòng, người thuê, hóa đơn, log thẻ).
//  2. Bật/tắt bảng FPS-RAM nổi.
//  3. Bật/tắt TỪNG kỹ thuật tối ưu để so sánh trước/sau.
//  4. Mở bài đo TRÊN APP THẬT (tắt hẳn app rồi bật lại, dữ liệu thật từ server) – RealCompareScreen.
//     Đã bỏ các bài đo dùng dữ liệu tự sinh (danh sách ảo, feed demo, ảnh demo, T1–T8).
//  5. Phiên ghi ● REC trên bảng FPS -> copy dán vào báo cáo.

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:flutter/services.dart';
import 'package:qlpt_frontend/Source/api/Demo/DemoAPI.dart';
import 'package:qlpt_frontend/Source/api/SyncedApi.dart';
import 'package:qlpt_frontend/Source/cache/AppCacheManager.dart';
import 'package:qlpt_frontend/Source/security/Security.dart';
import 'package:qlpt_frontend/Source/scr/widgets/TopToast.dart';

import 'real/RealCompareScreen.dart';
import 'PerfFlags.dart';
import 'PerfMonitor.dart';
import 'PerfOverlay.dart';

class PerfLabScreen extends StatefulWidget {
  const PerfLabScreen({super.key});

  @override
  State<PerfLabScreen> createState() => _PerfLabScreenState();
}

class _PerfLabScreenState extends State<PerfLabScreen> {
  static final List<String> _results = []; // Giữ khi đóng/mở lại màn hình
  static DemoScale _scale = DemoScale.medium;

  bool _isLandlord = false;
  Map<String, dynamic>? _stats;
  String? _statsError;
  String? _busy; // Mô tả việc đang chạy

  @override
  void initState() {
    super.initState();
    Security.getRole().then((r) {
      if (!mounted) return;
      setState(() => _isLandlord = (r ?? '').toUpperCase().contains('LANDLORD'));
      if (_isLandlord) _loadStats();
    });
  }

  // ============================ Dữ liệu demo ============================
  Future<void> _loadStats() async {
    try {
      final s = await DemoAPI.stats();
      if (mounted)
        setState(() {
          _stats = s;
          _statsError = null;
        });
    } catch (e) {
      if (mounted) setState(() => _statsError = e.toString().replaceAll('Exception: ', ''));
    }
  }

  Future<void> _run(String label, Future<void> Function() job) async {
    if (_busy != null) return;
    setState(() => _busy = label);
    try {
      await job();
    } catch (e) {
      _addResult('Lỗi – $label: ${e.toString().replaceAll('Exception: ', '')}');
    } finally {
      if (mounted) setState(() => _busy = null);
    }
  }

  void _addResult(String text) {
    final time = DateTime.now().toString().substring(11, 19);
    setState(() => _results.insert(0, '[$time] $text'));
  }

  Future<void> _seed() => _run('Sinh dữ liệu ${_scale.label}', () async {
    final r = await DemoAPI.seed(_scale);
    _addResult(
      'Sinh dữ liệu demo (${_scale.label}) trong ${r['elapsedMs']} ms\n'
      '${r['properties']} khu, ${r['rooms']} phòng, ${r['tenants']} người thuê, ${r['invoices']} hóa đơn\n'
      '${r['cards']} thẻ, ${r['accessLogs']} lượt quẹt, ${r['transactions']} giao dịch\n'
      'Đăng nhập người thuê demo: ${r['tenantLoginExample']} / ${r['tenantPassword']}',
    );
    await _loadStats();
  });

  Future<void> _wipe() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Xóa dữ liệu demo?'),
        content: const Text(
          'Chỉ xóa khu trọ "[DEMO] ..." và người thuê @demo.qlpt của tài khoản này. Dữ liệu thật giữ nguyên.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Giữ lại')),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: Colors.red.shade600),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Xóa dữ liệu demo'),
          ),
        ],
      ),
    );
    if (ok != true) return;
    await _run('Xóa dữ liệu demo', () async {
      final r = await DemoAPI.wipe();
      _addResult('Đã xóa dữ liệu demo: $r');
      await _loadStats();
    });
  }

  Future<void> _clearCaches() => _run('Xóa cache', () async {
    PaintingBinding.instance.imageCache.clear();
    PaintingBinding.instance.imageCache.clearLiveImages();
    await AppCacheManager.instance.emptyCache();
    await SyncedApi.clear();
    SyncedApi.stats.reset();
    PerfCounters.itemBuilds = 0;
    _addResult('Đã xóa cache ảnh (RAM + đĩa), database phụ và bộ đếm -> đo lại từ đầu cho công bằng');
  });

  // ============================ Giao diện ============================
  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: Colors.blueAccent,
        foregroundColor: Colors.white,
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Hiệu năng & dữ liệu demo', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w600)),
            Text(
              PerfFlags.buildOptimized ? 'Bản đã tối ưu' : 'Bản chưa tối ưu',
              style: const TextStyle(fontSize: 12, color: Colors.white70),
            ),
          ],
        ),
      ),
      body: Readable(maxWidth: Readable.page, child: AnimatedBuilder(
        animation: PerfFlags.changes,
        builder: (context, _) => ListView(
          padding: const EdgeInsets.fromLTRB(12, 12, 12, 40),
          children: [
            if (_busy != null)
              Card(
                color: Colors.blue.shade50,
                child: ListTile(
                  leading: const SizedBox(width: 24, height: 24, child: CircularProgressIndicator(strokeWidth: 2.5)),
                  title: Text('Đang chạy: $_busy...'),
                ),
              ),
            _section('Dữ liệu demo trên server', Icons.storage, _dataSection()),
            _section('Bảng số liệu nổi', Icons.monitor_heart, _overlaySection()),
            _section('Kỹ thuật tối ưu', Icons.tune, _flagsSection()),
            _section('Bài đo', Icons.speed, _benchSection()),
            _section('Kết quả đo', Icons.assignment, _resultsSection()),
          ],
        ),
      )),
    );
  }

  Widget _section(String title, IconData icon, Widget child) => Card(
    margin: const EdgeInsets.only(bottom: 12),
    child: Padding(
      padding: const EdgeInsets.all(12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(icon, color: Colors.blueAccent),
              const SizedBox(width: 8),
              Expanded(
                child: Text(title, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
              ),
            ],
          ),
          const SizedBox(height: 8),
          child,
        ],
      ),
    ),
  );

  Widget _dataSection() {
    if (!_isLandlord) {
      return const Text(
        'Đăng nhập tài khoản chủ trọ để sinh dữ liệu demo. '
        'Người thuê vẫn dùng được bảng số liệu và công tắc tối ưu.',
      );
    }
    final s = _stats;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (_statsError != null)
          Container(
            width: double.infinity,
            margin: const EdgeInsets.only(bottom: 8),
            padding: const EdgeInsets.all(10),
            decoration: BoxDecoration(color: Colors.red.shade50, borderRadius: BorderRadius.circular(10)),
            child: Row(
              children: [
                Icon(Icons.error_outline, color: Colors.red.shade700, size: 20),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(_statsError!, style: TextStyle(color: Colors.red.shade800)),
                ),
              ],
            ),
          ),
        if (s != null)
          // Bảng số lượng (trước: 7 chip "Khu trọ: 3" xếp lộn xộn)
          GridView.count(
            crossAxisCount: 4,
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            mainAxisSpacing: 6,
            crossAxisSpacing: 6,
            childAspectRatio: 1.15,
            children: [
              for (final e in {
                'Khu trọ': s['properties'],
                'Phòng': s['rooms'],
                'Người thuê': s['tenants'],
                'Hóa đơn': s['invoices'],
                'Thẻ': s['cards'],
                'Lượt quẹt': s['accessLogs'],
                'Giao dịch': s['transactions'],
              }.entries)
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 6),
                  decoration: BoxDecoration(color: Colors.blueGrey.shade50, borderRadius: BorderRadius.circular(10)),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      FittedBox(
                        child: Text(
                          '${e.value ?? 0}',
                          style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold, color: Colors.black87),
                        ),
                      ),
                      const SizedBox(height: 2),
                      FittedBox(
                        child: Text(e.key, style: TextStyle(fontSize: 11, color: Colors.grey.shade700)),
                      ),
                    ],
                  ),
                ),
            ],
          ),
        const SizedBox(height: 8),
        const SizedBox(height: 4),
        Text(
          'Quy mô',
          style: TextStyle(fontSize: 13, color: Colors.grey.shade700, fontWeight: FontWeight.w600),
        ),
        const SizedBox(height: 6),
        SizedBox(
          width: double.infinity,
          child: SegmentedButton<DemoScale>(
            showSelectedIcon: false,
            segments: [
              for (final sc in DemoScale.values)
                ButtonSegment(
                  value: sc,
                  // FittedBox: "4000 phòng" trước bị xuống 3 dòng trên máy hẹp
                  label: FittedBox(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(sc.label, style: const TextStyle(fontWeight: FontWeight.w600)),
                        Text('${sc.rooms} phòng', style: const TextStyle(fontSize: 12)),
                      ],
                    ),
                  ),
                ),
            ],
            selected: {_scale},
            onSelectionChanged: (v) => setState(() => _scale = v.first),
          ),
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(
              child: FilledButton.icon(
                onPressed: _busy == null ? _seed : null,
                icon: const Icon(Icons.auto_awesome),
                label: const Text('Sinh dữ liệu'),
              ),
            ),
            const SizedBox(width: 8),
            OutlinedButton.icon(
              style: OutlinedButton.styleFrom(
                foregroundColor: Colors.red.shade700,
                side: BorderSide(color: Colors.red.shade200),
              ),
              onPressed: _busy == null ? _wipe : null,
              icon: const Icon(Icons.delete_outline),
              label: const Text('Xóa demo'),
            ),
          ],
        ),
        const SizedBox(height: 4),
        Text(
          'Sinh lại sẽ thay thế bộ demo cũ. Mật khẩu người thuê demo: 123456.',
          style: TextStyle(fontSize: 12, color: Colors.grey.shade600),
        ),
      ],
    );
  }

  Widget _overlaySection() => Column(
    children: [
      SwitchListTile(
        contentPadding: EdgeInsets.zero,
        title: Text(PerfFlags.showOverlay.title),
        subtitle: const Text(
          'FPS, thời gian khung hình, jank, RAM, ảnh, số lần build, mạng. '
          'Kéo để di chuyển, chạm để thu gọn, bấm ● REC để ghi.',
        ),
        value: PerfFlags.showOverlay.value,
        onChanged: (v) => PerfFlags.set(PerfFlags.showOverlay, v),
      ),
      Text(
        'Số liệu chính xác nhất khi chạy bản profile trên điện thoại thật.',
        style: TextStyle(fontSize: 12, color: Colors.grey.shade600),
      ),
    ],
  );

  Widget _flagsSection() => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Row(
        children: [
          Expanded(
            child: OutlinedButton(onPressed: () => PerfFlags.setAllOptimizations(true), child: const Text('Bật hết')),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: OutlinedButton(onPressed: () => PerfFlags.setAllOptimizations(false), child: const Text('Tắt hết')),
          ),
        ],
      ),
      const SizedBox(height: 4),
      const SizedBox(height: 4),
      Row(
        children: [
          Icon(
            PerfFlags.allOptimized ? Icons.check_circle : Icons.info_outline,
            size: 18,
            color: PerfFlags.allOptimized ? Colors.green.shade700 : Colors.orange.shade800,
          ),
          const SizedBox(width: 6),
          Text(
            PerfFlags.allOptimized
                ? 'Đang bật toàn bộ tối ưu'
                : (PerfFlags.optimizations.every((f) => !f.value)
                      ? 'Đang tắt toàn bộ tối ưu'
                      : 'Đang tắt ${PerfFlags.optimizations.where((f) => !f.value).length}/${PerfFlags.optimizations.length} tối ưu'),
            style: TextStyle(
              fontWeight: FontWeight.w600,
              color: PerfFlags.allOptimized ? Colors.green.shade800 : Colors.orange.shade900,
            ),
          ),
        ],
      ),
      for (final f in PerfFlags.optimizations)
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          dense: true,
          title: Text(f.title),
          subtitle: Text(
            f.value ? f.onText : f.offText,
            style: TextStyle(color: f.value ? Colors.grey.shade700 : Colors.orange.shade900),
          ),
          value: f.value,
          onChanged: (v) => PerfFlags.set(f, v),
        ),
      Text(
        'Mở lại màn hình danh sách sau khi đổi công tắc để áp dụng.',
        style: TextStyle(fontSize: 12, color: Colors.grey.shade600),
      ),
    ],
  );

  Widget _benchSection() => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      _benchButton(
        Icons.insights,
        'Đo trên app thật',
        'Tắt hẳn app, bật lại, mở màn thật với dữ liệu từ server rồi tự cuộn. '
            'Đo riêng khu trọ, hóa đơn, khách thuê, thẻ; có biểu đồ.',
        () => Navigator.push(context, MaterialPageRoute(builder: (_) => const RealCompareScreen())),
      ),
      _benchButton(
        Icons.cleaning_services,
        'Xóa cache ảnh + database phụ',
        'Bài đo đã tự xóa khi cần; nút này để thử tay.',
        _busy == null ? _clearCaches : null,
      ),
    ],
  );

  Widget _benchButton(IconData icon, String title, String sub, VoidCallback? onTap) => ListTile(
    contentPadding: EdgeInsets.zero,
    leading: Icon(icon, color: onTap == null ? Colors.grey : Colors.blueAccent),
    title: Text(title),
    subtitle: Text(sub),
    trailing: const Icon(Icons.chevron_right),
    enabled: onTap != null,
    onTap: onTap,
  );

  Widget _resultsSection() {
    final reports = PerfMonitor.instance.reports;
    if (_results.isEmpty && reports.isEmpty) {
      return Text(
        'Chưa có kết quả. Chạy một bài đo hoặc bấm ● REC trên bảng số liệu.',
        style: TextStyle(color: Colors.grey.shade700),
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            TextButton.icon(
              icon: const Icon(Icons.copy),
              label: const Text('Sao chép tất cả'),
              onPressed: () {
                final text = [...reports.map((r) => r.summary()), ..._results].join('\n\n');
                Clipboard.setData(ClipboardData(text: text));
                TopToast.show(context, 'Đã sao chép, dán vào báo cáo', Colors.green);
              },
            ),
            TextButton.icon(
              icon: const Icon(Icons.delete_sweep),
              label: const Text('Xóa kết quả'),
              onPressed: () => setState(() {
                _results.clear();
                reports.clear();
              }),
            ),
          ],
        ),
        for (final r in reports)
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: Icon(Icons.insights, color: r.mode == 'ĐÃ TỐI ƯU' ? Colors.green : Colors.deepOrange),
            title: Text('${r.label} – ${r.mode}'),
            subtitle: Text(
              'FPS TB ${r.avgFps.toStringAsFixed(1)}, jank ${r.jankPercent.toStringAsFixed(1)}%, '
              'RAM max ${r.maxRss.toStringAsFixed(0)} MB, ảnh ${r.maxImageMb.toStringAsFixed(0)} MB',
            ),
            onTap: () => showPerfReportDialog(context, r),
          ),
        for (final t in _results)
          Container(
            width: double.infinity,
            margin: const EdgeInsets.only(top: 6),
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(color: Colors.grey.shade100, borderRadius: BorderRadius.circular(8)),
            child: SelectableText(t, style: const TextStyle(fontFamily: 'monospace', fontSize: 12)),
          ),
      ],
    );
  }
}
