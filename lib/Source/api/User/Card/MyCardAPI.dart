// Đường dẫn: lib/Source/api/User/Card/MyCardAPI.dart
//
// API thẻ của NGƯỜI THUÊ (/api/tenant/card).

import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardAPI.dart' show CardHttp;

import 'MyCardDTO.dart';

class MyCardAPI {
  static const String _base = '/api/tenant/card';
  static const String photoPath = '$_base/photo';

  /// null => chưa được cấp thẻ (server trả 204).
  static Future<SmartCardDetail?> myCard() async {
    final data = await CardHttp.send('GET', _base);
    return data == null ? null : SmartCardDetail.fromJson(CardHttp.map(data));
  }

  static Future<PageResult<CardLogItem>> logs({int page = 0, int size = 20}) async =>
      PageResult.fromJson(CardHttp.map(await CardHttp.send('GET', '$_base/logs?page=$page&size=$size')), CardLogItem.fromJson);

  static Future<PageResult<CardTransactionItem>> transactions({int page = 0, int size = 20}) async =>
      PageResult.fromJson(CardHttp.map(await CardHttp.send('GET', '$_base/transactions?page=$page&size=$size')),
          CardTransactionItem.fromJson);

  /// Cài đặt thẻ: OTP thanh toán, tủ được giao, các chức năng ỦY QUYỀN chạy khi mất server.
  static Future<MyCardSettings> settings() async =>
      MyCardSettings.fromJson(CardHttp.map(await CardHttp.send('GET', '$_base/settings')));

  /// Đổi 1 / vài cài đặt: key = paymentOtpRequired | offlineGate | offlineLocker | offlineItems | offlinePay | offlinePin | offlineInfo.
  static Future<MyCardSettings> updateSettings(Map<String, bool> changes) async =>
      MyCardSettings.fromJson(CardHttp.map(await CardHttp.send('PUT', '$_base/settings', body: changes)));

  /// Mã xác nhận giao dịch đang chờ (nạp / thanh toán bằng thẻ).
  static Future<List<PendingOtp>> pendingOtps() async {
    final data = await CardHttp.send('GET', '$_base/otp');
    if (data is! List) return const [];
    return data.map((e) => PendingOtp.fromJson(CardHttp.map(e))).toList();
  }

  /// "Không phải tôi" – hủy yêu cầu.
  static Future<void> cancelOtp(String requestId) =>
      CardHttp.send('DELETE', '$_base/otp/${Uri.encodeComponent(requestId)}');

  /// Đổi PIN: thẻ phải đang cắm ở đầu đọc.
  static Future<void> changePin(String oldPin, String newPin) =>
      CardHttp.send('POST', '$_base/pin/change', body: {'oldPin': oldPin, 'newPin': newPin});
}

/// Cài đặt thẻ của người thuê.
class MyCardSettings {
  final bool paymentOtpRequired;
  final List<String> lockers;
  final bool offlineGate, offlineLocker, offlineItems, offlinePay, offlinePayEffective, offlinePin, offlineInfo;
  final bool chipUpToDate; // chip đã nhận cài đặt offline mới chưa (chưa => cắm thẻ vào cây lúc có mạng)

  const MyCardSettings({
    required this.paymentOtpRequired,
    required this.lockers,
    required this.offlineGate,
    required this.offlineLocker,
    required this.offlineItems,
    required this.offlinePay,
    required this.offlinePayEffective,
    required this.offlinePin,
    required this.offlineInfo,
    required this.chipUpToDate,
  });

  factory MyCardSettings.fromJson(Map<String, dynamic> m) => MyCardSettings(
        paymentOtpRequired: m['paymentOtpRequired'] != false,
        lockers: [for (final l in (m['lockers'] as List? ?? const [])) l.toString()],
        offlineGate: m['offlineGate'] == true,
        offlineLocker: m['offlineLocker'] == true,
        offlineItems: m['offlineItems'] == true,
        offlinePay: m['offlinePay'] == true,
        offlinePayEffective: m['offlinePayEffective'] == true,
        offlinePin: m['offlinePin'] == true,
        offlineInfo: m['offlineInfo'] == true,
        chipUpToDate: m['chipUpToDate'] == true,
      );
}
