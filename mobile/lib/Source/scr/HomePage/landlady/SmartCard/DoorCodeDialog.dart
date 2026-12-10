// Đường dẫn: lib/Source/scr/HomePage/landlady/SmartCard/DoorCodeDialog.dart
//
// MÃ CHUNG CỦA NHÀ TRỌ (chủ trọ xem / đặt / đổi): CHỈ dùng khi máy quẹt mất kết nối server – người thuê cắm thẻ + PIN,
// rồi nhập đúng mã chung mới mở được cổng, tủ bưu kiện, mượn / trả đồ. Có server thì không cần mã.
// Server lưu mã 2 dạng: bản băm PBKDF2 (cây quẹt tải về để tự kiểm, kể cả offline) + bản mã AES-256-GCM (chỉ để
// chủ trọ xem lại ở đây). Đổi mã => cây quẹt tải bản băm mới ngay.
//
//  - MaChungBanner: thanh luôn hiện ở đầu màn Thẻ thông minh (mã ẩn ••••, bấm con mắt để xem, nút Đổi mã)
//  - DoorCodeDialog: hộp đặt / đổi mã

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardAPI.dart' show CardHttp;

import 'CardDialogs.dart';

const _base = '/api/landlady/door-code';

Future<Map<String, dynamic>> _taiTrangThai() async => CardHttp.map(await CardHttp.send('GET', _base));

String? _gio(Object? v) => v?.toString().replaceFirst('T', ' ').split('.').first;

/// Thanh mã chung ở đầu màn Thẻ thông minh.
class MaChungBanner extends StatefulWidget {
  const MaChungBanner({super.key});

  @override
  State<MaChungBanner> createState() => _MaChungBannerState();
}

class _MaChungBannerState extends State<MaChungBanner> {
  Map<String, dynamic>? _st;
  Object? _loi;
  bool _hien = false;

  @override
  void initState() {
    super.initState();
    _tai();
  }

  Future<void> _tai() async {
    try {
      final st = await _taiTrangThai();
      if (mounted) setState(() => (_st = st, _loi = null));
    } catch (e) {
      if (mounted) setState(() => _loi = e);
    }
  }

  Future<void> _doi() async {
    final doi = await DoorCodeDialog.show(context, trangThai: _st);
    if (doi == true) {
      setState(() => _hien = true);
      _tai();
    }
  }

  @override
  Widget build(BuildContext context) {
    final daCo = _st?['set'] == true;
    final ma = _st?['code']?.toString();
    final mau = _st == null ? Colors.grey : (daCo ? Colors.indigo : Colors.deepOrange); // chưa đặt = cảnh báo, không phải lỗi
    return Container(
      margin: const EdgeInsets.fromLTRB(12, 10, 12, 4),
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      decoration: BoxDecoration(
        color: mau.withValues(alpha: 0.08),
        border: Border.all(color: mau.withValues(alpha: 0.4)),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(children: [
        Icon(Icons.pin, color: mau),
        const SizedBox(width: 10),
        Expanded(
          child: _loi != null
              ? Text('Không tải được mã chung: $_loi', style: const TextStyle(color: Colors.red))
              : _st == null
                  ? const Text('Đang tải mã chung...')
                  : Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
                      // Wrap (không phải Row): màn hẹp + nút "Đặt mã" bên phải => "CHƯA ĐẶT" tràn 21px
                      Wrap(crossAxisAlignment: WrapCrossAlignment.center, children: [
                        if (!daCo)
                          Text('Chưa đặt mã chung', style: TextStyle(color: Colors.deepOrange.shade700, fontWeight: FontWeight.bold))
                        else
                          const Text('Mã chung: ', style: TextStyle(fontWeight: FontWeight.w600)),
                        if (!daCo)
                          const SizedBox.shrink()
                        else if (ma == null)
                          const Text('(đặt từ bản cũ – đổi lại 1 lần để xem được)', style: TextStyle(color: Colors.grey))
                        else
                          Text(_hien ? ma : '•' * ma.length,
                              style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold, letterSpacing: 3)),
                        if (daCo && ma != null)
                          IconButton(
                            visualDensity: VisualDensity.compact,
                            tooltip: _hien ? 'Ẩn mã' : 'Hiện mã',
                            icon: Icon(_hien ? Icons.visibility_off : Icons.visibility, size: 20),
                            onPressed: () => setState(() => _hien = !_hien),
                          ),
                      ]),
                      Text(
                        daCo
                            ? 'Người thuê nhập mã này khi máy quẹt mất kết nối server'
                                '${_gio(_st!['updatedAt']) == null ? '' : ' • đổi lúc ${_gio(_st!['updatedAt'])}'}'
                            : 'Chưa có mã thì khi mất server, máy quẹt không mở được cổng và tủ',
                        style: TextStyle(fontSize: 12, color: Colors.grey.shade700),
                      ),
                    ]),
        ),
        if (_loi != null)
          IconButton(tooltip: 'Tải lại', icon: const Icon(Icons.refresh), onPressed: _tai)
        else
          FilledButton.tonal(onPressed: _st == null ? null : _doi, child: Text(daCo ? 'Đổi mã' : 'Đặt mã')),
      ]),
    );
  }
}

