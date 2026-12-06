// Đường dẫn: lib/Source/api/SmartCard/SmartCardDTO.dart

int? _int(dynamic v) => v == null ? null : (v is int ? v : int.tryParse(v.toString()));
DateTime? _date(dynamic v) => v == null ? null : DateTime.tryParse(v.toString());

/// 1 trang dữ liệu (server trả Slice: không đếm tổng -> nhẹ DB, hợp cuộn vô hạn).
class PageResult<T> {
  final List<T> items;
  final int page;
  final bool hasNext;

  const PageResult({required this.items, required this.page, required this.hasNext});

  factory PageResult.fromJson(Map<String, dynamic> json, T Function(Map<String, dynamic>) parse) {
    final raw = (json['items'] as List?) ?? const [];
    return PageResult(
      items: raw.map((e) => parse(Map<String, dynamic>.from(e as Map))).toList(growable: false),
      page: _int(json['page']) ?? 0,
      hasNext: json['hasNext'] == true,
    );
  }
}

class SmartCardItem {
  final int id;
  final String cardUid;
  final String? holderName;
  final int tenantId;
  final int roomId;
  final String? roomNumber;
  final String? propertyName;
  final String status;          // ACTIVE | LOCKED | REVOKED
  final DateTime? expiryDate;
  final bool expired;
  final int photoVersion;
  final bool photoAvailable;
  final String? photoUrl;
  final int infoVersion;
  final int? previousOwnerId;
  final DateTime? ownerChangedAt;
  final int? lastKnownBalance; // đơn vị chip = 1.000đ; null khi thẻ KHÔNG cắm trong cây
  final bool inReader;          // thẻ đang cắm trong cây – chỉ khi đó mới xem được số dư
  final DateTime? lastSeenAt;
  final bool chipSyncPending; // hồ sơ người thuê đã đổi nhưng chip chưa được ghi lại

  const SmartCardItem({
    required this.id,
    required this.cardUid,
    this.holderName,
    required this.tenantId,
    required this.roomId,
    this.roomNumber,
    this.propertyName,
    required this.status,
    this.expiryDate,
    this.expired = false,
    this.photoVersion = 0,
    this.photoAvailable = false,
    this.photoUrl,
    this.infoVersion = 0,
    this.previousOwnerId,
    this.ownerChangedAt,
    this.lastKnownBalance,
    this.lastSeenAt,
    this.inReader = false,
    this.chipSyncPending = false,
  });

  /// Cache key gắn version: đổi ảnh => key mới => app tự tải ảnh mới, version cũ bị xóa.
  String get photoCacheKey => 'card-photo:$id:v$photoVersion';
  String get photoGroup => 'card-photo:$id';

  bool get isActive => status == 'ACTIVE';
  bool get isLocked => status == 'LOCKED';
  bool get isRevoked => status == 'REVOKED';

  factory SmartCardItem.fromJson(Map<String, dynamic> j) => SmartCardItem(
        id: _int(j['id'])!,
        cardUid: j['cardUid']?.toString() ?? '',
        holderName: j['holderName'],
        tenantId: _int(j['tenantId']) ?? 0,
        roomId: _int(j['roomId']) ?? 0,
        roomNumber: j['roomNumber'],
        propertyName: j['propertyName'],
        status: j['status']?.toString() ?? 'ACTIVE',
        expiryDate: _date(j['expiryDate']),
        expired: j['expired'] == true,
        photoVersion: _int(j['photoVersion']) ?? 0,
        photoAvailable: j['photoAvailable'] == true,
        photoUrl: j['photoUrl'],
        infoVersion: _int(j['infoVersion']) ?? 0,
        previousOwnerId: _int(j['previousOwnerId']),
        ownerChangedAt: _date(j['ownerChangedAt']),
        lastKnownBalance: _int(j['lastKnownBalance']),
        inReader: j['inReader'] == true,
        lastSeenAt: _date(j['lastSeenAt']),
        chipSyncPending: j['chipSyncPending'] == true,
      );

