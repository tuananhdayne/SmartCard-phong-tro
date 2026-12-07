// Đường dẫn: lib/Source/scr/HomePage/landlady/Tab/TabUser/TinhThanh.dart
//
// Ô chọn "Quê quán": Tỉnh / Thành phố -> Xã / Phường, dữ liệu lấy từ API công khai provinces.open-api.vn (bản v2:
// 34 tỉnh / thành, 2 cấp tỉnh – xã theo sắp xếp hành chính 01/07/2025, không còn cấp quận / huyện).
// Giá trị lưu: "Xã / Phường, Tỉnh" (ví dụ "Phường Ba Đình, Hà Nội") – chuỗi này được ghi lên chip.
// Mỗi danh sách chỉ tải 1 lần, giữ trong bộ nhớ cho các lần mở form sau.

import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:http/http.dart' as http;

class Tinh {
  final int code;
  final String ten; // đã bỏ tiền tố "Tỉnh " / "Thành phố "
  const Tinh(this.code, this.ten);
}

class TinhThanh {
  static const _base = 'https://provinces.open-api.vn/api/v2';
  static Future<List<Tinh>>? _tinh;
  static final Map<int, Future<List<String>>> _xa = {};

  static Future<List<Tinh>> danhSachTinh() => _tinh ??= _taiTinh().catchError((Object e) {
        _tinh = null; // lỗi mạng => lần sau thử lại
        throw e;
      });

  static Future<List<String>> danhSachXa(int maTinh) => _xa[maTinh] ??= _taiXa(maTinh).catchError((Object e) {
        _xa.remove(maTinh);
        throw e;
      });

  static Future<dynamic> _get(String path) async {
    final res = await http.get(Uri.parse('$_base$path')).timeout(const Duration(seconds: 15));
    if (res.statusCode != 200) throw Exception('Lỗi tải dữ liệu hành chính (${res.statusCode})');
    return jsonDecode(utf8.decode(res.bodyBytes));
  }

  static Future<List<Tinh>> _taiTinh() async {
    final data = await _get('/p/') as List;
    final ds = data
        .map((e) => Tinh(e['code'] as int,
            (e['name'] as String).replaceFirst(RegExp(r'^(Tỉnh|Thành phố)\s+'), '').trim()))
        .toList()
      ..sort((a, b) => a.ten.compareTo(b.ten));
    return ds;
  }

  static Future<List<String>> _taiXa(int maTinh) async {
    final data = await _get('/p/$maTinh?depth=2') as Map<String, dynamic>;
    final ds = (data['wards'] as List).map((w) => (w['name'] as String).trim()).toSet().toList()..sort();
    return ds;
  }

  /// "Phường Ba Đình, Hà Nội" -> (xa: "Phường Ba Đình", tinh: "Hà Nội"). Không có dấu phẩy => chỉ có tỉnh.
  static ({String? xa, String? tinh}) tach(String? queQuan) {
    final s = queQuan?.trim() ?? '';
    if (s.isEmpty) return (xa: null, tinh: null);
    final i = s.lastIndexOf(',');
    if (i < 0) return (xa: null, tinh: s);
    return (xa: s.substring(0, i).trim(), tinh: s.substring(i + 1).trim());
  }
}

/// 2 ô chọn nối tiếp: Tỉnh / Thành phố -> Xã / Phường. [onChanged] trả "Xã, Tỉnh" khi chọn đủ, null khi chưa đủ.
class QueQuanPicker extends StatefulWidget {
  final String? giaTriBanDau;
  final ValueChanged<String?> onChanged;

  const QueQuanPicker({super.key, this.giaTriBanDau, required this.onChanged});

  @override
  State<QueQuanPicker> createState() => _QueQuanPickerState();
}

