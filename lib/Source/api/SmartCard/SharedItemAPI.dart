// Đường dẫn: lib/Source/api/SmartCard/SharedItemAPI.dart
//
// ĐỒ CHO MƯỢN (chủ trọ): thêm / sửa / xóa vật dụng dùng chung của từng khu trọ.
// Người thuê quẹt thẻ + PIN ở máy quẹt, CHỌN đồ trong danh sách này để mượn / trả.

import 'SmartCardAPI.dart' show CardHttp;

class ItemBorrower {
  final String? holderName;
  final String? roomNumber;
  final String? borrowedAt;

  const ItemBorrower({this.holderName, this.roomNumber, this.borrowedAt});

  factory ItemBorrower.fromJson(Map<String, dynamic> j) => ItemBorrower(
        holderName: j['holderName']?.toString(),
        roomNumber: j['roomNumber']?.toString(),
        borrowedAt: j['borrowedAt']?.toString(),
      );
}

class SharedItem {
  final int id;
  final String name;
  final int quantity;
  final int borrowed;
  final int available;
  final List<ItemBorrower> borrowers;

  const SharedItem({required this.id, required this.name, required this.quantity, required this.borrowed,
      required this.available, required this.borrowers});

  factory SharedItem.fromJson(Map<String, dynamic> j) => SharedItem(
        id: (j['id'] as num).toInt(),
        name: j['name']?.toString() ?? '',
        quantity: (j['quantity'] as num?)?.toInt() ?? 0,
        borrowed: (j['borrowed'] as num?)?.toInt() ?? 0,
        available: (j['available'] as num?)?.toInt() ?? 0,
        borrowers: [for (final b in (j['borrowers'] as List? ?? const [])) ItemBorrower.fromJson(CardHttp.map(b))],
      );
}

class SharedItemGroup {
  final int propertyId;
  final String propertyName;
  final List<SharedItem> items;

  const SharedItemGroup({required this.propertyId, required this.propertyName, required this.items});

  factory SharedItemGroup.fromJson(Map<String, dynamic> j) => SharedItemGroup(
        propertyId: (j['propertyId'] as num).toInt(),
        propertyName: j['propertyName']?.toString() ?? '',
        items: [for (final i in (j['items'] as List? ?? const [])) SharedItem.fromJson(CardHttp.map(i))],
      );
}

class SharedItemAPI {
  static const _base = '/api/landlady/shared-items';

  static Future<List<SharedItemGroup>> list() async {
    final data = await CardHttp.send('GET', _base);
    if (data is! List) return const [];
    return [for (final g in data) SharedItemGroup.fromJson(CardHttp.map(g))];
  }

  static Future<void> create(int propertyId, String name, int quantity) =>
      CardHttp.send('POST', _base, body: {'propertyId': propertyId, 'name': name, 'quantity': quantity});

  static Future<void> update(int id, {String? name, int? quantity}) =>
      CardHttp.send('PUT', '$_base/$id', body: {'name': ?name, 'quantity': ?quantity});

  static Future<void> delete(int id) => CardHttp.send('DELETE', '$_base/$id');
}