  SmartCardItem copyWith({String? status, int? lastKnownBalance, SmartCardItem? from}) {
    final s = from ?? this;
    return SmartCardItem(
      id: s.id,
      cardUid: s.cardUid,
      holderName: s.holderName,
      tenantId: s.tenantId,
      roomId: s.roomId,
      roomNumber: s.roomNumber,
      propertyName: s.propertyName,
      status: status ?? s.status,
      expiryDate: s.expiryDate,
      expired: s.expired,
      photoVersion: s.photoVersion,
      photoAvailable: s.photoAvailable,
      photoUrl: s.photoUrl,
      infoVersion: s.infoVersion,
      previousOwnerId: s.previousOwnerId,
      ownerChangedAt: s.ownerChangedAt,
      lastKnownBalance: lastKnownBalance ?? s.lastKnownBalance,
      inReader: lastKnownBalance != null || s.inReader,
      lastSeenAt: s.lastSeenAt,
      chipSyncPending: s.chipSyncPending,
    );
  }
}

class SmartCardDetail {
  final SmartCardItem card;
  final String? tenantEmail;
  final DateTime? dateOfBirth;
  final DateTime? issuedDate;
  final DateTime? photoUpdatedAt;
  final DateTime? photoPurgedAt;

  /// PIN ngẫu nhiên vừa ghi xuống chip – chỉ có trong response cấp thẻ (hiện 1 lần, server không lưu).
  final String? initialPin;

  const SmartCardDetail({required this.card, this.tenantEmail, this.dateOfBirth, this.issuedDate, this.photoUpdatedAt,
      this.photoPurgedAt, this.initialPin});

  factory SmartCardDetail.fromJson(Map<String, dynamic> j) => SmartCardDetail(
        card: SmartCardItem.fromJson(Map<String, dynamic>.from(j['card'] as Map)),
        tenantEmail: j['tenantEmail'],
        dateOfBirth: _date(j['dateOfBirth']),
        issuedDate: _date(j['issuedDate']),
        photoUpdatedAt: _date(j['photoUpdatedAt']),
        photoPurgedAt: _date(j['photoPurgedAt']),
        initialPin: j['initialPin']?.toString(),
      );
}

class CardReadResult {
  final String? holderName, dateOfBirth, issuedDate, expiryDate, roomNumber, photoBase64;
  // Thêm: CCCD, SĐT, khu trọ, quê quán, tủ bưu kiện
  final String? identityNumber, phoneNumber, propertyName, hometown, lockerNumbers, tenantEmail;
  final int? balance, pinTriesRemaining;
  final bool matchesServer;

  const CardReadResult({this.holderName, this.dateOfBirth, this.issuedDate, this.expiryDate, this.roomNumber,
      this.photoBase64, this.balance, this.pinTriesRemaining, this.matchesServer = false,
      this.identityNumber, this.phoneNumber, this.propertyName, this.hometown, this.lockerNumbers, this.tenantEmail});

  factory CardReadResult.fromJson(Map<String, dynamic> j) => CardReadResult(
        holderName: j['holderName'],
        dateOfBirth: j['dateOfBirth'],
        issuedDate: j['issuedDate'],
        expiryDate: j['expiryDate'],
        roomNumber: j['roomNumber'],
        identityNumber: j['identityNumber'],
        phoneNumber: j['phoneNumber'],
        propertyName: j['propertyName'],
        hometown: j['hometown'],
        lockerNumbers: j['lockerNumbers'],
        tenantEmail: j['tenantEmail'],
        photoBase64: j['photoBase64'],
        balance: _int(j['balance']),
        pinTriesRemaining: _int(j['pinTriesRemaining']),
        matchesServer: j['matchesServer'] == true,
      );
}

class WalletResult {
  final int balance;
  final int? amount;
  final bool macValid;
  final String? type;
  final int? transactionId;

  const WalletResult({required this.balance, this.amount, this.macValid = false, this.type, this.transactionId});

