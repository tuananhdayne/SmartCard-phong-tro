// Đường dẫn: lib/Source/api/Card_quet/Card_quetAPI.dart

import 'dart:convert';
import 'package:crypto/crypto.dart';
import 'package:http/http.dart' as http;
import 'package:qlpt_frontend/Source/api/API_total.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardAPI.dart' show CardHttp;

import 'Card_Quet_DTO.dart';

class CardQuetAPI {
  static const String _base = '/api/kiosk';
  static const Duration _timeout = Duration(seconds: 25);

  /// Lắng nghe lượt quẹt thẻ mới nhất từ đầu đọc Java Card qua Spring Boot.
  static Future<KioskPollResult> poll({int afterTapId = 0}) async {
    final data = await _get('$_base/poll?afterTapId=$afterTapId');
    return KioskPollResult.fromJson(CardHttp.map(data));
  }

  /// Quẹt thủ công: kiểm tra thẻ đang đặt trên đầu đọc.
  static Future<KioskScanResult> scan() async {
    final data = await _get('$_base/scan');
    return KioskScanResult.fromJson(CardHttp.map(data));
  }

  /// Nhập PIN -> giải mã AES toàn bộ thông tin, ảnh và số dư trên chip.
  static Future<KioskChipInfo> readChip(String cardUid, String pin) async {
    final data = await _post('$_base/read-chip', {
      'cardUid': cardUid,
      'pin': pin,
    });
    return KioskChipInfo.fromJson(CardHttp.map(data));
  }

  /// Xác thực RSA mở cổng / tủ bưu kiện / mượn trả vật dụng.
  static Future<SwipeResult> access({
    required String cardUid,
    required String pin,
    required String action, // DOOR_IN | DOOR_OUT | LOCKER_OPEN | ITEM_BORROW | ITEM_RETURN
    String deviceId = 'KIOSK-TERMINAL',
    String? note,
  }) async {
    final data = await _post('$_base/access', {
      'cardUid': cardUid,
      'pin': pin,
      'action': action,
      'deviceId': deviceId,
      if (note != null && note.trim().isNotEmpty) 'note': note.trim(),
    });
    return SwipeResult.fromJson(CardHttp.map(data));
  }

  /// Gửi mã OTP 6 số về app người thuê để xác nhận thanh toán tại trạm.
  static Future<WalletOtpTicket> requestWalletOtp({
    required String cardUid,
    required int amount,
    String type = 'DEBIT',
    String deviceId = 'KIOSK-TERMINAL',
  }) async {
    final data = await _post('$_base/wallet/otp', {
      'cardUid': cardUid,
      'type': type,
      'amount': amount,
      'deviceId': deviceId,
    });
    return WalletOtpTicket.fromJson(CardHttp.map(data));
  }

  /// Nhập OTP + PIN -> trừ tiền trên chip & đối soát biên lai MAC.
  static Future<WalletResult> executeWallet({
    required String cardUid,
    required int amount,
    required String requestId,
    required String otp,
    required String pin,
    String type = 'DEBIT',
    String? description,
  }) async {
    final data = await _post('$_base/wallet/execute', {
      'cardUid': cardUid,
      'type': type,
      'amount': amount,
      'requestId': requestId,
      'otp': otp,
      'pin': pin,
      if (description != null && description.trim().isNotEmpty) 'description': description.trim(),
    });
    return WalletResult.fromJson(CardHttp.map(data));
  }

  // ============================ HTTP ============================
  // Máy kiosk ký mọi request bằng khóa RIÊNG của máy (server: app.card.terminal-secrets, CardGatewayAuthFilter):
  //   HMAC-SHA256( timestamp \n METHOD \n path \n SHA256_HEX_HOA(body) ) -> Base64
  // Khóa KHÔNG nằm trong code: flutter run --dart-define-from-file=dart_defines.json
  // (file sinh bằng: java tools/GenSecrets.java ở thư mục gốc repo, không commit)
  static const String _kioskId = String.fromEnvironment('KIOSK_ID', defaultValue: 'KIOSK-APP-01');
  static const String _kioskSecret = String.fromEnvironment('KIOSK_SECRET');

  static Map<String, String> _signedHeaders(String method, String path, List<int> body) {
    if (_kioskSecret.isEmpty) {
      throw StateError('Thiếu KIOSK_SECRET – chạy app với --dart-define-from-file=dart_defines.json');
    }
    final ts = DateTime.now().millisecondsSinceEpoch.toString();
    final bodyHash = sha256.convert(body).toString().toUpperCase();
    final canonical = '$ts\n$method\n${Uri.parse(path).path}\n$bodyHash';
    final sig = base64Encode(Hmac(sha256, utf8.encode(_kioskSecret)).convert(utf8.encode(canonical)).bytes);
    return {
      ...ApiTotal.publicHeaders,
      'X-Gateway-Id': _kioskId,
      'X-Gateway-Timestamp': ts,
      'X-Gateway-Signature': sig,
    };
  }

  static Future<dynamic> _get(String path) async {
    final res = await http
        .get(Uri.parse('${ApiTotal.baseUrl}$path'), headers: _signedHeaders('GET', path, const []))
        .timeout(_timeout);
    return CardHttp.handle(res.statusCode, res.bodyBytes);
  }

  static Future<dynamic> _post(String path, Map<String, dynamic> body) async {
    final bytes = utf8.encode(jsonEncode(body)); // ký đúng các byte gửi đi
    final res = await http
        .post(
      Uri.parse('${ApiTotal.baseUrl}$path'),
      headers: _signedHeaders('POST', path, bytes),
      body: bytes,
    )
        .timeout(_timeout);
    return CardHttp.handle(res.statusCode, res.bodyBytes);
  }
}