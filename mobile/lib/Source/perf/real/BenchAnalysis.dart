// Đường dẫn: lib/Source/perf/real/BenchAnalysis.dart
//
// PHÂN TÍCH TỰ ĐỘNG KẾT QUẢ ĐO (viết bằng lời để trình bày)
//  - Mọi con số trong câu đều lấy từ lần đo (trung vị), KHÔNG có số viết sẵn.
//  - Tốt hơn / tương đương / KÉM hơn dùng đúng ngưỡng nhiễu của bảng (CompareMetric.better / worse),
//    chỉ số nào bản tối ưu kém hơn thì nói thẳng.
//  - Phần "vì sao" mô tả cơ chế code (không phụ thuộc số lượng dữ liệu).

import 'package:flutter/material.dart';

import 'BenchCharts.dart';
import 'RealBench.dart';

class AnalysisSection {
  final String title;
  final List<String> points;
  final IconData icon;

  const AnalysisSection(this.title, this.icon, this.points);
}

class _Mechanism {
  final List<String> before;
  final List<String> after;

  const _Mechanism(this.before, this.after);
}

const Map<String, _Mechanism> _mechanisms = {
  'dashboard': _Mechanism([
    'Mỗi khu trọ là 1 GridView(shrinkWrap) nằm trong ListView: cuộn tới khu nào thì phải build + layout TOÀN BỘ phòng của khu đó '
        'trong cùng 1 khung hình.',
    'Mỗi lần bật app tải lại toàn bộ dashboard từ server, chờ xong mới vẽ; JSON giải mã trên luồng giao diện.',
  ], [
    'Làm phẳng các khu thành MỘT ListView.builder (dòng tiêu đề khu + khối phòng): chỉ build phần đang thấy + vùng đệm.',
    'ETag + SQLite: mở lại app vẽ ngay bản đã lưu, server thấy không đổi chỉ trả 304 (không gửi lại nội dung).',
    'JSON lớn giải mã trong Isolate (compute). (Dashboard_Properti_Screen.dart, SyncedApi.dart, JsonIsolate.dart)',
  ]),
  'service': _Mechanism([
    'N+1 request: tải danh sách phòng rồi gọi API hóa đơn cho TỪNG phòng đang thuê, lần lượt, mới hiện danh sách.',
  ], [
    'Gộp: 1 request billing-status trả trạng thái hóa đơn của mọi phòng.',
    'Hiện danh sách phòng ngay từ SQLite, trạng thái hóa đơn cập nhật sau; SliverList.builder chỉ dựng phòng đang thấy. '
        '(ServiceRoomScreen.dart)',
  ]),
  'users': _Mechanism([
    'SingleChildScrollView + Column: tạo widget cho MỌI khách thuê cùng lúc, kể cả dòng chưa nhìn thấy.',
  ], [
    'ListView.builder: chỉ dựng các dòng đang thấy, số widget không phụ thuộc số khách.',
    'ETag/SQLite + giải mã JSON trong Isolate. (Manage_User_Screen.dart)',
  ]),
  'cards': _Mechanism([
    'Tải hết mọi trang thẻ ngay từ đầu rồi dựng tất cả bằng Column; ảnh giải mã ở kích thước gốc.',
  ], [
    'ListView.builder + ScrollController: tải 20 thẻ/trang, cuộn gần cuối mới tải trang tiếp.',
    'ValueNotifier từng dòng: khóa/mở 1 thẻ chỉ vẽ lại dòng đó.',
    'cached_network_image + memCacheWidth: ảnh thu về kích thước hiển thị trước khi vào RAM, lưu đĩa 90 ngày. '
        '(SmartCardScreen.dart, PagedListView.dart, AppNetworkImage.dart)',
  ]),
};

class BenchAnalysis {
  static String _ms(double v) => v >= 1000 ? '${_n(v / 1000, 1)} giây' : '${v.round()} ms';

  static String _n(double v, [int d = 0]) => v.toStringAsFixed(d).replaceAll('.', ',');

  static CompareMetric? _m(BenchPair p, String prefix) {
    for (final m in p.metrics) {
      if (m.name.startsWith(prefix)) return m;
    }
    return null;
  }

  static String _verdict(CompareMetric m) => m.better ? m.gainStr : (m.worse ? 'KÉM hơn (${m.gainStr})' : 'tương đương (trong ngưỡng nhiễu)');

  /// Kết luận 1 câu cho mỗi cặp.
  static String headline(BenchPair p) {
    final open = _m(p, 'Tắt/bật app')!;
    final txt = '${_ms(open.before)} → ${_ms(open.after)}';
    final regs = p.regressions.map((m) => m.name.toLowerCase()).toList();
    final tail = regs.isEmpty ? '' : '; ⚠ kém hơn ở: ${regs.join(', ')}';
    final head = open.better
        ? 'thấy dữ liệu nhanh hơn ${open.gainStr.replaceFirst('tốt hơn ', '')} ($txt)'
        : open.worse
            ? '⚠ thấy dữ liệu CHẬM hơn ($txt)'
            : 'thời gian thấy dữ liệu tương đương ($txt)';
    return '${p.title}: $head$tail.';
  }