  factory WalletResult.fromJson(Map<String, dynamic> j) => WalletResult(
        balance: _int(j['balance']) ?? 0,
        amount: _int(j['amount']),
        macValid: j['macValid'] == true,
        type: j['type']?.toString(),
        transactionId: _int(j['transactionId']),
      );
}

/// Kết quả "gửi mã OTP": server đã gửi mã 6 số tới điện thoại người thuê.
class WalletOtpTicket {
  final String requestId;
  final String type;          // CREDIT | DEBIT
  final int amount;
  final int expiresInSeconds;
  final String? holderName, roomNumber, message;
  final bool pushSent;

  const WalletOtpTicket({required this.requestId, required this.type, required this.amount,
      this.expiresInSeconds = 300, this.holderName, this.roomNumber, this.message, this.pushSent = false});

  bool get isDebit => type == 'DEBIT';

  factory WalletOtpTicket.fromJson(Map<String, dynamic> j) => WalletOtpTicket(
        requestId: j['requestId']?.toString() ?? '',
        type: j['type']?.toString() ?? '',
        amount: _int(j['amount']) ?? 0,
        expiresInSeconds: _int(j['expiresInSeconds']) ?? 300,
        holderName: j['holderName']?.toString(),
        roomNumber: j['roomNumber']?.toString(),
        message: j['message']?.toString(),
        pushSent: j['pushSent'] == true,
      );
}

/// Mã xác nhận đang chờ – hiện trong app người thuê (phòng khi thông báo đẩy không tới).
class PendingOtp {
  final String requestId;
  final String type;
  final int amount;
  final String code;
  final String? source, roomNumber;
  final int secondsLeft;

  const PendingOtp({required this.requestId, required this.type, required this.amount, required this.code,
      this.source, this.roomNumber, required this.secondsLeft});

  bool get isCredit => type == 'CREDIT';

  /// Mã chủ trọ cần để đặt lại PIN thẻ (đọc cho chủ trọ nhập).
  bool get isPinReset => type == 'PIN_RESET';
  String get typeLabel => isPinReset ? 'Đặt lại PIN thẻ' : isCredit ? 'Nạp tiền' : 'Thanh toán';

  factory PendingOtp.fromJson(Map<String, dynamic> j) => PendingOtp(
        requestId: j['requestId']?.toString() ?? '',
        type: j['type']?.toString() ?? '',
        amount: _int(j['amount']) ?? 0,
        code: j['code']?.toString() ?? '',
        source: j['source']?.toString(),
        roomNumber: j['roomNumber']?.toString(),
        secondsLeft: _int(j['secondsLeft']) ?? 0,
      );
}

class SwipeResult {
  final bool granted;
  final String message;
  final int? pinTriesRemaining;

  const SwipeResult({required this.granted, required this.message, this.pinTriesRemaining});

  factory SwipeResult.fromJson(Map<String, dynamic> j) => SwipeResult(
        granted: j['granted'] == true,
        message: j['message']?.toString() ?? '',
        pinTriesRemaining: _int(j['pinTriesRemaining']),
      );
}

class CardLogItem {
  final int id;
  final String action;
  final bool granted;
  final String? reason, deviceId, note;
  final DateTime? createdAt;

  const CardLogItem({required this.id, required this.action, required this.granted, this.reason, this.deviceId, this.note, this.createdAt});

  factory CardLogItem.fromJson(Map<String, dynamic> j) => CardLogItem(
        id: _int(j['id']) ?? 0,
        action: j['action']?.toString() ?? '',
        granted: j['granted'] == true,
        reason: j['reason'],
        deviceId: j['deviceId'],
        note: j['note'],
        createdAt: _date(j['createdAt']),
      );

  static const Map<String, String> actionLabels = {
    'DOOR_IN': 'Vào cổng',
    'DOOR_OUT': 'Ra cổng',
    'GATE_OPEN': 'Mở cổng',
    'LOCKER_OPEN': 'Mở tủ bưu kiện',
    'ITEM_BORROW': 'Mượn vật dụng',
    'ITEM_RETURN': 'Trả vật dụng',
  };

