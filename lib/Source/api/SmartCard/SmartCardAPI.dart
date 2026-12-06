// Đường dẫn: lib/Source/api/SmartCard/SmartCardAPI.dart
//
// API thẻ thông minh cho CHỦ TRỌ (/api/landlady/cards). Mọi thao tác chip đi qua server -> Card Bridge.
// Response được giải mã ở isolate phụ (JsonIsolate) khi lớn.

import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart';
import 'package:qlpt_frontend/Source/api/API_total.dart';
import 'package:qlpt_frontend/Source/api/JsonIsolate.dart';

import 'SmartCardDTO.dart';

/// HTTP dùng chung cho các API thẻ (chủ trọ + người thuê).
class CardHttp {
  static const Duration _timeout = Duration(seconds: 30);

  static Future<dynamic> send(String method, String path, {Object? body}) async {
    try {
      return await _send(method, path, body: body);
    } on TimeoutException {
      throw CardApiException(0, 'Máy chủ không phản hồi (quá 30 giây). Kiểm tra server và đầu đọc thẻ đã bật chưa');
    } on SocketException {
      throw CardApiException(0, 'Không kết nối được máy chủ. Kiểm tra mạng / server đã bật chưa');
    } on http.ClientException {
      throw CardApiException(0, 'Mất kết nối tới máy chủ, hãy thử lại');
    }
  }

  static Future<dynamic> _send(String method, String path, {Object? body}) async {
    final headers = Map<String, String>.from(await ApiTotal.getAuthHeaders() as Map);
    final uri = Uri.parse('${ApiTotal.baseUrl}$path');
    final encoded = body == null ? null : jsonEncode(body);
    late http.Response res;
    switch (method) {
      case 'GET':
        res = await http.get(uri, headers: headers).timeout(_timeout);
        break;
      case 'PUT':
        res = await http.put(uri, headers: headers, body: encoded).timeout(_timeout);
        break;
      case 'DELETE':
        res = await http.delete(uri, headers: headers, body: encoded).timeout(_timeout);
        break;
      default:
        res = await http.post(uri, headers: headers, body: encoded ?? '{}').timeout(_timeout);
    }
    return handle(res.statusCode, res.bodyBytes);
  }

  static Future<dynamic> handle(int status, Uint8List bytes) async {
    if (status == 204 || bytes.isEmpty) {
      if (status >= 400) throw CardApiException(status, 'Lỗi máy chủ ($status)');
      return null;
    }
    dynamic data;
    try {
      data = await JsonIsolate.decode(bytes);
    } catch (_) {
      data = utf8.decode(bytes, allowMalformed: true); // VD: thông báo chống spam dạng text
    }
    if (status >= 200 && status < 300) return data;
    if (data is Map) {
      throw CardApiException(
        status,
        (data['message'] ?? data['error'] ?? 'Lỗi ($status)').toString(),
        pinTriesRemaining: data['pinTriesRemaining'] is int ? data['pinTriesRemaining'] as int : null,
      );
    }
    throw CardApiException(status, data.toString());
  }

  static Map<String, dynamic> map(dynamic d) => Map<String, dynamic>.from(d as Map);
}

class SmartCardAPI {
  static const String _base = '/api/landlady/cards';

  // ============================ DANH SÁCH / CHI TIẾT ============================
  static Future<PageResult<SmartCardItem>> list({int page = 0, int size = 20, String? status}) async {
    final q = 'page=$page&size=$size${status == null ? '' : '&status=$status'}';
    final data = await CardHttp.send('GET', '$_base?$q');
    return PageResult.fromJson(CardHttp.map(data), SmartCardItem.fromJson);
  }

  static Future<SmartCardDetail> detail(int id) async =>
      SmartCardDetail.fromJson(CardHttp.map(await CardHttp.send('GET', '$_base/$id')));

  static Future<PageResult<CardLogItem>> logs(int id, {int page = 0, int size = 20}) async =>
      PageResult.fromJson(CardHttp.map(await CardHttp.send('GET', '$_base/$id/logs?page=$page&size=$size')), CardLogItem.fromJson);

