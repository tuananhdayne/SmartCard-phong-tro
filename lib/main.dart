import 'package:flutter/foundation.dart'; // Thư viện an toàn dùng để check nền tảng
import 'package:flutter/material.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:qlpt_frontend/Source/scr/servicesGG/NotificationService.dart';
import 'Source/scr/Login/LoginScreen.dart';
import 'Source/api/API_total.dart';
import 'Source/local/LocalDb.dart';
import 'Source/perf/PerfFlags.dart';
import 'Source/perf/NetCounter.dart';
import 'Source/perf/PerfMonitor.dart';
import 'Source/perf/PerfOverlay.dart';
import 'Source/perf/real/RealBench.dart';
import 'Source/perf/real/RestartBench.dart';

import 'firebase_options.dart';

void main() async {
  // 1. Bắt buộc có dòng này
  WidgetsFlutterBinding.ensureInitialized();
  NetCounter.install(); // Đếm mọi request HTTP của app (chỉ đếm, dùng cho bài đo trên app thật)
  // Dò địa chỉ server (IP build / adb reverse / emulator) song song với khởi tạo Firebase
  final hostReady = ApiTotal.resolveHost();

  // 2. Kiểm tra nền tảng an toàn (Không dùng dart:io nữa)
  bool isWindowsOrLinux = !kIsWeb &&
      (defaultTargetPlatform == TargetPlatform.windows || defaultTargetPlatform == TargetPlatform.linux);

  try {
    if (!isWindowsOrLinux) {
      // Nếu là Web, Android, iOS, macOS -> Khởi tạo Firebase bình thường
      await Firebase.initializeApp(
        options: DefaultFirebaseOptions.currentPlatform,
      );

      // 3. Chỉ khởi tạo Push Notification trên App (Android/iOS) để Web không bị kẹt
      if (!kIsWeb) {
        await NotificationService.init();
        print("Đã khởi tạo Firebase và Notification (Mobile) thành công!");
      } else {
        print("Đang chạy trên Web. Tạm thời tắt Local Notification để tránh lỗi.");
      }
    } else {
      // Nếu là Windows/Linux -> Bỏ qua Firebase
      print("Đang chạy trên Windows/Linux. Tạm thời vô hiệu hóa Firebase.");
    }
  } catch (e) {
    print("Lỗi khởi tạo hệ thống: $e");
  }

  await hostReady;
  // Cấu hình bật/tắt tối ưu + bảng FPS/RAM (màn "Hiệu năng & Demo")
  await PerfFlags.load();
  // Kết quả các lượt đo "tắt hẳn app rồi bật lại" (để vẽ biểu đồ so sánh)
  await RealBench.init();
  await RestartBench.prepareBoot(); // Bài đo "tắt hẳn app rồi bật lại": đặt chế độ CHƯA/ĐÃ tối ưu cho lượt này
  // TỐI ƯU: mở sẵn database phụ (SQLite) song song với lúc vẽ khung hình đầu, để màn đầu tiên gọi API không phải
  // chờ mở file DB (~100ms trên máy yếu) rồi mới được gửi request.
  if (PerfFlags.etagLocalDb.value) LocalDb.warmUp();

  // 4. Chạy ứng dụng
  runApp(const MyApp());
  RestartBench.resumeAfterBoot(); // Nếu đang trong bài đo: tự mở màn cần đo, đo, rồi chuyển lượt kế
}

class MyApp extends StatelessWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      navigatorKey: PerfMonitor.navigatorKey,
      builder: (context, child) => PerfOverlayHost(child: BenchBanner(child: child ?? const SizedBox.shrink())),
      title: 'Quản Lý Phòng Trọ',
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.blueAccent),
        useMaterial3: true,
      ),
      home: const LoginScreen(),
    );
  }
}