// Đường dẫn: lib/Source/api/Card_quet/Card_quetAPI.dart

import 'dart:convert';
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

  // ============================ HTTP (Chỉ dùng publicHeaders) ============================
  static Future<dynamic> _get(String path) async {
    final res = await http
        .get(Uri.parse('${ApiTotal.baseUrl}$path'), headers: ApiTotal.publicHeaders)
        .timeout(_timeout);
    return CardHttp.handle(res.statusCode, res.bodyBytes);
  }

  static Future<dynamic> _post(String path, Map<String, dynamic> body) async {
    final res = await http
        .post(
      Uri.parse('${ApiTotal.baseUrl}$path'),
      headers: ApiTotal.publicHeaders,
      body: jsonEncode(body),
    )
        .timeout(_timeout);
    return CardHttp.handle(res.statusCode, res.bodyBytes);
  }
}