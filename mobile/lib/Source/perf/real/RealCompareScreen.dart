// Đường dẫn: lib/Source/perf/real/RealCompareScreen.dart
//
// MÀN "ĐO TRÊN APP THẬT" (Hồ sơ > Hiệu năng & Demo > Đo trên app thật)
//  - Thẻ dữ liệu: số bản ghi THẬT trong database của tài khoản đang đăng nhập.
//  - Thẻ đo: mỗi loại dữ liệu 1 nút đo riêng + nút đo tất cả. Mỗi lượt đều TẮT HẲN app rồi bật lại.
//  - Kết quả: trung vị nhiều lần, biểu đồ, bảng, phân tích, lượt bị loại, cảnh báo nếu bản tối ưu chậm hơn.
// Cùng bài đo này chạy được từ PC: tools/real_bench.ps1 (run_frontend.bat mục 3).

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:flutter/services.dart';
import 'package:qlpt_frontend/Source/api/Demo/DemoAPI.dart';

import '../PerfFlags.dart';
import 'BenchAnalysis.dart';
import 'BenchCharts.dart';
import 'RealBench.dart';
import 'RestartBench.dart';

class RealCompareScreen extends StatefulWidget {
  const RealCompareScreen({super.key});

  @override
  State<RealCompareScreen> createState() => _RealCompareScreenState();
}

class _RealCompareScreenState extends State<RealCompareScreen> {
  int _reps = 3;
  int _scrollSeconds = 8;
  Map<String, dynamic>? _dbStats;
  String? _statsError;

  @override
  void initState() {
    super.initState();
    _loadStats();
  }

  Future<void> _loadStats() async {
    try {
      final s = await DemoAPI.stats(); // Chỉ đếm dữ liệu demo ([DEMO] ...), không phải toàn bộ
      if (mounted) setState(() => _dbStats = s);
    } catch (e) {
      if (mounted) setState(() => _statsError = '$e');
    }
  }

  void _copy(String text, String what) {
    Clipboard.setData(ClipboardData(text: text));
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Đã copy $what')));
  }

