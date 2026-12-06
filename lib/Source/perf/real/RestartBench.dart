// Đường dẫn: lib/Source/perf/real/RestartBench.dart
//
// ============================================================================================
//  BỘ CHẠY ĐO: TẮT HẲN APP -> BẬT LẠI -> ĐO TRÊN DỮ LIỆU THẬT
// ============================================================================================
//
// MỌI lần đo đều bắt đầu bằng 1 tiến trình app MỚI (RAM sạch, Flutter engine khởi động lại từ đầu),
// giống người dùng vuốt tắt app rồi bấm icon. Có 2 cách ra lệnh, đo y hệt nhau:
//
//  A. Tool trên PC (tools/real_bench.ps1, run_frontend.bat mục 3) – CÁCH CHÍNH:
//     PC chạy `am force-stop` (tắt hẳn app), rồi `am start ... --es bench_action run --es bench_screen ...`.
//     App đọc lệnh trong main() (MethodChannel "launchBench"), đo 1 lượt, in kết quả ra logcat:
//        [BENCH] {"id":..,"ok":true,...}   hoặc   [BENCH] {"id":..,"ok":false,"reason":".."}
//     PC đọc logcat, tắt app, chạy lượt kế. Lệnh phụ: bench_action=reset_results | clear_local | report.
//  B. Nút trong app (Hiệu năng & Demo > Đo trên app thật): app lưu kế hoạch vào SharedPreferences rồi tự kill
//     process (RestartActivity) và tự bật lại cho từng lượt.
//
// ĐỒNG HỒ: tính từ lúc Android TẠO PROCESS mới (Process.getStartUptimeMillis), không phải đồng hồ Dart:
//   - bootMs = process mới -> khung hình đầu tiên vẽ xong
//   - openMs = process mới -> danh sách có DỮ LIỆU THẬT trên màn hình (con số chính)
//
// Mỗi loại dữ liệu chạy 3 tình huống, lặp N lần (mặc định 3), thứ tự đảo luân phiên giữa các lần lặp:
//   - CHƯA tối ưu
//   - ĐÃ tối ưu · lần đầu: xóa SQLite + ảnh lưu trên máy TRƯỚC khi bật app (như vừa cài app)
//   - ĐÃ tối ưu · mở lại app: dữ liệu đã lưu từ lượt trước (như người dùng mở app lần 2)

import 'dart:async';
import 'dart:convert';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qlpt_frontend/Source/api/SyncedApi.dart';
import 'package:qlpt_frontend/Source/cache/MediaCachePolicy.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/landladyScreen.dart';
import 'package:qlpt_frontend/Source/security/Security.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../NetCounter.dart';
import '../PerfFlags.dart';
import '../PerfMonitor.dart';
import 'RealBench.dart';
import 'RealCompareScreen.dart';

/// 1 lượt đo.
class BenchStep {
  final String screen;
  final bool optimized;
  final BenchScenario scenario;
  final int rep;

  const BenchStep(this.screen, this.optimized, this.scenario, this.rep);

  BenchMode get mode => optimized ? BenchMode.after : BenchMode.before;

  /// rep 0 = lượt LÀM NÓNG (server + máy vừa khởi động), chạy đủ nhưng KHÔNG tính vào kết quả.
  bool get warmup => rep == 0;

  String get label =>
      '${realScreenById(screen)?.name ?? screen} – ${mode.label}${scenario == BenchScenario.none ? '' : ' · ${scenario.label}'} – '
      '${warmup ? 'làm nóng (không tính)' : 'lần $rep'}';

  Map<String, dynamic> toJson() => {'screen': screen, 'optimized': optimized, 'scenario': scenario.name, 'rep': rep};

  factory BenchStep.fromJson(Map j) => BenchStep(j['screen'] as String, j['optimized'] == true,
      BenchScenario.values.byName(j['scenario'] as String? ?? 'none'), (j['rep'] as num?)?.toInt() ?? 1);

