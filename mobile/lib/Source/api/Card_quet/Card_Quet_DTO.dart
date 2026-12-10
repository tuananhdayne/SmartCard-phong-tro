// Đường dẫn: lib/Source/api/Card_quet/Card_Quet_DTO.dart

import 'dart:convert';
import 'dart:typed_data';

export 'package:qlpt_frontend/Source/api/SmartCard/SmartCardDTO.dart'
    show SwipeResult, WalletOtpTicket, WalletResult, CardApiException;

int? _int(dynamic v) => v == null ? null : (v is int ? v : int.tryParse(v.toString()));

/// Kết quả polling từ Spring Boot khi đầu đọc Java Card báo có thẻ vừa chạm.
class KioskPollResult {
  final bool hasTap;
  final int tapId;
  final KioskScanResult? card;

  const KioskPollResult({
    required this.hasTap,
    required this.tapId,
    this.card,
  });

  factory KioskPollResult.fromJson(Map<String, dynamic> j) => KioskPollResult(
    hasTap: j['hasTap'] == true,
    tapId: _int(j['tapId']) ?? 0,
    card: j['card'] is Map
        ? KioskScanResult.fromJson(Map<String, dynamic>.from(j['card'] as Map))
        : null,
  );
}

/// Thông tin nhận diện thẻ khi quẹt.
class KioskScanResult {
  final String cardUid;
  final String? holderName;
  final String? roomNumber;
  final String status; // ACTIVE | LOCKED | REVOKED | UNREGISTERED
  final bool usable;
  final String? denyReason;

  const KioskScanResult({
    required this.cardUid,
    this.holderName,
    this.roomNumber,
    required this.status,
    required this.usable,
    this.denyReason,
  });

  bool get isUnregistered => status == 'UNREGISTERED';

  factory KioskScanResult.fromJson(Map<String, dynamic> j) => KioskScanResult(
    cardUid: j['cardUid']?.toString() ?? '',
    holderName: j['holderName']?.toString(),
    roomNumber: j['roomNumber']?.toString(),
    status: j['status']?.toString() ?? 'ACTIVE',
    usable: j['usable'] == true,
    denyReason: j['denyReason']?.toString(),
  );
}

/// Dữ liệu giải mã AES trực tiếp từ chip sau khi nhập đúng PIN.
class KioskChipInfo {
  final String cardUid;
  final String? holderName;
  final String? roomNumber;
  final String status;
  final String? expiryDate;
  final String chipInfo;
  final String? imageBase64;
  final int balance;

  const KioskChipInfo({
    required this.cardUid,
    this.holderName,
    this.roomNumber,
    required this.status,
    this.expiryDate,
    this.chipInfo = '',
    this.imageBase64,
    this.balance = 0,
  });

  factory KioskChipInfo.fromJson(Map<String, dynamic> j) => KioskChipInfo(
    cardUid: j['cardUid']?.toString() ?? '',
    holderName: j['holderName']?.toString(),
    roomNumber: j['roomNumber']?.toString(),
    status: j['status']?.toString() ?? 'ACTIVE',
    expiryDate: j['expiryDate']?.toString(),
    chipInfo: j['chipInfo']?.toString() ?? '',
    imageBase64: j['imageBase64']?.toString(),
    balance: _int(j['balance']) ?? 0,
  );

  /// Giải mã ảnh JPEG lưu trên chip thành byte để hiển thị bằng Image.memory.
  Uint8List? get photoBytes {
    if (imageBase64 == null || imageBase64!.isEmpty) return null;
    try {
      return base64Decode(imageBase64!);
    } catch (_) {
      return null;
    }
  }

  /// Nhãn theo đúng thứ tự backend ghi lên chip (SmartCardService: goc|cccd|sdt|khu|que|tu).
  static const List<String> chipFieldLabels = [
    'Họ tên', 'Ngày sinh', 'Ngày đăng ký', 'Hạn sử dụng', 'Phòng',
    'Số CCCD', 'Số điện thoại', 'Khu trọ', 'Quê quán', 'Tủ bưu kiện',
  ];

  /// Tách chuỗi lưu trên chip (Họ tên | Ngày sinh | Ngày ĐK | Hạn SD | Phòng | CCCD | SĐT | Khu | Quê | Tủ).
  List<String> get chipInfoParts =>
      chipInfo.isEmpty ? const [] : chipInfo.split('|').map((e) => e.trim()).toList();
}