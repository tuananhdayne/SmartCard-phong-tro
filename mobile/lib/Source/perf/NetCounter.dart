// Đường dẫn: lib/Source/perf/NetCounter.dart
//
// ĐẾM MẠNG THẬT CỦA CẢ APP (dùng cho bài đo trên app thật)
//  - Số request: mọi HttpClient tạo ra trong app (package:http, cached_network_image, Image.network...)
//    đều đi qua HttpOverrides này -> đếm đủ, kể cả các API không đi qua SyncedApi (thẻ, hóa đơn từng phòng...).
//  - Số byte: lấy từ Android TrafficStats theo UID của app = đúng số byte hệ điều hành đã nhận cho app
//    (gồm JSON, ảnh, header). Không có (web / iOS) thì dùng số byte SyncedApi tự đếm.
// Chỉ đếm, không đổi hành vi request.

import 'dart:io';

import 'package:flutter/services.dart';
import 'package:qlpt_frontend/Source/api/SyncedApi.dart';

class NetCounter {
  static int requests = 0;
  static int _rxBase = 0;
  static const _ch = MethodChannel('qlpt/app');

  static void install() {
    HttpOverrides.global = _CountingOverrides(HttpOverrides.current);
  }

  /// Bắt đầu 1 lần đo: đặt mốc 0.
  static Future<void> reset() async {
    requests = 0;
    SyncedApi.stats.reset();
    _rxBase = await _uidRx() ?? 0;
  }

  /// Số byte app đã nhận kể từ reset().
  static Future<int> bytesSinceReset() async {
    final now = await _uidRx();
    if (now == null || now <= 0) return SyncedApi.stats.bytesDownloaded;
    return now - _rxBase;
  }

  static Future<int?> _uidRx() async {
    try {
      final v = await _ch.invokeMethod<int>('uidRxBytes');
      return (v == null || v < 0) ? null : v;
    } catch (_) {
      return null;
    }
  }
}

class _CountingOverrides extends HttpOverrides {
  final HttpOverrides? _parent;

  _CountingOverrides(this._parent);

  @override
  HttpClient createHttpClient(SecurityContext? context) =>
      _CountingClient(_parent?.createHttpClient(context) ?? super.createHttpClient(context));
}

/// Bọc HttpClient: mỗi lần mở request thì +1, còn lại chuyển nguyên cho client gốc.
class _CountingClient implements HttpClient {
  final HttpClient _c;

  _CountingClient(this._c);

  Future<HttpClientRequest> _n(Future<HttpClientRequest> f) {
    NetCounter.requests++;
    return f;
  }

  @override
  Duration get idleTimeout => _c.idleTimeout;
  @override
  set idleTimeout(Duration v) => _c.idleTimeout = v;
  @override
  Duration? get connectionTimeout => _c.connectionTimeout;
  @override
  set connectionTimeout(Duration? v) => _c.connectionTimeout = v;
  @override
  int? get maxConnectionsPerHost => _c.maxConnectionsPerHost;
  @override
  set maxConnectionsPerHost(int? v) => _c.maxConnectionsPerHost = v;
  @override
  bool get autoUncompress => _c.autoUncompress;
  @override
  set autoUncompress(bool v) => _c.autoUncompress = v;
  @override
  String? get userAgent => _c.userAgent;
  @override
  set userAgent(String? v) => _c.userAgent = v;

  @override
  Future<HttpClientRequest> open(String method, String host, int port, String path) => _n(_c.open(method, host, port, path));
  @override
  Future<HttpClientRequest> openUrl(String method, Uri url) => _n(_c.openUrl(method, url));
  @override
  Future<HttpClientRequest> get(String host, int port, String path) => _n(_c.get(host, port, path));
  @override
  Future<HttpClientRequest> getUrl(Uri url) => _n(_c.getUrl(url));
  @override
  Future<HttpClientRequest> post(String host, int port, String path) => _n(_c.post(host, port, path));
  @override
  Future<HttpClientRequest> postUrl(Uri url) => _n(_c.postUrl(url));
  @override
  Future<HttpClientRequest> put(String host, int port, String path) => _n(_c.put(host, port, path));
  @override
  Future<HttpClientRequest> putUrl(Uri url) => _n(_c.putUrl(url));
  @override
  Future<HttpClientRequest> delete(String host, int port, String path) => _n(_c.delete(host, port, path));
  @override
  Future<HttpClientRequest> deleteUrl(Uri url) => _n(_c.deleteUrl(url));
  @override
  Future<HttpClientRequest> patch(String host, int port, String path) => _n(_c.patch(host, port, path));
  @override
  Future<HttpClientRequest> patchUrl(Uri url) => _n(_c.patchUrl(url));
  @override
  Future<HttpClientRequest> head(String host, int port, String path) => _n(_c.head(host, port, path));
  @override
  Future<HttpClientRequest> headUrl(Uri url) => _n(_c.headUrl(url));

  @override
  set authenticate(Future<bool> Function(Uri url, String scheme, String? realm)? f) => _c.authenticate = f;
  @override
  void addCredentials(Uri url, String realm, HttpClientCredentials credentials) => _c.addCredentials(url, realm, credentials);
  @override
  set connectionFactory(Future<ConnectionTask<Socket>> Function(Uri url, String? proxyHost, int? proxyPort)? f) =>
      _c.connectionFactory = f;
  @override
  set findProxy(String Function(Uri url)? f) => _c.findProxy = f;
  @override
  set authenticateProxy(Future<bool> Function(String host, int port, String scheme, String? realm)? f) =>
      _c.authenticateProxy = f;
  @override
  void addProxyCredentials(String host, int port, String realm, HttpClientCredentials credentials) =>
      _c.addProxyCredentials(host, port, realm, credentials);
  @override
  set badCertificateCallback(bool Function(X509Certificate cert, String host, int port)? callback) =>
      _c.badCertificateCallback = callback;
  @override
  set keyLog(Function(String line)? callback) => _c.keyLog = callback;
  @override
  void close({bool force = false}) => _c.close(force: force);
}