  /// Kế hoạch chuẩn: mỗi lần lặp, mỗi loại dữ liệu 3 lượt. Lần lặp lẻ: CHƯA -> lần đầu -> mở lại;
  /// lần lặp chẵn: lần đầu -> mở lại -> CHƯA (để không chế độ nào luôn bị đo ngay sau 1 lượt nặng).
  /// "mở lại" luôn đứng ngay sau "lần đầu" của cùng loại dữ liệu -> chắc chắn có dữ liệu đã lưu.
  /// Trước khi đo: mỗi loại dữ liệu 1 lượt làm nóng mỗi chế độ (lượt đầu tiên sau khi cài app / bật server
  /// luôn chậm bất thường; không làm nóng thì chế độ nào chạy đầu sẽ bị thiệt).
  static List<BenchStep> plan(List<String> screens, int reps) => [
        for (final s in screens) ...[BenchStep(s, false, BenchScenario.none, 0), BenchStep(s, true, BenchScenario.cold, 0)],
        for (var r = 1; r <= reps; r++)
          for (final s in screens)
            ...(r.isOdd
                ? [BenchStep(s, false, BenchScenario.none, r), BenchStep(s, true, BenchScenario.cold, r), BenchStep(s, true, BenchScenario.warm, r)]
                : [BenchStep(s, true, BenchScenario.cold, r), BenchStep(s, true, BenchScenario.warm, r), BenchStep(s, false, BenchScenario.none, r)]),
      ];
}

class RestartBench {
  static const _planKey = 'real_bench_restart_plan_v2';
  static const _channel = MethodChannel('qlpt/app');

  /// Kế hoạch đang chạy (null = không đo).
  static Map<String, dynamic>? _plan;

  /// Lượt được ra lệnh từ PC (A): đo xong chỉ in kết quả, PC tự tắt app.
  static String? _hostId;

  static bool get active => _plan != null;

  // ------------------------------------------------------------------------------------------
  // BẮT ĐẦU TỪ NÚT TRONG APP (B)
  // ------------------------------------------------------------------------------------------

  static Future<void> start(List<String> screens, {int reps = 3, int scrollSeconds = 8}) async {
    RealBench.resetCancel();
    await RealBench.clear(screens); // chỉ thay kết quả của các loại dữ liệu đang đo lại
    _plan = {'steps': [for (final s in BenchStep.plan(screens, reps)) s.toJson()], 'index': 0, 'scroll': scrollSeconds};
    await _restartNow();
  }

