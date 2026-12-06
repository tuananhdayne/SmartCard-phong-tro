// Đường dẫn: lib/Source/perf/real/RealBench.dart
//
// ============================================================================================
//  KẾT QUẢ ĐO TRÊN APP THẬT – DỮ LIỆU THẬT TỪ SERVER
// ============================================================================================
//
// Mọi lần đo đều do RestartBench chạy: TẮT HẲN APP -> BẬT LẠI (process mới, RAM sạch) -> mở màn thật ->
// chờ dữ liệu thật server trả về hiện lên -> tự cuộn. File này chỉ LƯU, LỌC và GHÉP CẶP kết quả.
//
// Nguyên tắc để số liệu là THẬT và KHÔNG RỖNG:
//  - Lần đo nào không thấy dữ liệu (danh sách rỗng / không cuộn được / quá thời gian), hoặc không có request
//    nào tới server, bị LOẠI (lưu vào [rejected] kèm lý do, không đưa vào bảng so sánh).
//  - Chỉ số nào cả 2 chế độ đều = 0 (vd RAM ảnh khi màn không có ảnh) bị ẩn khỏi bảng.
//  - Mỗi loại dữ liệu đo nhiều lần (mặc định 3), lấy TRUNG VỊ để 1 lượt nhiễu không làm sai kết luận.
//  - Bản ĐÃ tối ưu đo ở 2 tình huống: "lần đầu" (máy chưa lưu gì: xóa SQLite + ảnh trên máy trước khi bật app)
//    và "mở lại app" (dữ liệu đã lưu từ lần trước). Bản CHƯA tối ưu không dùng bộ nhớ đệm nên chỉ có 1 tình huống.
//  - Chỉ số nào bản tối ưu KÉM hơn quá ngưỡng nhiễu bị đánh dấu ⚠ (kiểm tra "càng tối ưu càng chậm").

import 'dart:async';
import 'dart:convert';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/ServiceRoom/ServiceRoomScreen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/SmartCard/SmartCardScreen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/Tab/TabUser/Manage_User_Screen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/Tab/room/Dashboard_Properti_Screen.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../PerfFlags.dart';
import '../PerfMonitor.dart';
import 'BenchAnalysis.dart';

// ============================================================================================
// CÁC LOẠI DỮ LIỆU THẬT ĐƯỢC ĐO (mỗi loại = 1 màn hình thật đọc 1 nhóm API thật)
// ============================================================================================

class RealScreen {
  final String id;
  final String name;
  final String data; // Dữ liệu thật màn này tải từ server
  final String techniques; // Kỹ thuật tối ưu tác động lên màn này
  final Widget Function() build;

  const RealScreen(this.id, this.name, this.data, this.techniques, this.build);
}

final List<RealScreen> realScreens = [
  RealScreen('dashboard', 'Khu trọ + phòng', 'GET /api/landlord/dashboard: mọi khu trọ và phòng',
      'ListView.builder phẳng, compute() JSON, ETag/SQLite', () => const DashboardPropertiScreen()),
  RealScreen('service', 'Hóa đơn / dịch vụ', 'Danh sách phòng + trạng thái hóa đơn từng phòng',
      'Gộp request, SliverList.builder, compute() JSON, ETag/SQLite', () => const ServiceRoomScreen()),
  RealScreen('users', 'Khách thuê', 'GET danh sách khách thuê của chủ trọ',
      'ListView.builder, compute() JSON, ETag/SQLite', () => const ManageUserScreen()),
  RealScreen('cards', 'Thẻ cư dân + ảnh thẻ', 'GET thẻ cư dân (phân trang) + ảnh thẻ',
      'ListView.builder + ScrollController phân trang, ValueNotifier, cached_network_image + memCacheWidth',
      () => const SmartCardScreen()),
];

RealScreen? realScreenById(String id) {
  for (final s in realScreens) {
    if (s.id == id) return s;
  }
  return null;
}

// ============================================================================================
// 1 LẦN ĐO
// ============================================================================================