class _QueQuanPickerState extends State<QueQuanPicker> {
  late Future<List<Tinh>> _dsTinh;
  Tinh? _tinh;
  String? _xa;
  Future<List<String>>? _dsXa;
  bool _daGanBanDau = false;
  final _tinhCtrl = TextEditingController();
  final _xaCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    _dsTinh = TinhThanh.danhSachTinh();
  }

  @override
  void dispose() {
    _tinhCtrl.dispose();
    _xaCtrl.dispose();
    super.dispose();
  }

  void _bao() => widget.onChanged(_tinh != null && _xa != null ? '$_xa, ${_tinh!.ten}' : null);

  void _chonTinh(Tinh? t) {
    setState(() {
      _tinh = t;
      _xa = null;
      _xaCtrl.clear();
      _dsXa = t == null ? null : TinhThanh.danhSachXa(t.code);
    });
    _bao();
  }

  /// Sửa khách: chọn sẵn tỉnh / xã cũ nếu còn có trong danh sách mới.
  void _ganBanDau(List<Tinh> ds) {
    if (_daGanBanDau) return;
    _daGanBanDau = true;
    final cu = TinhThanh.tach(widget.giaTriBanDau);
    if (cu.tinh == null) return;
    final t = ds.where((e) => e.ten == cu.tinh).firstOrNull;
    if (t == null) return;
    _tinh = t;
    _tinhCtrl.text = t.ten;
    _dsXa = TinhThanh.danhSachXa(t.code);
    _xa = cu.xa;
    if (cu.xa != null) _xaCtrl.text = cu.xa!;
  }

  InputDecorationTheme get _vien =>
      InputDecorationTheme(border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)));

  Widget _loi(Object e, VoidCallback taiLai) => Row(children: [
        Expanded(child: Text('Không tải được: $e', style: const TextStyle(color: Colors.red))),
        TextButton.icon(onPressed: taiLai, icon: const Icon(Icons.refresh), label: const Text('Tải lại')),
      ]);

  Widget _dangTai(String chu) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: Row(children: [
          const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)),
          const SizedBox(width: 10),
          Text(chu),
        ]),
      );

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<List<Tinh>>(
      future: _dsTinh,
      builder: (context, snap) {
        if (snap.hasError) return _loi(snap.error!, () => setState(() => _dsTinh = TinhThanh.danhSachTinh()));
        if (!snap.hasData) return _dangTai('Đang tải danh sách tỉnh / thành...');
        _ganBanDau(snap.data!);
        return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          if (widget.giaTriBanDau?.isNotEmpty == true && _xa == null)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: Text('Quê quán hiện tại: ${widget.giaTriBanDau}',
                  style: TextStyle(fontSize: 12, color: Colors.grey.shade700)),
            ),
          DropdownMenu<Tinh>(
            controller: _tinhCtrl,
            initialSelection: _tinh,
            enableFilter: true,
            requestFocusOnTap: true,
            expandedInsets: EdgeInsets.zero,
            menuHeight: 320,
            label: const Text('Quê quán: Tỉnh / Thành phố'),
            leadingIcon: const Icon(Icons.location_city, color: Colors.blueAccent),
            inputDecorationTheme: _vien,
            dropdownMenuEntries: [for (final t in snap.data!) DropdownMenuEntry(value: t, label: t.ten)],
            onSelected: _chonTinh,
          ),
          const SizedBox(height: 12),
          if (_dsXa == null)
            Text('Chọn tỉnh / thành trước để chọn xã / phường', style: TextStyle(color: Colors.grey.shade600))
          else
            FutureBuilder<List<String>>(
              key: ValueKey(_tinh?.code),
              future: _dsXa,
              builder: (context, sx) {
                if (sx.hasError) {
                  return _loi(sx.error!, () => setState(() => _dsXa = TinhThanh.danhSachXa(_tinh!.code)));
                }
                if (!sx.hasData) return _dangTai('Đang tải xã / phường của ${_tinh?.ten}...');
                final ds = sx.data!;
                if (_xa != null && !ds.contains(_xa)) {
                  // xã cũ không còn trong danh sách mới => bắt chọn lại
                  WidgetsBinding.instance.addPostFrameCallback((_) {
                    if (!mounted) return;
                    setState(() {
                      _xa = null;
                      _xaCtrl.clear();
                    });
                    _bao();
                  });
                }
                return DropdownMenu<String>(
                  controller: _xaCtrl,
                  initialSelection: ds.contains(_xa) ? _xa : null,
                  enableFilter: true,
                  requestFocusOnTap: true,
                  expandedInsets: EdgeInsets.zero,
                  menuHeight: 320,
                  label: Text('Xã / Phường (${ds.length})'),
                  leadingIcon: const Icon(Icons.home_work, color: Colors.blueAccent),
                  inputDecorationTheme: _vien,
                  dropdownMenuEntries: [for (final x in ds) DropdownMenuEntry(value: x, label: x)],
                  onSelected: (x) {
                    setState(() => _xa = x);
                    _bao();
                  },
                );
              },
            ),
        ]);
      },
    );
  }
}
