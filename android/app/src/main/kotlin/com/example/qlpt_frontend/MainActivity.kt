package com.example.qlpt_frontend

import android.content.Intent
import android.os.Process
import android.os.SystemClock
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        // Kênh "qlpt/app": phục vụ bài đo "tắt hẳn app rồi bật lại" (Hồ sơ > Hiệu năng & Demo > Đo trên app thật)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "qlpt/app").setMethodCallHandler { call, result ->
            when (call.method) {
                "restart" -> {
                    result.success(null)
                    // Mở RestartActivity ở process riêng (":restart"), process đó sẽ kill process app hiện tại
                    // rồi mở lại app từ đầu = giống hệt người dùng vuốt tắt app rồi bấm icon mở lại.
                    val i = Intent(this, RestartActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(RestartActivity.EXTRA_PID, Process.myPid())
                    startActivity(i)
                    finishAffinity()
                }
                // Số ms từ lúc Android TẠO PROCESS này tới giờ. Đồng hồ đo bắt đầu đúng lúc app được bật lại
                // (trước cả khi Flutter engine khởi động), không phụ thuộc đồng hồ của Dart.
                "processAgeMs" -> result.success(
                    if (android.os.Build.VERSION.SDK_INT >= 24) SystemClock.uptimeMillis() - Process.getStartUptimeMillis()
                    else null
                )
                // Tổng byte hệ điều hành đã nhận qua mạng cho app này (JSON + ảnh + header), -1 nếu máy không hỗ trợ
                "uidRxBytes" -> result.success(android.net.TrafficStats.getUidRxBytes(Process.myUid()))
                // Lệnh đo do tool trên PC gửi kèm lúc mở app: adb shell am start ... --es bench_action run ...
                // Chỉ đọc các khóa bắt đầu bằng "bench_".
                "launchBench" -> {
                    val extras = intent?.extras
                    val map = HashMap<String, Any?>()
                    extras?.keySet()?.filter { it.startsWith("bench_") }?.forEach { k ->
                        @Suppress("DEPRECATION")
                        map[k] = extras.get(k)?.toString()
                    }
                    // Dùng 1 lần: app có bị Android tạo lại Activity cũng không chạy lại lệnh cũ
                    intent?.replaceExtras(null as android.os.Bundle?)
                    result.success(if (map.isEmpty()) null else map)
                }
                else -> result.notImplemented()
            }
        }
    }
}