enum BenchMode {
  before('CHƯA tối ưu'),
  after('ĐÃ tối ưu');

  final String label;

  const BenchMode(this.label);
}

/// Tình huống đo của bản ĐÃ tối ưu.
enum BenchScenario {
  none(''), // bản CHƯA tối ưu
  cold('lần đầu (máy chưa lưu dữ liệu)'),
  warm('mở lại app (đã có dữ liệu lưu)');

  final String label;

  const BenchScenario(this.label);
}

class BenchRun {
  final String screen; // id RealScreen
  final BenchMode mode;
  final BenchScenario scenario;
  final int rep; // lần lặp thứ mấy
  final DateTime at;
  final String build;
  final int bootMs; // tiến trình mới -> khung hình đầu
  final int openMs; // tiến trình mới -> THẤY DỮ LIỆU THẬT trên màn hình
  final double avgFps, minFps, jankPct, worstMs, avgRss, maxRss, maxImageMb, netKb;
  final int netRequests, itemBuilds, seconds;
  /// itemBuilds = số dòng build từ lúc mở màn tới khi thấy dữ liệu; scrollBuilds = build thêm khi cuộn (tham khảo).
  final int scrollBuilds;
  /// % khung hình giật trong pha TẢI (bật app -> thấy dữ liệu), tham khảo.
  final double loadJankPct;
  /// Phép đo "sửa 1 dòng": số dòng build lại + thời gian tới khi vẽ xong. -1 = màn không có phép đo này.
  final int updateBuilds;
  final double updateMs;
  final List<double> fpsSeries, rssSeries, imageSeries;

  BenchRun({
    required this.screen,
    required this.mode,
    required this.scenario,
    required this.rep,
    required this.at,
    required this.build,
    required this.bootMs,
    required this.openMs,
    required this.avgFps,
    required this.minFps,
    required this.jankPct,
    required this.worstMs,
    required this.avgRss,
    required this.maxRss,
    required this.maxImageMb,
    required this.netKb,
    required this.netRequests,
    required this.itemBuilds,
    this.scrollBuilds = 0,
    this.loadJankPct = 0,
    this.updateBuilds = -1,
    this.updateMs = -1,
    required this.seconds,
    required this.fpsSeries,
    required this.rssSeries,
    required this.imageSeries,
  });

  Map<String, dynamic> toJson() => {
        'screen': screen,
        'mode': mode.name,
        'scenario': scenario.name,
        'rep': rep,
        'at': at.toIso8601String(),
        'build': build,
        'bootMs': bootMs,
        'openMs': openMs,
        'avgFps': _r(avgFps),
        'minFps': _r(minFps),
        'jankPct': _r(jankPct),
        'worstMs': _r(worstMs),
        'avgRss': _r(avgRss),
        'maxRss': _r(maxRss),
        'maxImageMb': _r(maxImageMb),
        'netKb': _r(netKb),
        'netRequests': netRequests,
        'itemBuilds': itemBuilds,
        'scrollBuilds': scrollBuilds,
        'loadJankPct': _r(loadJankPct),
        if (updateBuilds >= 0) 'updateBuilds': updateBuilds,
        if (updateBuilds >= 0) 'updateMs': _r(updateMs),
        'seconds': seconds,
        'fps': [for (final v in fpsSeries) _r(v)],
        'rss': [for (final v in rssSeries) _r(v)],
        'img': [for (final v in imageSeries) _r(v)],
      };

  static double _r(double v) => double.parse(v.toStringAsFixed(1));
  static double _d(dynamic v) => (v as num?)?.toDouble() ?? 0;
  static List<double> _l(dynamic v) => [for (final x in (v as List? ?? const [])) _d(x)];