  static List<AnalysisSection> analyze(BenchPair p) {
    final out = <AnalysisSection>[];
    String line(String prefix, String label) {
      final m = _m(p, prefix);
      if (m == null) return '';
      return '$label: ${m.fmt(m.before)} → ${m.fmt(m.after)}, ${_verdict(m)}.';
    }

    List<String> lines(List<(String, String)> xs) => [for (final x in xs) line(x.$1, x.$2)].where((s) => s.isNotEmpty).toList();

    out.add(AnalysisSection('Tốc độ (ưu tiên số 1)', Icons.bolt, [
      ...lines([('Tắt/bật app', 'Từ lúc bật app (process mới) tới khi THẤY DỮ LIỆU'), ('Bật app tới', 'Tới khung hình đầu tiên')]),
      if (p.scenario == BenchScenario.cold)
        'Tình huống "lần đầu": bản tối ưu không có gì lưu sẵn trên máy (đã xóa SQLite + ảnh trước khi bật), '
            'nên phần thắng chỉ đến từ cách tải/dựng danh sách, không nhờ bộ nhớ đệm.',
      if (p.scenario == BenchScenario.warm)
        'Tình huống "mở lại app": bản tối ưu dùng dữ liệu đã lưu từ lần trước (ETag/SQLite, ảnh trên đĩa) – đúng như người dùng mở app hằng ngày.',
    ]));
    out.add(AnalysisSection('Độ mượt khi cuộn', Icons.speed, lines([
      ('FPS trung bình', 'FPS trung bình (tối đa 60)'),
      ('FPS thấp nhất', 'FPS thấp nhất'),
      ('Khung hình chậm nhất', 'Khung hình chậm nhất (mỗi khung chỉ có 16,7 ms)'),
      ('Khung hình giật', 'Khung hình giật'),
    ])));
    out.add(AnalysisSection('Bộ nhớ', Icons.memory, lines([
      ('RAM cao nhất', 'RAM cao nhất của app'),
      ('RAM trung bình', 'RAM trung bình'),
      ('RAM ảnh', 'RAM ảnh đã giải mã'),
      ('Số dòng', 'Số dòng build từ lúc mở màn tới khi thấy dữ liệu (lazy list chỉ build dòng đang hiện)'),
    ])));
    final net = lines([('Dữ liệu nhận', 'Dữ liệu nhận qua mạng (đo bằng Android TrafficStats)'), ('Số request', 'Số request tới server')]);
    if (net.isNotEmpty) out.add(AnalysisSection('Mạng', Icons.wifi, net));
    final regs = p.regressions;
    if (regs.isNotEmpty) {
      out.add(AnalysisSection('⚠ Chỉ số bản tối ưu KÉM hơn', Icons.warning_amber, [
        for (final m in regs) '${m.name}: ${m.fmt(m.before)} → ${m.fmt(m.after)}.',
      ]));
    }
    final mech = _mechanisms[p.screen.id];
    if (mech != null) {
      out.add(AnalysisSection('Bản CHƯA tối ưu làm gì', Icons.cancel_outlined, mech.before));
      out.add(AnalysisSection('Bản ĐÃ tối ưu làm gì', Icons.check_circle_outline, mech.after));
    }
    out.add(AnalysisSection('Cách đo', Icons.restart_alt, [
      'Mỗi lượt: TẮT HẲN app (process bị kill) rồi bật lại, đồng hồ tính từ lúc Android tạo process mới tới khi danh sách có dữ liệu thật '
          'từ server, sau đó app tự cuộn để đo FPS/RAM.',
      'Số trong bảng là trung vị của ${p.beforeRuns.length} lần (CHƯA) và ${p.afterRuns.length} lần (ĐÃ tối ưu); '
          'lượt nào không thấy dữ liệu hoặc không gọi server đều bị loại.',
      'Dữ liệu: ${p.screen.data}.',
    ]));
    return out;
  }

  static String markdown(BenchPair p) {
    final b = StringBuffer();
    for (final s in analyze(p)) {
      if (s.title == 'Cách đo') continue; // phần chung, đã ghi ở đầu báo cáo
      b.writeln('**${s.title}**\n');
      for (final x in s.points) {
        b.writeln('- $x');
      }
      b.writeln();
    }
    return b.toString();
  }
}

class AnalysisView extends StatelessWidget {
  final BenchPair pair;

  const AnalysisView({super.key, required this.pair});

  @override
  Widget build(BuildContext context) {
    final sections = BenchAnalysis.analyze(pair);
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      for (final s in sections) ...[
        Row(children: [
          Icon(s.icon,
              size: 16,
              color: s.title.startsWith('⚠')
                  ? Colors.deepOrange
                  : s.title.startsWith('Bản CHƯA')
                      ? kBeforeColor
                      : (s.title.startsWith('Bản ĐÃ') ? kAfterColor : Colors.blueGrey)),
          const SizedBox(width: 6),
          Expanded(child: Text(s.title, style: const TextStyle(fontSize: 13, fontWeight: FontWeight.bold))),
        ]),
        const SizedBox(height: 4),
        for (final x in s.points)
          Padding(
            padding: const EdgeInsets.only(left: 6, bottom: 4),
            child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
              const Text('•  ', style: TextStyle(fontSize: 12.5)),
              Expanded(child: Text(x, style: const TextStyle(fontSize: 12.5, height: 1.35))),
            ]),
          ),
        const SizedBox(height: 8),
      ],
    ]);
  }
}
