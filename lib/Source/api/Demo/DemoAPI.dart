// Đường dẫn: lib/Source/api/Demo/DemoAPI.dart
//
// API /api/landlord/demo – chỉ tài khoản CHỦ TRỌ:
//  - stats(): ĐẾM số bản ghi đang có trong database (khu, phòng, khách, hóa đơn, thẻ...) để ghi kèm kết quả đo.
//  - seed()/wipe(): ghi/xóa bản ghi vào database thật qua server (dữ liệu nằm trong PostgreSQL, app đọc qua API thật).
// Không còn endpoint feed/ảnh sinh tại chỗ: bài đo chỉ dùng dữ liệu thật server trả về.

import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:qlpt_frontend/Source/api/API_total.dart';

class DemoScale {
  final String label;
  final int properties;
  final int roomsPerProperty;
  final int months;
  final int logsPerCard;

  const DemoScale(this.label, this.properties, this.roomsPerProperty, this.months, this.logsPerCard);

  int get rooms => properties * roomsPerProperty;

  static const small = DemoScale('Nhỏ', 5, 20, 6, 20);
  static const medium = DemoScale('Vừa', 20, 50, 12, 60);
  static const large = DemoScale('Lớn', 50, 80, 24, 150);
  static const values = [small, medium, large];
}

class DemoAPI {
  static const String _base = '/api/landlord/demo';

  static Future<dynamic> _send(String method, String path, {Duration timeout = const Duration(seconds: 30)}) async {
    final headers = Map<String, String>.from(await ApiTotal.getAuthHeaders() as Map);
    final uri = Uri.parse('${ApiTotal.baseUrl}$path');
    final res = await (method == 'POST'
            ? http.post(uri, headers: headers)
            : method == 'DELETE'
                ? http.delete(uri, headers: headers)
                : http.get(uri, headers: headers))
        .timeout(timeout);
    final body = utf8.decode(res.bodyBytes);
    if (res.statusCode == 401 || res.statusCode == 403) {
      throw Exception('Cần đăng nhập tài khoản CHỦ TRỌ để dùng dữ liệu demo');
    }
    if (res.statusCode != 200) throw Exception('Lỗi ${res.statusCode}: $body');
    return jsonDecode(body);
  }

  /// Sinh dữ liệu: có thể mất 10–60 giây với quy mô lớn.
  static Future<Map<String, dynamic>> seed(DemoScale s) async => Map<String, dynamic>.from(await _send(
        'POST',
        '$_base/seed?properties=${s.properties}&roomsPerProperty=${s.roomsPerProperty}'
            '&months=${s.months}&logsPerCard=${s.logsPerCard}',
        timeout: const Duration(minutes: 5),
      ));

  static Future<Map<String, dynamic>> wipe() async =>
      Map<String, dynamic>.from(await _send('DELETE', '$_base/seed', timeout: const Duration(minutes: 2)));

  static Future<Map<String, dynamic>> stats() async => Map<String, dynamic>.from(await _send('GET', '$_base/stats'));
}