  factory BenchRun.fromJson(Map<String, dynamic> j) => BenchRun(
        screen: j['screen'] as String,
        mode: BenchMode.values.byName(j['mode'] as String),
        scenario: BenchScenario.values.byName(j['scenario'] as String? ?? 'none'),
        rep: (j['rep'] as num?)?.toInt() ?? 1,
        at: DateTime.parse(j['at'] as String),
        build: j['build'] as String? ?? '',
        bootMs: (j['bootMs'] as num?)?.toInt() ?? 0,
        openMs: (j['openMs'] as num?)?.toInt() ?? 0,
        avgFps: _d(j['avgFps']),
        minFps: _d(j['minFps']),
        jankPct: _d(j['jankPct']),
        worstMs: _d(j['worstMs']),
        avgRss: _d(j['avgRss']),
        maxRss: _d(j['maxRss']),
        maxImageMb: _d(j['maxImageMb']),
        netKb: _d(j['netKb']),
        netRequests: (j['netRequests'] as num?)?.toInt() ?? 0,
        itemBuilds: (j['itemBuilds'] as num?)?.toInt() ?? 0,
        scrollBuilds: (j['scrollBuilds'] as num?)?.toInt() ?? 0,
        loadJankPct: _d(j['loadJankPct']),
        updateBuilds: (j['updateBuilds'] as num?)?.toInt() ?? -1,
        updateMs: (j['updateMs'] as num?)?.toDouble() ?? -1,
        seconds: (j['seconds'] as num?)?.toInt() ?? 0,
        fpsSeries: _l(j['fps']),
        rssSeries: _l(j['rss']),
        imageSeries: _l(j['img']),
      );

  /// Gộp nhiều lần lặp: mỗi chỉ số lấy TRUNG VỊ; đường FPS/RAM lấy của lần có thời gian thấy dữ liệu ở giữa.
  static BenchRun median(List<BenchRun> rs) {
    if (rs.length == 1) return rs.first;
    double m(double Function(BenchRun r) f) {
      final v = rs.map(f).toList()..sort();
      final n = v.length;
      return n.isOdd ? v[n ~/ 2] : (v[n ~/ 2 - 1] + v[n ~/ 2]) / 2;
    }

    final byOpen = [...rs]..sort((a, b) => a.openMs.compareTo(b.openMs));
    final mid = byOpen[(byOpen.length - 1) ~/ 2];
    return BenchRun(
      screen: mid.screen,
      mode: mid.mode,
      scenario: mid.scenario,
      rep: 0,
      at: rs.map((r) => r.at).reduce((a, b) => a.isAfter(b) ? a : b),
      build: mid.build,
      bootMs: m((r) => r.bootMs.toDouble()).round(),
      openMs: m((r) => r.openMs.toDouble()).round(),
      avgFps: m((r) => r.avgFps),
      minFps: m((r) => r.minFps),
      jankPct: m((r) => r.jankPct),
      worstMs: m((r) => r.worstMs),
      avgRss: m((r) => r.avgRss),
      maxRss: m((r) => r.maxRss),
      maxImageMb: m((r) => r.maxImageMb),
      netKb: m((r) => r.netKb),
      netRequests: m((r) => r.netRequests.toDouble()).round(),
      itemBuilds: m((r) => r.itemBuilds.toDouble()).round(),
      scrollBuilds: m((r) => r.scrollBuilds.toDouble()).round(),
      loadJankPct: m((r) => r.loadJankPct),
      updateBuilds: m((r) => r.updateBuilds.toDouble()).round(),
      updateMs: m((r) => r.updateMs),
      seconds: mid.seconds,
      fpsSeries: mid.fpsSeries,
      rssSeries: mid.rssSeries,
      imageSeries: mid.imageSeries,
    );
  }
}

/// Lần đo bị loại (không đưa vào so sánh) + lý do.
class RejectedRun {
  final String screen;
  final String label;
  final String reason;
  final DateTime at;

  RejectedRun(this.screen, this.label, this.reason, this.at);

  Map<String, dynamic> toJson() => {'screen': screen, 'label': label, 'reason': reason, 'at': at.toIso8601String()};

  factory RejectedRun.fromJson(Map<String, dynamic> j) =>
      RejectedRun(j['screen'] as String, j['label'] as String, j['reason'] as String, DateTime.parse(j['at'] as String));
}