  Future<void> _start(List<String> ids) async {
    final steps = ids.length * (_reps * 3 + 2);
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('Đo trên app thật'),
        content: Text('Sẽ chạy $steps lượt (${ids.length * 2} lượt làm nóng không tính + ${ids.length} loại dữ liệu × $_reps lần × 3 tình huống). '
            'Mỗi lượt app TỰ TẮT HẲN rồi tự bật lại, khoảng 20–40 giây/lượt.\n\n'
            'Trong lúc đo đừng chạm vào máy. Kết quả cũ của các loại dữ liệu này sẽ bị thay.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('Thôi')),
          FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('Bắt đầu')),
        ],
      ),
    );
    if (ok == true) await RestartBench.start(ids, reps: _reps, scrollSeconds: _scrollSeconds);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: Colors.blueAccent,
        foregroundColor: Colors.white,
        title: const Text('Đo trên app thật', style: TextStyle(fontSize: 17)),
        actions: [
          PopupMenuButton<String>(
            onSelected: (v) async {
              switch (v) {
                case 'md':
                  _copy(RealBench.markdown(), 'bảng + phân tích (Markdown)');
                case 'csv':
                  _copy(RealBench.csv(), 'CSV (dán vào Excel để vẽ lại biểu đồ)');
                case 'clear':
                  await RealBench.clear();
              }
            },
            itemBuilder: (_) => const [
              PopupMenuItem(value: 'md', child: Text('Copy bảng + phân tích (Markdown)')),
              PopupMenuItem(value: 'csv', child: Text('Copy CSV FPS/RAM theo giây')),
              PopupMenuItem(value: 'clear', child: Text('Xóa mọi kết quả')),
            ],
          ),
        ],
      ),
      body: Readable(maxWidth: Readable.page, child: ValueListenableBuilder<List<BenchRun>>(
        valueListenable: RealBench.runs,
        builder: (context, _, __) => ListView(padding: const EdgeInsets.all(12), children: [
          _dataCard(),
          _runCard(),
          ..._results(),
          _rejectedCard(),
        ]),
      )),
    );
  }

  // ---------------------------------------------------------------- Dữ liệu thật
  Widget _dataCard() {
    final s = _dbStats;
    return Card(
      color: Colors.indigo.shade50,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(PerfFlags.buildOptimized ? 'Bản đã tối ưu' : 'Bản chưa tối ưu', style: const TextStyle(fontWeight: FontWeight.bold)),
          const SizedBox(height: 6),
          const Text('Số bản ghi demo ([DEMO]) đang có. Bài đo đọc toàn bộ dữ liệu của tài khoản qua API thật, nên muốn đo với nhiều dữ liệu thì sinh demo trước:',
              style: TextStyle(fontSize: 12)),
          const SizedBox(height: 4),
          if (s == null)
            Text(_statsError == null ? 'Đang đếm...' : 'Không đếm được: $_statsError',
                style: const TextStyle(fontSize: 12, color: Colors.grey))
          else
            Wrap(spacing: 6, runSpacing: 6, children: [
              for (final e in {
                'Khu trọ': s['properties'],
                'Phòng': s['rooms'],
                'Khách thuê': s['tenants'],
                'Hóa đơn': s['invoices'],
                'Thẻ': s['cards'],
              }.entries)
                Chip(visualDensity: VisualDensity.compact, label: Text('${e.key}: ${_n(e.value)}', style: const TextStyle(fontSize: 12))),
            ]),
        ]),
      ),
    );
  }

  static String _n(dynamic v) => '${v ?? 0}'.replaceAllMapped(RegExp(r'(\d)(?=(\d{3})+$)'), (m) => '${m[1]}.');

  // ---------------------------------------------------------------- Nút đo từng loại dữ liệu
  Widget _runCard() {
    return Card(
      color: Colors.blueGrey.shade50,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          const Text('Đo: tắt hẳn app → bật lại → đo', style: TextStyle(fontWeight: FontWeight.bold)),
          const SizedBox(height: 4),
          const Text(
              'Mỗi loại dữ liệu đo 3 tình huống: chưa tối ưu; đã tối ưu, lần đầu (xóa dữ liệu lưu trên máy trước); '
              'đã tối ưu, mở lại app. Lặp nhiều lần, lấy trung vị.',
              style: TextStyle(fontSize: 12)),
          const SizedBox(height: 8),
          Row(children: [
            const Text('Số lần lặp: ', style: TextStyle(fontSize: 12)),
            for (final n in [1, 3, 5])
              Padding(
                padding: const EdgeInsets.only(right: 4),
                child: ChoiceChip(
                    visualDensity: VisualDensity.compact,
                    label: Text('$n'),
                    selected: _reps == n,
                    onSelected: (_) => setState(() => _reps = n)),
              ),
            const Spacer(),
            const Text('Cuộn: ', style: TextStyle(fontSize: 12)),
            DropdownButton<int>(
              value: _scrollSeconds,
              isDense: true,
              items: [for (final s in [5, 8, 12]) DropdownMenuItem(value: s, child: Text('${s}s'))],
              onChanged: (v) => setState(() => _scrollSeconds = v!),
            ),
          ]),
          const SizedBox(height: 4),
          for (final s in realScreens)
            ListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              title: Text(s.name, style: const TextStyle(fontWeight: FontWeight.w600)),
              subtitle: Text(s.data, style: const TextStyle(fontSize: 11)),
              trailing: OutlinedButton(onPressed: () => _start([s.id]), child: const Text('Đo')),
            ),
          const SizedBox(height: 4),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              icon: const Icon(Icons.play_arrow),
              label: const Text('Đo tất cả'),
              onPressed: () => _start([for (final s in realScreens) s.id]),
            ),
          ),
        ]),
      ),
    );
  }

  // ---------------------------------------------------------------- Kết quả
  List<Widget> _results() {
    final pairs = RealBench.pairs();
    if (pairs.isEmpty) {
      return const [
        Padding(padding: EdgeInsets.all(16), child: Text('Chưa có kết quả.', textAlign: TextAlign.center)),
      ];
    }
    final complete = pairs.where((p) => p.complete).toList();
    return [
      if (complete.isNotEmpty) _conclusion(complete),
      if (complete.length >= 2) _overview(complete),
      for (final p in pairs) _pairCard(p),
    ];
  }

  Widget _conclusion(List<BenchPair> ps) {
    final regs = [for (final p in ps) ...p.regressions];
    return Card(
      color: regs.isEmpty ? const Color(0xFFE8F5E9) : const Color(0xFFFFF3E0),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            Icon(regs.isEmpty ? Icons.check_circle : Icons.warning_amber, color: regs.isEmpty ? kAfterColor : Colors.deepOrange, size: 20),
            const SizedBox(width: 6),
            const Text('Kết luận', style: TextStyle(fontWeight: FontWeight.bold, fontSize: 15)),
          ]),
          const SizedBox(height: 4),
          Text(
              regs.isEmpty
                  ? 'Kết luận: không chỉ số nào bản tối ưu kém hơn bản chưa tối ưu (vượt ngưỡng nhiễu).'
                  : 'Có ${regs.length} chỉ số bản tối ưu kém hơn quá ngưỡng nhiễu (xem từng thẻ).',
              style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600)),
          const SizedBox(height: 6),
          for (final p in ps)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: Text('• ${BenchAnalysis.headline(p)}', style: const TextStyle(fontSize: 12.5, height: 1.35)),
            ),
        ]),
      ),
    );
  }

  Widget _overview(List<BenchPair> ps) {
    String label(BenchPair p) => '${p.screen.name}${p.scenario == BenchScenario.cold ? ' (lần đầu)' : ''}';
    (String, double, double) item(BenchPair p, double Function(BenchRun r) f) => (label(p), f(p.before!), f(p.after!));
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          const Text('Tổng quan', style: TextStyle(fontWeight: FontWeight.bold)),
          const SizedBox(height: 4),
          const ChartLegend(),
          const SizedBox(height: 10),
          OverviewBarChart(
              title: 'Bật app tới khi THẤY DỮ LIỆU', unit: 'ms, thấp hơn là tốt', items: [for (final p in ps) item(p, (r) => r.openMs.toDouble())]),
          const Divider(height: 24),
          OverviewBarChart(title: 'FPS trung bình khi cuộn', unit: 'cao hơn là tốt', items: [for (final p in ps) item(p, (r) => r.avgFps)]),
          const Divider(height: 24),
          OverviewBarChart(title: 'RAM cao nhất', unit: 'MB, thấp hơn là tốt', items: [for (final p in ps) item(p, (r) => r.maxRss)]),
        ]),
      ),
    );
  }

  Widget _pairCard(BenchPair p) {
    String runs(List<BenchRun> rs) => rs.isEmpty ? '–' : (([...rs]..sort((a, b) => a.rep.compareTo(b.rep))).map((r) => '${r.openMs}').join(' / '));
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(p.title, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 15)),
          Text(p.screen.techniques, style: const TextStyle(fontSize: 11, color: Colors.black54)),
          const SizedBox(height: 4),
          Text('Từng lần, thấy dữ liệu (ms): CHƯA ${runs(p.beforeRuns)}', style: const TextStyle(fontSize: 11, color: kBeforeColor)),
          Text('Từng lần, thấy dữ liệu (ms): ĐÃ ${runs(p.afterRuns)}', style: const TextStyle(fontSize: 11, color: kAfterColor)),
          if (!p.complete)
            Padding(
              padding: const EdgeInsets.only(top: 6),
              child: Text('Chưa đủ để so sánh: thiếu ${p.beforeRuns.isEmpty ? 'CHƯA tối ưu' : 'ĐÃ tối ưu'} (xem lượt bị loại bên dưới).',
                  style: const TextStyle(fontSize: 12, color: Colors.deepOrange)),
            )
          else ...[
            const SizedBox(height: 8),
            const ChartLegend(),
            const SizedBox(height: 8),
            CompareBarChart(metrics: p.metrics),
            const Divider(height: 20),
            _table(p.metrics),
            const Divider(height: 20),
            AnalysisView(pair: p),
            CompareLineChart(
                title: 'FPS theo thời gian (lượt trung vị)', unit: 'FPS', before: p.before!.fpsSeries, after: p.after!.fpsSeries, refLine: 60, refLabel: '60 FPS'),
            const SizedBox(height: 12),
            CompareLineChart(title: 'RAM của app (RSS)', unit: 'MB', before: p.before!.rssSeries, after: p.after!.rssSeries),
            if (p.before!.imageSeries.any((v) => v > 0.5) || p.after!.imageSeries.any((v) => v > 0.5)) ...[
              const SizedBox(height: 12),
              CompareLineChart(title: 'RAM ảnh đã giải mã', unit: 'MB', before: p.before!.imageSeries, after: p.after!.imageSeries),
            ],
          ],
        ]),
      ),
    );
  }

  Widget _table(List<CompareMetric> ms) {
    const h = TextStyle(fontSize: 11, fontWeight: FontWeight.bold);
    const c = TextStyle(fontSize: 11);
    Widget cell(String s, [TextStyle st = c]) => Padding(padding: const EdgeInsets.symmetric(vertical: 3, horizontal: 2), child: Text(s, style: st));
    return Table(
      columnWidths: const {0: FlexColumnWidth(2), 1: FlexColumnWidth(1.1), 2: FlexColumnWidth(1.1), 3: FlexColumnWidth(1.3)},
      border: TableBorder(horizontalInside: BorderSide(color: Colors.grey.shade200)),
      children: [
        TableRow(children: [cell('Chỉ số', h), cell('Chưa tối ưu', h), cell('Đã tối ưu', h), cell('Kết quả', h)]),
        for (final m in ms)
          TableRow(children: [
            cell(m.name),
            cell(m.fmt(m.before)),
            cell(m.fmt(m.after)),
            cell(
                m.gainStr,
                TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.bold,
                    color: m.better ? kAfterColor : (m.worse ? Colors.deepOrange : Colors.grey.shade700))),
          ]),
      ],
    );
  }

  Widget _rejectedCard() {
    return ValueListenableBuilder<List<RejectedRun>>(
      valueListenable: RealBench.rejected,
      builder: (context, rs, _) {
        if (rs.isEmpty) return const SizedBox.shrink();
        return Card(
          color: Colors.grey.shade100,
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('Lượt bị loại (${rs.length}) – không tính vào so sánh', style: const TextStyle(fontWeight: FontWeight.bold)),
              const SizedBox(height: 4),
              for (final r in rs.take(30)) Text('• ${r.label}: ${r.reason}', style: const TextStyle(fontSize: 11.5)),
            ]),
          ),
        );
      },
    );
  }
}