  String get actionLabel => actionLabels[action] ?? action;
}

class CardTransactionItem {
  final int id;
  final String type;  // CREDIT | DEBIT
  final int amount;
  final int? balanceAfter;
  final bool macValid;
  final String? description;
  final DateTime? createdAt;

  const CardTransactionItem({required this.id, required this.type, required this.amount, this.balanceAfter,
      this.macValid = false, this.description, this.createdAt});

  bool get isCredit => type == 'CREDIT';

  factory CardTransactionItem.fromJson(Map<String, dynamic> j) => CardTransactionItem(
        id: _int(j['id']) ?? 0,
        type: j['type']?.toString() ?? '',
        amount: _int(j['amount']) ?? 0,
        balanceAfter: _int(j['balanceAfter']),
        macValid: j['macValid'] == true,
        description: j['description'],
        createdAt: _date(j['createdAt']),
      );
}

/// Lỗi API thẻ: kèm số lần nhập PIN còn lại (nếu chip báo).
class CardApiException implements Exception {
  final int statusCode;
  final String message;
  final int? pinTriesRemaining;

  CardApiException(this.statusCode, this.message, {this.pinTriesRemaining});

  @override
  String toString() =>
      pinTriesRemaining == null ? message : '$message\n(Còn $pinTriesRemaining lần thử – sai 5 lần thẻ sẽ bị khóa)';
}

/// Phòng có hợp đồng hiệu lực => cấp thẻ 1 chạm (dữ liệu lấy từ hồ sơ người thuê).
class IssueCandidate {
  final int roomId;
  final String? roomNumber;
  final int? propertyId;
  final String? propertyName;
  final int tenantId;
  final String? fullName;
  final String? email;
  final String? phoneNumber;
  final String? identityNumber; // CCCD
  final String? hometown;       // quê quán
  final String? lockerNumbers;  // tủ bưu kiện được giao
  final DateTime? dateOfBirth;
  final DateTime? issuedDate;
  final DateTime? expiryDate;
  final bool hasPhoto;
  final int? currentCardId;
  final String? currentCardStatus;
  final List<String> missing; // rỗng = đủ thông tin để cấp

  const IssueCandidate({
    required this.roomId,
    this.roomNumber,
    this.propertyId,
    this.propertyName,
    required this.tenantId,
    this.fullName,
    this.email,
    this.phoneNumber,
    this.identityNumber,
    this.hometown,
    this.lockerNumbers,
    this.dateOfBirth,
    this.issuedDate,
    this.expiryDate,
    this.hasPhoto = false,
    this.currentCardId,
    this.currentCardStatus,
    this.missing = const [],
  });

  bool get ready => missing.isEmpty;

  static DateTime? _d(dynamic v) => v == null ? null : DateTime.tryParse(v.toString());

  factory IssueCandidate.fromJson(Map<String, dynamic> j) => IssueCandidate(
        roomId: (j['roomId'] as num).toInt(),
        roomNumber: j['roomNumber'] as String?,
        propertyId: (j['propertyId'] as num?)?.toInt(),
        propertyName: j['propertyName'] as String?,
        tenantId: (j['tenantId'] as num).toInt(),
        fullName: j['fullName'] as String?,
        email: j['email'] as String?,
        phoneNumber: j['phoneNumber'] as String?,
        identityNumber: j['identityNumber'] as String?,
        hometown: j['hometown'] as String?,
        lockerNumbers: j['lockerNumbers'] as String?,
        dateOfBirth: _d(j['dateOfBirth']),
        issuedDate: _d(j['issuedDate']),
        expiryDate: _d(j['expiryDate']),
        hasPhoto: j['hasPhoto'] == true,
        currentCardId: (j['currentCardId'] as num?)?.toInt(),
        currentCardStatus: j['currentCardStatus'] as String?,
        missing: ((j['missing'] as List?) ?? const []).map((e) => e.toString()).toList(),
      );
}