// ============================================================================================
// SO SÁNH
// ============================================================================================

/// 1 chỉ số so sánh. [tol] = ngưỡng nhiễu tuyệt đối: chênh lệch nhỏ hơn coi là "tương đương".
class CompareMetric {
  final String name;
  final String unit;
  final double before;
  final double after;
  final bool lowerIsBetter;
  final int decimals;
  final double tol;
  /// Chỉ số ĐỐI CHỨNG: đo trước khi code tối ưu kịp chạy (vd process mới -> khung hình đầu), không so hơn/kém.
  final bool control;

  const CompareMetric(this.name, this.unit, this.before, this.after,
      {this.lowerIsBetter = true, this.decimals = 0, this.tol = 0, this.control = false});

  String fmt(double v) => '${v.toStringAsFixed(decimals)}${unit.isEmpty ? '' : ' $unit'}';

  /// Cả 2 chế độ đều 0 -> chỉ số rỗng, không hiện.
  bool get empty => before.abs() < 0.05 && after.abs() < 0.05;

  /// Phần cải thiện (dương = bản tối ưu tốt hơn), theo đơn vị của chỉ số.
  double get improvement => lowerIsBetter ? before - after : after - before;

  double? get gain {
    if (lowerIsBetter) return after <= 0 ? (before > 0 ? double.infinity : null) : before / after;
    return before <= 0 ? (after > 0 ? double.infinity : null) : after / before;
  }

  bool get better => !control && improvement > tol && (gain ?? 1) >= 1.1;

  /// Bản tối ưu KÉM hơn rõ rệt (vượt ngưỡng nhiễu và kém quá 10%).
  bool get worse => !control && -improvement > tol && (gain ?? 1) <= 0.9;

  String get gainStr {
    if (control) return 'đối chứng';
    if (!better && !worse) return 'tương đương';
    final g = gain;
    if (g == null) return '–';
    if (g.isInfinite) return 'giảm về 0';
    if (better) return 'tốt hơn ×${g.toStringAsFixed(g >= 10 ? 0 : 1)}';
    if (g == 0) return '⚠ kém hơn (từ 0)';
    return '⚠ KÉM hơn ×${(1 / g).toStringAsFixed(1)}';
  }
}

/// Cặp CHƯA tối ưu / ĐÃ tối ưu (trung vị các lần lặp) của 1 loại dữ liệu ở 1 tình huống.
class BenchPair {
  final RealScreen screen;
  final BenchScenario scenario;
  final List<BenchRun> beforeRuns;
  final List<BenchRun> afterRuns;

  BenchPair(this.screen, this.scenario, this.beforeRuns, this.afterRuns);

  String get title => '${screen.name} · ${scenario.label}';
  BenchRun? get before => beforeRuns.isEmpty ? null : BenchRun.median(beforeRuns);
  BenchRun? get after => afterRuns.isEmpty ? null : BenchRun.median(afterRuns);
  bool get complete => beforeRuns.isNotEmpty && afterRuns.isNotEmpty;

