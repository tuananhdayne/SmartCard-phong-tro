// Đường dẫn: lib/Source/api/API_total.dart

import 'dart:io' show Platform, Socket;
import 'package:flutter/foundation.dart' show kIsWeb, debugPrint;
import 'package:shared_preferences/shared_preferences.dart';
import 'package:encrypt/encrypt.dart' as enc;
import 'package:pointycastle/asymmetric/api.dart';
import 'package:qlpt_frontend/Source/security/Security.dart';

class ApiTotal {
  // IP máy chạy backend khi dùng ĐIỆN THOẠI THẬT. Truyền lúc chạy, khỏi sửa code:
  //   flutter run --dart-define=API_HOST=192.168.1.5   (hoặc 127.0.0.1 kèm "adb reverse tcp:8080 tcp:8080")
  static const String physicalDeviceIP = String.fromEnvironment('API_HOST');

  // Khóa Public Key chuẩn X.509 (OpenSSL generated - Khớp 100% với Private Key bên dưới)
  static const String _rawPublicKey =
      "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAk4kLuC4HHJPFGn0oO930xw7jf4jJ64drNpRb0WrP1V71a6JCkpfusYIWYRsO4msbus8VqskMkXh1mZaEPs/OG/26vav63MHLRDSNOw8ng99OAeoI2mHuA8LcZD6kb+XkbQ3tGrCN8hqkGYzgL6cvHxbTV9MqNZxNru2brkd5QQgSPZLKhk8MTYgQxoX2Ml4yHCy5AASDjdAOlrhgTjpo/gw2oK+zx/GJHqGuIU50qVPVWclDBf31MxIx3JvRJO+VHpYE5JCOXZ8pFpjU/QB8upPMsQpJ0Nc16Obn+hOkk3YliWt0A9FAhiGfUZcMhG2D6mGV8+/Ai22BFtqE3Y9EFQIDAQAB";

  static enc.Encrypter? _cachedEncrypter;

  static enc.Encrypter get _encrypter {
    if (_cachedEncrypter == null) {
      final String cleanKey = _rawPublicKey.replaceAll(RegExp(r'\s+'), '');
      final String formattedKey =
          "-----BEGIN PUBLIC KEY-----\n$cleanKey\n-----END PUBLIC KEY-----";
      final parser = enc.RSAKeyParser();
      final RSAPublicKey publicKey = parser.parse(formattedKey) as RSAPublicKey;
      _cachedEncrypter = enc.Encrypter(enc.RSA(publicKey: publicKey));
    }
    return _cachedEncrypter!;
  }

  static const int port = 8080;

  /// Host đã dò được lúc khởi động (xem [resolveHost]). null = chưa dò -> dùng mặc định theo nền tảng.
  static String? _resolvedHost;
  static String get host => _resolvedHost ?? _defaultHost;

  static String get _defaultHost {
    if (physicalDeviceIP.isNotEmpty) return physicalDeviceIP;
    // Web: gọi server trên CHÍNH máy đang phục vụ trang (mở từ điện thoại qua http://192.168.x.x:5000 thì gọi 192.168.x.x:8080)
    if (kIsWeb) return Uri.base.host.isEmpty ? "localhost" : Uri.base.host;
    if (Platform.isAndroid) return "10.0.2.2";
    if (Platform.isIOS) return "127.0.0.1";
    return "localhost";
  }

  static String get baseUrl => "http://$host:$port";

  static const String _hostPrefKey = 'api_last_good_host';

  /// DÒ SERVER LÚC MỞ APP (gọi 1 lần trong main()).
  /// Trước đây host bị "nướng" cứng lúc build: build thiếu --dart-define=API_HOST -> app gọi 10.0.2.2
  /// (chỉ emulator của Google hiểu), LDPlayer/điện thoại thật không tới được -> "không kết nối được server".
  /// Đổi Wi-Fi -> IP máy tính đổi -> APK cũ cũng hỏng. Giờ app thử song song các địa chỉ, lấy cái đầu tiên mở được cổng 8080:
  ///   1. API_HOST truyền lúc build   2. 127.0.0.1 (khi PC chạy "adb reverse tcp:8080 tcp:8080")
  ///   3. 10.0.2.2 (emulator Android Studio)   4. 10.0.3.2 (Genymotion)   5. host dò được lần trước
  /// Mất tối đa ~1,2 giây khi KHÔNG địa chỉ nào sống (server tắt); bình thường vài ms.
  static Future<void> resolveHost() async {
    if (kIsWeb) return;
    final prefs = await SharedPreferences.getInstance();
    final saved = prefs.getString(_hostPrefKey);
    final candidates = <String>{
      if (physicalDeviceIP.isNotEmpty) physicalDeviceIP,
      '127.0.0.1',
      if (Platform.isAndroid) ...['10.0.2.2', '10.0.3.2'],
      if (saved != null && saved.isNotEmpty) saved,
    }.toList();
    // Thử tất cả CÙNG LÚC, nhưng chọn theo thứ tự ưu tiên ở trên
    final probes = [for (final h in candidates) _canConnect(h)];
    for (var i = 0; i < candidates.length; i++) {
      if (await probes[i]) {
        _resolvedHost = candidates[i];
        if (saved != candidates[i]) await prefs.setString(_hostPrefKey, candidates[i]);
        debugPrint('[API] Server: http://${candidates[i]}:$port');
        return;
      }
    }
    debugPrint('[API] Không địa chỉ nào tới được server (${candidates.join(', ')}), dùng mặc định $_defaultHost');
  }

  static Future<bool> _canConnect(String h) async {
    try {
      final s = await Socket.connect(h, port, timeout: const Duration(milliseconds: 1200));
      s.destroy();
      return true;
    } catch (_) {
      return false;
    }
  }

  static Map<String, String> get publicHeaders {
    final String timestamp = DateTime.now().millisecondsSinceEpoch.toString();
    final encrypted = _encrypter.encrypt(timestamp);
    final String safePayload = encrypted.base64.replaceAll(RegExp(r'\s+'), '');

    return {
      "Content-Type": "application/json; charset=UTF-8",
      "X-App-RSA-Payload": safePayload,
    };
  }

  static Future getAuthHeaders() async {
    final headers = Map<String, String>.from(publicHeaders);
    String? token = await Security.getToken();
    if (token != null && token.isNotEmpty) {
      headers['Authorization'] = 'Bearer $token';
    }
    return headers;
  }
}