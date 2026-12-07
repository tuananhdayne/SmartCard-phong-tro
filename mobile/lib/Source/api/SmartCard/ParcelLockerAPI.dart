// Đường dẫn: lib/Source/api/SmartCard/ParcelLockerAPI.dart
//
// TỦ BƯU KIỆN (chủ trọ): đăng ký tủ, giao tủ cho người thuê, thu hồi, xóa.
// Người thuê quẹt thẻ + PIN ở máy quẹt, bấm "Mở tủ" => chỉ mở đúng tủ được giao.

import 'SmartCardAPI.dart' show CardHttp;

class LockerItem {
  final int id;
  final int propertyId;
  final String propertyName;
  final String lockerNumber;
  final int? tenantId;
  final String? tenantName;

  const LockerItem({required this.id, required this.propertyId, required this.propertyName, required this.lockerNumber,
      this.tenantId, this.tenantName});

  factory LockerItem.fromJson(Map<String, dynamic> j) => LockerItem(
        id: (j['id'] as num).toInt(),
        propertyId: (j['propertyId'] as num).toInt(),
        propertyName: j['propertyName']?.toString() ?? '',
        lockerNumber: j['lockerNumber']?.toString() ?? '',
        tenantId: (j['tenantId'] as num?)?.toInt(),
        tenantName: j['tenantName']?.toString(),
      );
}

class LockerTenantOption {
  final int tenantId;
  final String fullName;
  final String roomNumber;

  const LockerTenantOption(this.tenantId, this.fullName, this.roomNumber);
}

class LockerPropertyOption {
  final int propertyId;
  final String propertyName;
  final List<LockerTenantOption> tenants;

  const LockerPropertyOption(this.propertyId, this.propertyName, this.tenants);

  factory LockerPropertyOption.fromJson(Map<String, dynamic> j) => LockerPropertyOption(
        (j['propertyId'] as num).toInt(),
        j['propertyName']?.toString() ?? '',
        [
          for (final t in (j['tenants'] as List? ?? const []))
            LockerTenantOption((t['tenantId'] as num).toInt(), t['fullName']?.toString() ?? '', t['roomNumber']?.toString() ?? ''),
        ],
      );
}

class ParcelLockerAPI {
  static const String _base = '/api/landlady/lockers';

  static Future<List<LockerItem>> list() async {
    final data = await CardHttp.send('GET', _base);
    return [for (final e in (data as List? ?? const [])) LockerItem.fromJson(CardHttp.map(e))];
  }

  static Future<List<LockerPropertyOption>> options() async {
    final data = await CardHttp.send('GET', '$_base/options');
    return [for (final e in (data as List? ?? const [])) LockerPropertyOption.fromJson(CardHttp.map(e))];
  }

  static Future<LockerItem> create(int propertyId, String lockerNumber, {int? tenantId}) async =>
      LockerItem.fromJson(CardHttp.map(await CardHttp.send('POST', _base, body: {
        'propertyId': propertyId,
        'lockerNumber': lockerNumber,
        if (tenantId != null) 'tenantId': tenantId,
      })));

  /// [tenantId] = null => thu hồi tủ.
  static Future<LockerItem> assign(int id, int? tenantId) async =>
      LockerItem.fromJson(CardHttp.map(await CardHttp.send('PUT', '$_base/$id/tenant', body: {'tenantId': tenantId})));

  static Future<void> delete(int id) => CardHttp.send('DELETE', '$_base/$id');
}