class DoorCodeDialog extends StatefulWidget {
  final Map<String, dynamic>? trangThai;

  const DoorCodeDialog({super.key, this.trangThai});

  /// Trả true khi đã đổi mã.
  static Future<bool?> show(BuildContext context, {Map<String, dynamic>? trangThai}) =>
      showDialog<bool>(context: context, builder: (_) => DoorCodeDialog(trangThai: trangThai));

  @override
  State<DoorCodeDialog> createState() => _DoorCodeDialogState();
}

class _DoorCodeDialogState extends State<DoorCodeDialog> {
  Map<String, dynamic>? _status;
  final _ma = TextEditingController();
  final _ma2 = TextEditingController();
  String? _loi;
  bool _busy = false;
  bool _an = true;

  @override
  void initState() {
    super.initState();
    _status = widget.trangThai;
    if (_status == null) {
      _taiTrangThai().then((v) {
        if (mounted) setState(() => _status = v);
      }).catchError((e) {
        if (mounted) setState(() => _loi = e.toString());
      });
    }
  }

  @override
  void dispose() {
    _ma.dispose();
    _ma2.dispose();
    super.dispose();
  }

  Future<void> _luu() async {
    final a = _ma.text.trim(), b = _ma2.text.trim();
    if (!RegExp(r'^\d{4,8}$').hasMatch(a)) return setState(() => _loi = 'Mã chung gồm 4-8 chữ số');
    if (a != b) return setState(() => _loi = 'Hai lần nhập không khớp');
    if (a == _status?['code']?.toString()) return setState(() => _loi = 'Mã mới trùng mã đang dùng');
    final daCo = _status?['set'] == true;
    if (!await CardDialogs.confirm(context, daCo ? 'Đổi mã chung' : 'Đặt mã chung',
        'Mọi người thuê sẽ phải dùng mã mới ở cây quẹt (người đang dùng cũng phải nhập lại). Tiếp tục?')) {
      return;
    }
    setState(() {
      _busy = true;
      _loi = null;
    });
    try {
      final r = CardHttp.map(await CardHttp.send('PUT', _base, body: {'code': a}));
      if (!mounted) return;
      Navigator.pop(context, true);
      CardDialogs.toast(context, r['message']?.toString() ?? 'Đã đổi mã chung');
    } catch (e) {
      if (mounted) setState(() => _loi = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final daCo = _status?['set'] == true;
    final maCu = _status?['code']?.toString();
    final luc = _gio(_status?['updatedAt']);
    InputDecoration deco(String label) => InputDecoration(
          labelText: label,
          counterText: '',
          suffixIcon: IconButton(
            icon: Icon(_an ? Icons.visibility : Icons.visibility_off),
            onPressed: () => setState(() => _an = !_an),
          ),
        );
    return AlertDialog(
      title: const Row(children: [Icon(Icons.pin, color: Colors.indigo), SizedBox(width: 8), Text('Mã chung nhà trọ')]),
      content: SingleChildScrollView(
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          const Text('Chỉ dùng khi máy quẹt mất kết nối server: người thuê cắm thẻ + PIN, rồi nhập mã này mới mở được cổng, '
              'tủ bưu kiện, mượn / trả đồ. Có server thì không cần mã.', style: TextStyle(fontSize: 13, color: Colors.grey)),
          const SizedBox(height: 10),
          if (_status == null && _loi == null) const LinearProgressIndicator(),
          if (_status != null)
            Text(
                daCo
                    ? 'Mã đang dùng: ${maCu == null ? '(không xem được – đặt từ bản cũ)' : (_an ? '•' * maCu.length : maCu)}'
                        ' • phiên bản ${_status!['version']}${luc == null ? '' : ' • đổi lúc $luc'}'
                    : 'Chưa đặt mã chung – khi mất server cây quẹt sẽ khóa các chức năng chung',
                style: TextStyle(fontWeight: FontWeight.w600, color: daCo ? Colors.green.shade800 : Colors.red)),
          TextField(
            controller: _ma,
            obscureText: _an,
            maxLength: 8,
            keyboardType: TextInputType.number,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            decoration: deco(daCo ? 'Mã chung MỚI (4-8 số)' : 'Mã chung (4-8 số)'),
          ),
          TextField(
            controller: _ma2,
            obscureText: _an,
            maxLength: 8,
            keyboardType: TextInputType.number,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            decoration: deco('Nhập lại mã'),
            onSubmitted: (_) => _luu(),
          ),
          if (_loi != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(_loi!, style: const TextStyle(color: Colors.red))),
        ]),
      ),
      actions: [
        TextButton(onPressed: _busy ? null : () => Navigator.pop(context), child: const Text('Đóng')),
        FilledButton(onPressed: _busy ? null : _luu, child: Text(daCo ? 'Đổi mã' : 'Đặt mã')),
      ],
    );
  }
}