  List<CompareMetric> get metrics {
    final b = before!, a = after!;
    return [
      // TỐC ĐỘ trước tiên
      CompareMetric('Tắt/bật app tới khi THẤY DỮ LIỆU', 'ms', b.openMs.toDouble(), a.openMs.toDouble(), tol: 150),
      CompareMetric('Bật app tới khung hình đầu (đối chứng)', 'ms', b.bootMs.toDouble(), a.bootMs.toDouble(), tol: 150, control: true),
      CompareMetric('Khung hình chậm nhất (đứng hình)', 'ms', b.worstMs, a.worstMs, tol: 20),
      CompareMetric('FPS trung bình khi cuộn', '', b.avgFps, a.avgFps, lowerIsBetter: false, tol: 3),
      CompareMetric('FPS thấp nhất', '', b.minFps, a.minFps, lowerIsBetter: false, tol: 3),
      CompareMetric('Khung hình giật', '%', b.jankPct, a.jankPct, decimals: 1, tol: 1),
      CompareMetric('RAM cao nhất (RSS)', 'MB', b.maxRss, a.maxRss, tol: 15),
      CompareMetric('RAM trung bình', 'MB', b.avgRss, a.avgRss, tol: 15),
      CompareMetric('RAM ảnh cao nhất', 'MB', b.maxImageMb, a.maxImageMb, decimals: 1, tol: 1),
      CompareMetric('Dữ liệu nhận qua mạng', 'KB', b.netKb, a.netKb, tol: 20),
      CompareMetric('Số request tới server', '', b.netRequests.toDouble(), a.netRequests.toDouble(), tol: 1),
      CompareMetric('Số dòng build khi mở màn hình', '', b.itemBuilds.toDouble(), a.itemBuilds.toDouble(), tol: 5),
      if (b.updateBuilds >= 0 && a.updateBuilds >= 0) ...[
        CompareMetric('Sửa 1 dòng: số dòng build lại', '', b.updateBuilds.toDouble(), a.updateBuilds.toDouble(), tol: 1),
        CompareMetric('Sửa 1 dòng: thời gian vẽ lại', 'ms', b.updateMs, a.updateMs, tol: 5),
      ],
    ].where((m) => !m.empty).toList();
  }

  List<CompareMetric> get regressions => complete ? metrics.where((m) => m.worse).toList() : const [];
}

// ============================================================================================
// LƯU TRỮ
// ============================================================================================

class RealBench {
  static const String _key = 'real_bench_runs_v2';
  static const String _rejKey = 'real_bench_rejected_v2';

  static final ValueNotifier<List<BenchRun>> runs = ValueNotifier(const []);
  static final ValueNotifier<List<RejectedRun>> rejected = ValueNotifier(const []);

  /// Dòng trạng thái khi đang đo (null = không đo). Hiện ở dải đen dưới màn hình.
  static final ValueNotifier<String?> status = ValueNotifier(null);

  static bool _cancel = false;
  static bool _inited = false;