  static Future<void> cancel() async {
    _plan = null;
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_planKey);
    RealBench.status.value = null;
  }

  /// Chuẩn bị cho lượt kế (xóa dữ liệu máy nếu là "lần đầu"), lưu kế hoạch rồi tắt hẳn app.
  static Future<void> _restartNow() async {
    final plan = _plan!;
    final steps = plan['steps'] as List;
    final step = BenchStep.fromJson(steps[plan['index'] as int] as Map);
    for (var i = 3; i > 0; i--) {
      RealBench.status.value = 'Lượt ${plan['index'] + 1}/${steps.length}: ${step.label}\nTẮT APP sau $i giây, app sẽ tự bật lại...';
      await Future<void>.delayed(const Duration(seconds: 1));
      if (_plan == null) return; // đã hủy
    }
    if (step.scenario == BenchScenario.cold) await clearLocal();
    plan['savedAt'] = DateTime.now().millisecondsSinceEpoch;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_planKey, jsonEncode(plan));
    try {
      await _channel.invokeMethod('restart');
    } on MissingPluginException {
      RealBench.status.value = 'Thiết bị này không hỗ trợ tự khởi động lại (chỉ có trên Android).';
      await cancel();
    }
  }

  /// Xóa mọi dữ liệu app tự lưu trên máy (database phụ SQLite + ảnh cache) – KHÔNG xóa phiên đăng nhập.
  static Future<void> clearLocal() async {
    await SyncedApi.clear();
    await MediaCachePolicy.clearAll();
    PaintingBinding.instance.imageCache
      ..clear()
      ..clearLiveImages();
  }

  // ------------------------------------------------------------------------------------------
  // SAU KHI APP BẬT LẠI
  // ------------------------------------------------------------------------------------------

  static void _log(Map<String, dynamic> m) => debugPrint('[BENCH] ${jsonEncode(m)}');

  /// Gọi trong main() SAU PerfFlags.load() + RealBench.init(), TRƯỚC runApp().
  static Future<void> prepareBoot() async {
    try {
      // A. Lệnh từ PC
      final launch = await _channel.invokeMapMethod<String, dynamic>('launchBench');
      if (launch != null && launch['bench_action'] != null) {
        final action = launch['bench_action'].toString();
        final id = launch['bench_id']?.toString() ?? action;
        switch (action) {
          case 'reset_results':
            await RealBench.clear();
            _log({'id': id, 'done': action});
            return;
          case 'clear_local':
            await clearLocal();
            _log({'id': id, 'done': action});
            return;
          case 'report':
            for (final line in RealBench.markdown().split('\n')) {
              debugPrint('[REAL] $line');
            }
            _log({'id': id, 'done': action});
            return;
          case 'run':
            final step = BenchStep(
              launch['bench_screen']?.toString() ?? '',
              launch['bench_opt']?.toString() == 'true',
              BenchScenario.values.byName(launch['bench_scenario']?.toString() ?? 'none'),
              int.tryParse(launch['bench_rep']?.toString() ?? '') ?? 1,
            );
            _hostId = id;
            _plan = {
              'steps': [step.toJson()],
              'index': 0,
              'scroll': int.tryParse(launch['bench_scroll']?.toString() ?? '') ?? 8,
            };
        }
      }
      // B. Kế hoạch do nút trong app lưu lại
      if (_plan == null) {
        final prefs = await SharedPreferences.getInstance();
        final raw = prefs.getString(_planKey);
        if (raw == null) return;
        final plan = Map<String, dynamic>.from(jsonDecode(raw) as Map);
        final fresh = DateTime.now().millisecondsSinceEpoch - ((plan['savedAt'] as int?) ?? 0) < 120000;
        if (!fresh || (plan['index'] as int) >= (plan['steps'] as List).length) {
          await prefs.remove(_planKey); // kế hoạch cũ (app bị tắt giữa chừng hôm trước) -> bỏ
          return;
        }
        _plan = plan;
      }
      final step = BenchStep.fromJson((_plan!['steps'] as List)[_plan!['index'] as int] as Map);
      for (final f in PerfFlags.optimizations) {
        f.notifier.value = step.optimized; // chỉ đổi tạm, không ghi đè cài đặt đã lưu
      }
      PerfFlags.showOverlay.notifier.value = true; // hiện bảng FPS/RAM cho người xem
    } catch (e) {
      debugPrint('[BENCH] prepareBoot lỗi: $e');
    }
  }

  static Future<int?> _processAgeMs() async {
    try {
      return await _channel.invokeMethod<int>('processAgeMs');
    } catch (_) {
      return null;
    }
  }

  /// Gọi ngay sau runApp(): đợi khung hình đầu, mở màn cần đo, đo, kiểm tra hợp lệ, lưu, rồi chuyển lượt kế.
  static Future<void> resumeAfterBoot() async {
    final plan = _plan;
    if (plan == null) return;
    await WidgetsBinding.instance.endOfFrame; // khung hình đầu tiên đã vẽ
    final bootMs = await _processAgeMs() ?? -1;

    final steps = plan['steps'] as List;
    final index = plan['index'] as int;
    final step = BenchStep.fromJson(steps[index] as Map);
    final screen = realScreenById(step.screen);
    final scrollSeconds = plan['scroll'] as int? ?? 8;
    final title = _hostId != null ? 'PC đo: ${step.label}' : 'Lượt ${index + 1}/${steps.length}: ${step.label}';

    NavigatorState? nav;
    while ((nav = PerfMonitor.navigatorKey.currentState) == null) {
      await Future<void>.delayed(const Duration(milliseconds: 10));
    }

    String? reason;
    BenchRun? run;
    if (screen == null) {
      reason = 'Không có loại dữ liệu "${step.screen}"';
    } else if ((await Security.getToken() ?? '').isEmpty) {
      reason = 'Chưa đăng nhập: mở app, đăng nhập tài khoản CHỦ TRỌ 1 lần rồi đo lại';
    } else if (bootMs < 0) {
      reason = 'Máy không cho đọc thời điểm tạo process (cần Android 7+)';
    }

    if (reason == null) {
      await NetCounter.reset();
      PerfCounters.itemBuilds = 0;
      PerfMonitor.instance.startRecording('${screen!.name} [${step.mode.label}] tắt/bật app');
      RealBench.status.value = '$title\nApp vừa bật lại (khung hình đầu sau $bootMs ms), đang tải dữ liệu thật...';
      final key = GlobalKey();
      final route = MaterialPageRoute<void>(builder: (_) => KeyedSubtree(key: key, child: screen.build()));
      unawaited(nav!.push(route));
      int? openMs;
      PerfReport? loadReport;
      PerfReport? scrollReport;
      int openBuilds = 0, scrollBuilds = 0, updateBuilds = -1;
      double updateMs = -1;
      try {
        final pos = await RealBench.waitForContent(key, timeout: const Duration(seconds: 150));
        openMs = await _processAgeMs();
        RealBench.status.value = '$title\nTHẤY DỮ LIỆU sau $openMs ms (tính từ lúc bật app). Đang tự cuộn ${scrollSeconds}s...';
        await Future<void>.delayed(const Duration(milliseconds: 600));
        // Tách 2 pha: pha TẢI (bật app -> thấy dữ liệu) và pha CUỘN (cùng số giây cho cả 2 chế độ).
        // FPS / giật / RAM trung bình chỉ tính ở pha cuộn: nếu tính cả pha tải thì vòng xoay loading
        // (rất nhẹ, ~60 FPS) của bản tải chậm sẽ kéo FPS trung bình lên -> so sánh không công bằng.
        loadReport = PerfMonitor.instance.stopRecording();
        openBuilds = PerfCounters.itemBuilds;
        PerfMonitor.instance.startRecording('${screen.name} [${step.mode.label}] cuộn');
        await RealBench.autoScroll(pos, Duration(seconds: scrollSeconds));
        scrollReport = PerfMonitor.instance.stopRecording();
        scrollBuilds = PerfCounters.itemBuilds - openBuilds;
        // Pha 3 (ngoài số đo cuộn): dữ liệu 1 dòng đổi -> bao nhiêu dòng phải build lại, mất bao lâu tới khi vẽ xong
        final touch = PerfCounters.updateOneItem;
        if (touch != null) {
          await Future<void>.delayed(const Duration(milliseconds: 300));
          final before = PerfCounters.rowBuilds;
          final sw = Stopwatch()..start();
          touch();
          await WidgetsBinding.instance.endOfFrame;
          sw.stop();
          updateBuilds = PerfCounters.rowBuilds - before;
          updateMs = sw.elapsedMicroseconds / 1000;
        }
        // Dừng ghi NGAY khi hết cuộn (cửa sổ cuối dở dang được tính đúng theo thời gian thực có cuộn).
        // Trước đây đợi thêm 1,1s đứng yên -> mẫu cuối chỉ có vài khung hình -> "FPS thấp nhất" sai, nhảy lung tung.
      } catch (e) {
        reason = e.toString().replaceAll('TimeoutException: ', '');
      }
      final report = scrollReport ?? PerfMonitor.instance.stopRecording();
      // Việc ghi SQLite đã hoãn tới lúc rảnh: đợi ghi xong (NGOÀI thời gian đo) để lượt "mở lại app" có dữ liệu
      await SyncedApi.flushPending();
      final bytes = await NetCounter.bytesSinceReset();
      if (reason == null) {
        if (NetCounter.requests == 0) {
          reason = 'Không có request nào tới server trong lượt đo (không phải dữ liệu từ server)';
        } else if (report == null || report.samples.length < 3) {
          reason = 'Quá ít mẫu FPS/RAM';
        } else if (report.avgFps <= 0) {
          reason = 'Không ghi được khung hình nào khi cuộn';
        }
      }
      if (reason == null) {
        run = BenchRun(
          screen: screen.id,
          mode: step.mode,
          scenario: step.scenario,
          rep: step.rep,
          at: DateTime.now(),
          build: PerfFlags.buildLabel,
          bootMs: bootMs,
          openMs: openMs!,
          avgFps: report!.avgFps,
          minFps: report.minFps,
          jankPct: report.jankPercent,
          worstMs: report.worstMs,
          avgRss: report.avgRss,
          maxRss: math.max(report.maxRss, loadReport?.maxRss ?? 0),
          maxImageMb: math.max(report.maxImageMb, loadReport?.maxImageMb ?? 0),
          netKb: bytes / 1024,
          netRequests: NetCounter.requests,
          itemBuilds: openBuilds,
          scrollBuilds: scrollBuilds,
          updateBuilds: updateBuilds,
          updateMs: updateMs,
          loadJankPct: loadReport?.jankPercent ?? 0,
          seconds: report.duration.inSeconds,
          fpsSeries: [for (final s in report.samples) s.fps],
          rssSeries: [for (final s in report.samples) s.rssMb < 0 ? 0 : s.rssMb],
          imageSeries: [for (final s in report.samples) s.imageCacheMb],
        );
      }
    }

    if (step.warmup) {
      _log({'id': _hostId ?? '$index', 'ok': run != null, 'warmup': true, if (run != null) 'openMs': run.openMs, if (reason != null) 'reason': reason});
      RealBench.status.value = '$title\nLượt làm nóng xong (không tính).';
    } else if (run != null) {
      await RealBench.add(run);
      final j = run.toJson()..removeWhere((k, _) => k == 'fps' || k == 'rss' || k == 'img');
      _log({'id': _hostId ?? '$index', 'ok': true, ...j});
      RealBench.status.value = '$title\nXONG: thấy dữ liệu sau ${run.openMs} ms, FPS ${run.avgFps.round()}, RAM max ${run.maxRss.round()} MB';
    } else {
      await RealBench.reject(RejectedRun(step.screen, step.label, reason!, DateTime.now()));
      _log({'id': _hostId ?? '$index', 'ok': false, 'reason': reason, 'label': step.label});
      RealBench.status.value = '$title\nLOẠI lượt này: $reason';
      await Future<void>.delayed(const Duration(seconds: 2));
    }

    if (_hostId != null) return; // PC sẽ tắt app và ra lệnh lượt kế
    if (_plan == null) return; // người dùng bấm Hủy trong lúc đo
    plan['index'] = index + 1;
    if (index + 1 < steps.length && !RealBench.cancelled) {
      await _restartNow();
      return;
    }
    // Hết kế hoạch: trả công tắc về cài đặt đã lưu, mở màn chính + màn kết quả
    await cancel();
    await PerfFlags.restoreSaved();
    for (final line in RealBench.markdown().split('\n')) {
      debugPrint('[REAL] $line'); // xem bằng: adb logcat | findstr REAL
    }
    nav!.pushAndRemoveUntil(MaterialPageRoute<void>(builder: (_) => const LandladyScreen()), (_) => false);
    unawaited(nav.push(MaterialPageRoute<void>(builder: (_) => const RealCompareScreen())));
  }
}

/// Dải thông báo dưới màn hình khi đang đo, có nút Hủy.
class BenchBanner extends StatelessWidget {
  final Widget child;

  const BenchBanner({super.key, required this.child});

  @override
  Widget build(BuildContext context) {
    return Stack(children: [
      child,
      ValueListenableBuilder<String?>(
        valueListenable: RealBench.status,
        builder: (context, s, _) {
          if (s == null) return const SizedBox.shrink();
          return Positioned(
            left: 8,
            right: 8,
            bottom: 24,
            child: Material(
              color: Colors.black.withValues(alpha: 0.82),
              borderRadius: BorderRadius.circular(10),
              child: Padding(
                padding: const EdgeInsets.fromLTRB(12, 8, 4, 8),
                child: Row(children: [
                  const Icon(Icons.speed, color: Colors.amber, size: 20),
                  const SizedBox(width: 8),
                  Expanded(child: Text(s, style: const TextStyle(color: Colors.white, fontSize: 12.5))),
                  TextButton(
                    onPressed: () {
                      RealBench.cancel();
                      RestartBench.cancel();
                    },
                    child: const Text('Hủy', style: TextStyle(color: Colors.amber)),
                  ),
                ]),
              ),
            ),
          );
        },
      ),
    ]);
  }
}
