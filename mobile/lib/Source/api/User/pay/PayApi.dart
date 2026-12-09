// lib/Source/api/User/Pay/PayAPI.dart

import 'dart:convert';
import 'package:qlpt_frontend/Source/api/JsonIsolate.dart';
import 'package:http/http.dart' as http;
import 'package:qlpt_frontend/Source/api/API_total.dart';
import 'PayDTO.dart';

class PayAPI {
  // Lấy mã VietQR cho một hóa đơn
  static Future<VietQRResponse> getVietQR(int invoiceId) async {
    final url = Uri.parse('${ApiTotal.baseUrl}/api/pay/vietqr/$invoiceId');

    final http.Response response;
    try {
      // TỰ ĐỘNG GỘP RSA HANDSHAKE VÀ JWT TOKEN TỪ ApiTotal
      final headers = await ApiTotal.getAuthHeaders();
      response = await http.get(url, headers: headers).timeout(const Duration(seconds: 20));
    } catch (e) {
      throw Exception('Không thể kết nối máy chủ: $e'); // chỉ lỗi mạng mới báo "không kết nối"
    }

    if (response.statusCode == 200) {
      // Parse JSON qua JsonIsolate (compute() khi response lớn) thay vì json.decode trên UI thread
      var jsonResponse = await JsonIsolate.decode(response.bodyBytes);
      return VietQRResponse.fromJson(jsonResponse);
    }
    // Lỗi nghiệp vụ (VD "Hóa đơn này đã được thanh toán!"): giải mã UTF-8 để không vỡ tiếng Việt
    throw Exception(utf8.decode(response.bodyBytes, allowMalformed: true));
  }
}