  static Future<void> init() async {
    if (_inited) return;
    _inited = true;
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.remove('real_bench_runs_v1'); // kết quả kiểu cũ (có lần đo không tắt app) -> bỏ
      final raw = prefs.getString(_key);
      if (raw != null) {
        runs.value = [for (final j in jsonDecode(raw) as List) BenchRun.fromJson(Map<String, dynamic>.from(j as Map))];
      }
      final rr = prefs.getString(_rejKey);
      if (rr != null) {
        rejected.value = [for (final j in jsonDecode(rr) as List) RejectedRun.fromJson(Map<String, dynamic>.from(j as Map))];
      }
    } catch (_) {}
  }

  static Future<void> add(BenchRun r) async {
    runs.value = [r, ...runs.value];
    await _save();
  }

  static Future<void> reject(RejectedRun r) async {
    rejected.value = [r, ...rejected.value];
    await _save();
  }

  /// Xóa kết quả của các loại dữ liệu [screenIds] (null = xóa hết) trước khi đo lại.
  static Future<void> clear([Iterable<String>? screenIds]) async {
    if (screenIds == null) {
      runs.value = const [];
      rejected.value = const [];
    } else {
      final ids = screenIds.toSet();
      runs.value = runs.value.where((r) => !ids.contains(r.screen)).toList();
      rejected.value = rejected.value.where((r) => !ids.contains(r.screen)).toList();
    }
    await _save();
  }

  static Future<void> _save() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_key, jsonEncode([for (final r in runs.value) r.toJson()]));
    await prefs.setString(_rejKey, jsonEncode([for (final r in rejected.value) r.toJson()]));
  }

  /// Mỗi loại dữ liệu cho 2 cặp: CHƯA tối ưu vs ĐÃ tối ưu "mở lại app", và vs ĐÃ tối ưu "lần đầu".
  static List<BenchPair> pairs() {
    final out = <BenchPair>[];
    for (final s in realScreens) {
      final mine = runs.value.where((r) => r.screen == s.id).toList();
      if (mine.isEmpty) continue;
      final before = mine.where((r) => r.mode == BenchMode.before).toList();
      for (final sc in [BenchScenario.warm, BenchScenario.cold]) {
        final after = mine.where((r) => r.mode == BenchMode.after && r.scenario == sc).toList();
        if (before.isEmpty && after.isEmpty) continue;
        if (after.isEmpty && sc == BenchScenario.cold && out.any((p) => p.screen == s)) continue;
        out.add(BenchPair(s, sc, before, after));
      }
    }
    return out;
  }

  static void cancel() => _cancel = true;

  static void resetCancel() => _cancel = false;

  static bool get cancelled => _cancel;

  // ------------------------------------------------------------------------------------------
  // TIỆN ÍCH
  // ------------------------------------------------------------------------------------------

  /// Đợi tới khi màn hình có danh sách CÓ DỮ LIỆU (cuộn được), trả về vị trí cuộn của danh sách chính.
  /// Danh sách rỗng / chỉ có vòng quay -> không bao giờ cuộn được -> hết giờ -> lần đo bị loại.
  static Future<ScrollPosition> waitForContent(GlobalKey key, {required Duration timeout}) async {
    final sw = Stopwatch()..start();
    while (true) {
      final pos = mainScroll(key.currentContext);
      if (pos != null && pos.maxScrollExtent > 0) return pos;
      if (sw.elapsed > timeout) throw TimeoutException('Quá ${timeout.inSeconds}s mà không thấy dữ liệu (danh sách rỗng)');
      if (_cancel) throw StateError('Đã hủy');
      await WidgetsBinding.instance.endOfFrame;
      await Future<void>.delayed(const Duration(milliseconds: 16));
    }
  }

  /// Danh sách cuộn dọc dài nhất trong màn hình (danh sách chính).
  static ScrollPosition? mainScroll(BuildContext? context) {
    if (context == null) return null;
    ScrollPosition? best;
    void visit(Element e) {
      if (e is StatefulElement && e.state is ScrollableState) {
        final p = (e.state as ScrollableState).position;
        if (p.axis == Axis.vertical && p.hasContentDimensions && (best == null || p.maxScrollExtent > best!.maxScrollExtent)) {
          best = p;
        }
      }
      e.visitChildElements(visit);
    }

    (context as Element).visitChildElements(visit);
    return best;
  }

  /// Tự cuộn đều ~2400 px/giây như người dùng vuốt liên tục; hết danh sách thì quay về đầu.
  static Future<void> autoScroll(ScrollPosition pos, Duration duration) async {
    final sw = Stopwatch()..start();
    // Đã biết danh sách HẾT trang (lần đợi trước không có trang mới) -> chạm đáy thì quay về đầu NGAY, không đợi lại.
    // Trước đây danh sách ngắn bị đợi 1,5s mỗi lần chạm đáy -> 8s cuộn kéo thành vài chục giây mỗi lượt đo.
    var noMorePages = false;
    while (sw.elapsed < duration && !_cancel) {
      final max = pos.maxScrollExtent;
      final target = pos.pixels + 1200;
      if (target >= max) {
        if (max > pos.pixels) await pos.animateTo(max, duration: const Duration(milliseconds: 250), curve: Curves.linear);
        if (noMorePages) {
          if (sw.elapsed >= duration) break;
          await pos.animateTo(0, duration: const Duration(milliseconds: 500), curve: Curves.linear);
          continue;
        }
        // Danh sách phân trang: đợi trang kế tiếp về (maxScrollExtent tăng), quá 1,5s thì quay về đầu.
        // Lúc ĐỢI màn hình đứng yên -> không tính vào FPS (đứng yên không phải giật).
        // Thời gian đợi vẫn không tính vào thời lượng cuộn -> 2 chế độ cuộn cùng số giây THỰC SỰ cuộn.
        PerfMonitor.instance.pauseFps();
        final wait = Stopwatch()..start();
        while (pos.maxScrollExtent <= max && wait.elapsedMilliseconds < 1500) {
          await Future<void>.delayed(const Duration(milliseconds: 50));
        }
        sw.stop();
        if (pos.maxScrollExtent <= max) {
          noMorePages = true;
          pos.jumpTo(0);
        }
        await WidgetsBinding.instance.endOfFrame;
        PerfMonitor.instance.resumeFps();
        sw.start();
        continue;
      }
      await pos.animateTo(target, duration: const Duration(milliseconds: 500), curve: Curves.linear);
    }
  }

  // ------------------------------------------------------------------------------------------
  // XUẤT BÁO CÁO
  // ------------------------------------------------------------------------------------------

  static String markdown() {
    final b = StringBuffer('## Đo trên app thật – tắt hẳn app rồi bật lại – dữ liệu thật từ server\n\n');
    b.writeln('${PerfFlags.buildLabel}. Mỗi ô là TRUNG VỊ của các lần đo hợp lệ (n = số lần). '
        'Chỉ số mà cả 2 chế độ đều bằng 0 đã được ẩn.\n');
    final ps = pairs();
    final regs = [for (final p in ps) for (final m in p.regressions) '${p.title}: ${m.name} ${m.fmt(m.before)} → ${m.fmt(m.after)}'];
    b.writeln(regs.isEmpty
        ? '**Kết luận: KHÔNG có chỉ số nào bản tối ưu kém hơn bản chưa tối ưu (vượt ngưỡng nhiễu).**\n'
        : '**⚠ Chỉ số bản tối ưu KÉM hơn (cần xem lại):**\n${regs.map((r) => '- $r').join('\n')}\n');
    for (final p in ps) {
      b.writeln('### ${p.title}\n');
      b.writeln('_Dữ liệu: ${p.screen.data}_\n');
      if (!p.complete) {
        b.writeln('_Chưa đủ 2 chế độ (${p.beforeRuns.isEmpty ? 'thiếu CHƯA tối ưu' : 'thiếu ĐÃ tối ưu'})_\n');
        continue;
      }
      b.writeln('| Chỉ số | Chưa tối ưu (n=${p.beforeRuns.length}) | Đã tối ưu (n=${p.afterRuns.length}) | Kết quả |');
      b.writeln('|---|---|---|---|');
      for (final m in p.metrics) {
        b.writeln('| ${m.name} | ${m.fmt(m.before)} | ${m.fmt(m.after)} | ${m.gainStr} |');
      }
      b.writeln();
      b.writeln('Từng lần (thấy dữ liệu, ms): CHƯA ${_list(p.beforeRuns)} · ĐÃ ${_list(p.afterRuns)}\n');
      b.writeln(BenchAnalysis.markdown(p));
    }
    if (rejected.value.isNotEmpty) {
      b.writeln('### Lần đo bị loại (không tính)\n');
      for (final r in rejected.value) {
        b.writeln('- ${r.label}: ${r.reason}');
      }
    }
    return b.toString();
  }

  static String _list(List<BenchRun> rs) => ([...rs]..sort((a, b) => a.rep.compareTo(b.rep))).map((r) => r.openMs).join(' / ');

  /// CSV chuỗi theo thời gian (FPS, RAM) để vẽ lại biểu đồ trong Excel.
  static String csv() {
    final b = StringBuffer('screen,mode,scenario,rep,second,fps,rss_mb,image_mb\n');
    for (final r in runs.value) {
      for (var i = 0; i < r.fpsSeries.length; i++) {
        b.writeln('${r.screen},${r.mode.name},${r.scenario.name},${r.rep},$i,${r.fpsSeries[i].toStringAsFixed(1)},'
            '${r.rssSeries[i].toStringAsFixed(1)},${r.imageSeries[math.min(i, r.imageSeries.length - 1)].toStringAsFixed(1)}');
      }
    }
    return b.toString();
  }
}