  static Future<PageResult<CardTransactionItem>> transactions(int id, {int page = 0, int size = 20}) async =>
      PageResult.fromJson(CardHttp.map(await CardHttp.send('GET', '$_base/$id/transactions?page=$page&size=$size')),
          CardTransactionItem.fromJson);

  // ============================ ĐẦU ĐỌC ============================
  static Future<Map<String, dynamic>> readerStatus() async => CardHttp.map(await CardHttp.send('GET', '$_base/reader'));

  /// {cardUid, registered, cardId?, status?, roomNumber?}
  static Future<Map<String, dynamic>> inspectReader() async =>
      CardHttp.map(await CardHttp.send('GET', '$_base/reader/inspect'));

  /// Chỉ dùng ở chế độ giả lập (SIM): tạo & cắm 1 thẻ trắng mới.
  // ============================ CẤP / SỬA ============================
  static Future<SmartCardDetail> issue({
    required int roomId,
    required Uint8List photoBytes,
    String? holderName,
    DateTime? dateOfBirth,
    DateTime? expiryDate,
  }) async {
    final req = http.MultipartRequest('POST', Uri.parse('${ApiTotal.baseUrl}$_base/issue'));
    req.headers.addAll(await _multipartHeaders());
    req.files.add(http.MultipartFile.fromString(
      'data',
      jsonEncode({
        'roomId': roomId,
        if (holderName != null && holderName.trim().isNotEmpty) 'holderName': holderName.trim(),
        if (dateOfBirth != null) 'dateOfBirth': _iso(dateOfBirth),
        if (expiryDate != null) 'expiryDate': _iso(expiryDate),
      }),
      contentType: MediaType('application', 'json'),
    ));
    req.files.add(http.MultipartFile.fromBytes('photo', photoBytes, filename: 'photo.jpg', contentType: MediaType('image', 'jpeg')));
    return SmartCardDetail.fromJson(CardHttp.map(await _sendMultipart(req)));
  }

  /// Đổi ảnh thẻ – [pin] của người thuê (chip kiểm), bắt buộc.
  static Future<SmartCardDetail> updatePhoto(int id, Uint8List photoBytes, String pin) async {
    final req = http.MultipartRequest('POST', Uri.parse('${ApiTotal.baseUrl}$_base/$id/photo'));
    req.headers.addAll(await _multipartHeaders());
    req.fields['pin'] = pin;
    req.files.add(http.MultipartFile.fromBytes('photo', photoBytes, filename: 'photo.jpg', contentType: MediaType('image', 'jpeg')));
    return SmartCardDetail.fromJson(CardHttp.map(await _sendMultipart(req)));
  }

  /// Sửa thông tin thẻ – [pin] của người thuê, bắt buộc.
  static Future<SmartCardDetail> updateInfo(int id,
          {required String pin, String? holderName, DateTime? dateOfBirth, DateTime? expiryDate}) async =>
      SmartCardDetail.fromJson(CardHttp.map(await CardHttp.send('PUT', '$_base/$id/info', body: {
        'pin': pin,
        if (holderName != null) 'holderName': holderName,
        if (dateOfBirth != null) 'dateOfBirth': _iso(dateOfBirth),
        if (expiryDate != null) 'expiryDate': _iso(expiryDate),
      })));

  /// Khóa cần [pin] người thuê; mở khóa (admin) và thu hồi (REVOKED) thì không.
  static Future<SmartCardItem> setStatus(int id, String status, {String? pin}) async =>
      SmartCardItem.fromJson(CardHttp.map(await CardHttp.send('PUT', '$_base/$id/status',
          body: {'status': status, if (pin != null) 'pin': pin})));

  // ============================ CHIP / PIN ============================
  static Future<CardReadResult> readCard(int id, String pin) async =>
      CardReadResult.fromJson(CardHttp.map(await CardHttp.send('POST', '$_base/$id/read', body: {'pin': pin, 'includeImage': true})));

  /// Đặt lại PIN bước 1: server gửi mã 6 số về app người thuê. Trả về requestId + thời hạn.
  static Future<({String requestId, int expiresInSeconds, bool pushSent})> resetPinRequest(int id) async {
    final m = CardHttp.map(await CardHttp.send('POST', '$_base/$id/pin/reset/request'));
    return (
      requestId: m['requestId']?.toString() ?? '',
      expiresInSeconds: (m['expiresInSeconds'] as num?)?.toInt() ?? 300,
      pushSent: m['pushSent'] == true,
    );
  }

  /// Đặt lại PIN bước 2: nhập mã người thuê đọc => PIN ngẫu nhiên mới (chỉ trả 1 lần).
  static Future<String> resetPinConfirm(int id, String requestId, String code) async {
    final m = CardHttp.map(await CardHttp.send('POST', '$_base/$id/pin/reset/confirm',
        body: {'requestId': requestId, 'code': code}));
    return m['newPin']?.toString() ?? '';
  }

  // ============================ VÍ (bắt buộc OTP gửi về điện thoại người thuê) ============================
  /// Bước 1: server gửi mã 6 số tới điện thoại người thuê. [type] = CREDIT | DEBIT.
  static Future<WalletOtpTicket> walletOtp(int id, String type, int amount) async =>
      WalletOtpTicket.fromJson(CardHttp.map(await CardHttp.send('POST', '$_base/$id/wallet/otp',
          body: {'type': type, 'amount': amount})));

  /// Bước 2 (nạp): cần OTP (server gửi người thuê) + PIN thẻ (chip tự kiểm).
  /// Nạp tiền: chỉ cần OTP người thuê (không cần PIN).
  static Future<WalletResult> credit(int id, int amount,
          {required String requestId, required String otp, String? description}) async =>
      WalletResult.fromJson(CardHttp.map(await CardHttp.send('POST', '$_base/$id/credit', body: {
        'amount': amount,
        'requestId': requestId,
        'otp': otp,
        if (description != null && description.isNotEmpty) 'description': description,
      })));

  /// Bước 2 (thanh toán): cần OTP + PIN thẻ.
  // ============================ CẤP 1 CHẠM / ĐỒNG BỘ HỒ SƠ ============================
  /// Phòng đang có hợp đồng + dữ liệu sẽ ghi lên thẻ (lấy từ hồ sơ người thuê).
  static Future<List<IssueCandidate>> issueCandidates() async =>
      ((await CardHttp.send('GET', '$_base/issue/candidates')) as List)
          .map((e) => IssueCandidate.fromJson(Map<String, dynamic>.from(e as Map)))
          .toList();

  /// Cấp thẻ 1 chạm: chỉ gửi roomId, server tự ghi họ tên, ngày sinh, ngày ĐK, hạn, phòng, ảnh xuống chip.
  static Future<SmartCardDetail> issueAuto(int roomId) async =>
      SmartCardDetail.fromJson(CardHttp.map(await CardHttp.send('POST', '$_base/issue/auto', body: {'roomId': roomId})));

  /// Ghi lại hồ sơ người thuê hiện tại xuống chip (khi lần tự động chưa ghi được).
  static Future<SmartCardDetail> syncCard(int id, String pin) async =>
      SmartCardDetail.fromJson(CardHttp.map(await CardHttp.send('POST', '$_base/$id/sync', body: {'pin': pin})));

  /// Ảnh chân dung người thuê (bytes) – null nếu chưa có.
  static Future<Uint8List?> tenantPhoto(int tenantId) async {
    final headers = Map<String, String>.from(await ApiTotal.getAuthHeaders() as Map);
    final res = await http.get(Uri.parse('${ApiTotal.baseUrl}$_base/tenant-photo/$tenantId'), headers: headers)
        .timeout(const Duration(seconds: 20));
    return res.statusCode == 200 && res.bodyBytes.isNotEmpty ? res.bodyBytes : null;
  }

  // ============================ QUẸT THẺ (chỉ cần PIN) ============================
  // ============================ helpers ============================
  static String _iso(DateTime d) =>
      '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

  static Future<Map<String, String>> _multipartHeaders() async {
    final h = Map<String, String>.from(await ApiTotal.getAuthHeaders() as Map);
    h.remove('Content-Type'); // Để http tự đặt boundary multipart
    return h;
  }

  static Future<dynamic> _sendMultipart(http.MultipartRequest req) async {
    final streamed = await req.send().timeout(const Duration(seconds: 60));
    final res = await http.Response.fromStream(streamed);
    return CardHttp.handle(res.statusCode, res.bodyBytes);
  }
}
