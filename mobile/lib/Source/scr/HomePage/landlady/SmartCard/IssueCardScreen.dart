// Đường dẫn: lib/Source/scr/HomePage/landlady/SmartCard/IssueCardScreen.dart
//
// CẤP THẺ 1 CHẠM: chọn phòng đang có hợp đồng -> xem trước dữ liệu sẽ ghi -> bấm "Cấp thẻ".
// KHÔNG nhập tay gì cả: server lấy họ tên, ngày sinh, ảnh chân dung từ hồ sơ người thuê (nhập lúc thêm khách),
// ngày đăng ký = hôm nay, hạn = ngày kết thúc hợp đồng, rồi ghi tất cả xuống chip (AES, lệnh có chữ ký server).
// Thiếu ngày sinh / ảnh => báo rõ, sửa ở tab Người dùng (sửa xong server tự ghi lại xuống thẻ đang dùng).

import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/ParcelLockerAPI.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardAPI.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardDTO.dart';

import 'CardDialogs.dart';

class IssueCardScreen extends StatefulWidget {
  const IssueCardScreen({super.key});

  @override
  State<IssueCardScreen> createState() => _IssueCardScreenState();
}

class _IssueCardScreenState extends State<IssueCardScreen> {
  late Future<List<IssueCandidate>> _candidates = SmartCardAPI.issueCandidates();
  final _searchCtrl = TextEditingController();
  final Map<int, Future<Uint8List?>> _photos = {}; // ảnh chân dung theo tenantId (chỉ trong RAM)
  String _query = '';
  IssueCandidate? _sel;
  Map<String, dynamic>? _reader;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _inspect();
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _inspect() async {
    try {
      final r = await SmartCardAPI.inspectReader();
      if (mounted) setState(() => _reader = r);
    } catch (e) {
      if (mounted) setState(() => _reader = {'error': e.toString()});
    }
  }

  /// Giao tủ bưu kiện cho người thuê đang xem: chọn tủ TRỐNG có sẵn của khu, hoặc thêm tủ mới.
  /// Tủ mới hiện ngay bên dãy tủ của cây quẹt (C#); số tủ được ghi lên chip khi cấp thẻ.
  Future<void> _giaoTu(IssueCandidate c) async {
    if (c.propertyId == null) return;
    List<LockerItem> all;
    try {
      all = await ParcelLockerAPI.list();
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
      return;
    }
    if (!mounted) return;
    final trong = all.where((l) => l.propertyId == c.propertyId && l.tenantId == null).toList();
    final r = await showDialog<({int? id, String so})>(
      context: context,
      builder: (_) => _GiaoTuDialog(trong: trong, khu: c.propertyName ?? '', nguoi: c.fullName ?? ''),
    );
    if (r == null || !mounted) return;
    try {
      if (r.id != null) {
        await ParcelLockerAPI.assign(r.id!, c.tenantId);
      } else {
        await ParcelLockerAPI.create(c.propertyId!, r.so, tenantId: c.tenantId);
      }
      final list = await SmartCardAPI.issueCandidates();
      if (!mounted) return;
      CardDialogs.toast(context, 'Đã giao tủ ${r.so} cho ${c.fullName ?? 'người thuê'}');
      setState(() {
        _candidates = Future.value(list);
        _sel = list.firstWhere((x) => x.roomId == c.roomId, orElse: () => c);
      });
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    }
  }

  void _reload() => setState(() {
        _candidates = SmartCardAPI.issueCandidates();
        _photos.clear();
        _sel = null;
      });

  Future<void> _submit() async {
    final c = _sel;
    if (c == null || !c.ready) return;
    if (c.currentCardId != null) {
      final ok = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('Phòng đã có thẻ'),
          content: Text('Phòng ${c.roomNumber} đang có thẻ (${c.currentCardStatus}). Cấp thẻ mới sẽ thu hồi thẻ cũ. Tiếp tục?'),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Cấp thẻ mới')),
          ],
        ),
      );
      if (ok != true || !mounted) return;
    }
    setState(() => _busy = true);
    try {
      final d = await SmartCardAPI.issueAuto(c.roomId);
      if (!mounted) return;
      final pin = d.initialPin;
      if (pin != null && pin.isNotEmpty) {
        await CardDialogs.showPinOnce(context, pin, title: 'Đã cấp thẻ – PIN ban đầu', holder: c.fullName);
        if (!mounted) return;
      }
      CardDialogs.toast(context, 'Đã cấp thẻ cho ${c.fullName} – mọi thông tin + ảnh đã ghi xuống chip');
      Navigator.pop(context, true);
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: Colors.blueAccent,
        foregroundColor: Colors.white,
        title: const Text('Cấp thẻ thông minh'),
        actions: [IconButton(tooltip: 'Tải lại', icon: const Icon(Icons.refresh), onPressed: _busy ? null : _reload)],
      ),
      body: Readable(maxWidth: Readable.page, child: AbsorbPointer(
        absorbing: _busy,
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            _readerCard(),
            const SizedBox(height: 12),
            FutureBuilder<List<IssueCandidate>>(
              future: _candidates,
              builder: (context, snap) {
                if (snap.hasError) return Text('Lỗi tải phòng: ${snap.error}', style: const TextStyle(color: Colors.red));
                if (!snap.hasData) return const LinearProgressIndicator();
                final list = snap.data!;
                if (list.isEmpty) return const Text('Không có phòng nào đang có hợp đồng hiệu lực.');
                return _sel == null ? _roomSearch(list) : _preview(_sel!);
              },
            ),
          ],
        ),
      )),
    );
  }

  /// Rỗng => null (hiện '—').
  static String? _co(String? s) => s == null || s.trim().isEmpty ? null : s.trim();

  // ============================ XEM TRƯỚC DỮ LIỆU GHI LÊN THẺ ============================
  Widget _preview(IssueCandidate c) {
    final photo = _photos.putIfAbsent(c.tenantId, () => c.hasPhoto ? SmartCardAPI.tenantPhoto(c.tenantId) : Future.value(null));
    Widget row(String k, String? v, {bool missing = false}) => Padding(
          padding: const EdgeInsets.symmetric(vertical: 3),
          child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
            SizedBox(width: 105, child: Text(k, style: TextStyle(color: Colors.grey.shade700))),
            Expanded(
              child: Text(missing ? 'CHƯA CÓ' : (v ?? '—'),
                  style: TextStyle(fontWeight: FontWeight.w600, color: missing ? Colors.red : null)),
            ),
          ]),
        );
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Row(children: [
              const Icon(Icons.credit_card, color: Colors.blueAccent),
              const SizedBox(width: 8),
              const Expanded(child: Text('Dữ liệu sẽ ghi lên thẻ', style: TextStyle(fontWeight: FontWeight.bold, fontSize: 16))),
              TextButton(onPressed: () => setState(() => _sel = null), child: const Text('Đổi phòng')),
            ]),
            const Divider(),
            // Điện thoại hẹp: ảnh 96 + nhãn 105 chừa cột giá trị quá hẹp => "15/01/200|6", CCCD bẻ đôi.
            // Dưới 560dp đặt ảnh lên trên, bảng dữ liệu dùng hết chiều ngang.
            LayoutBuilder(builder: (context, box) {
              final photoBox = Container(
                width: 96,
                height: 120,
                decoration: BoxDecoration(color: Colors.grey.shade200, borderRadius: BorderRadius.circular(10)),
                clipBehavior: Clip.antiAlias,
                child: FutureBuilder<Uint8List?>(
                  future: photo,
                  builder: (_, s) {
                    if (s.connectionState != ConnectionState.done) return const Center(child: CircularProgressIndicator(strokeWidth: 2));
                    if (s.data == null) return const Center(child: Icon(Icons.no_photography, color: Colors.red, size: 36));
                    return Image.memory(s.data!, fit: BoxFit.cover);
                  },
                ),
              );
              final rows = Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  row('Họ tên', c.fullName, missing: c.missing.contains('Họ tên')),
                  row('Ngày sinh', CardDialogs.date(c.dateOfBirth), missing: c.dateOfBirth == null),
                  row('Số CCCD', _co(c.identityNumber)),
                  row('Số điện thoại', _co(c.phoneNumber)),
                  row('Quê quán', _co(c.hometown)),
                  row('Ngày đăng ký', CardDialogs.date(c.issuedDate)),
                  row('Hạn sử dụng', '${CardDialogs.date(c.expiryDate)} (hết hợp đồng)'),
                  row('Khu trọ', _co(c.propertyName)),
                  row('Phòng', _co(c.roomNumber)),
                  row('Tủ bưu kiện', _co(c.lockerNumbers) ?? 'Trống'),
                  Align(
                    alignment: Alignment.centerLeft,
                    child: TextButton.icon(
                      onPressed: _busy ? null : () => _giaoTu(c),
                      icon: const Icon(Icons.markunread_mailbox, size: 18),
                      label: Text(_co(c.lockerNumbers) == null ? 'Thêm / giao tủ' : 'Giao thêm tủ'),
                    ),
                  ),
                  row('Ảnh chân dung', c.hasPhoto ? 'Có' : null, missing: !c.hasPhoto),
                ]);
              if (box.maxWidth < 560) {
                return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                  Center(child: photoBox),
                  const SizedBox(height: 12),
                  rows,
                ]);
              }
              return Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                photoBox,
                const SizedBox(width: 14),
                Expanded(child: rows),
              ]);
            }),
          ]),
        ),
      ),
      if (!c.ready)
        Card(
          color: Colors.red.shade50,
          child: ListTile(
            leading: const Icon(Icons.warning_amber, color: Colors.red),
            title: Text('Thiếu: ${c.missing.join(', ')}'),
            subtitle: const Text('Vào tab Người dùng > Sửa khách để bổ sung, rồi quay lại đây (bấm tải lại).'),
          ),
        ),
      if (c.currentCardId != null)
        Card(
          color: Colors.orange.shade50,
          child: ListTile(
            leading: const Icon(Icons.info_outline, color: Colors.orange),
            title: Text('Phòng đang có thẻ (${c.currentCardStatus})'),
            subtitle: const Text('Cấp thẻ mới sẽ thu hồi thẻ cũ.'),
          ),
        ),
      const SizedBox(height: 12),
      FilledButton.icon(
        style: FilledButton.styleFrom(backgroundColor: Colors.blueAccent, minimumSize: const Size.fromHeight(50)),
        onPressed: _busy || !c.ready ? null : _submit,
        icon: _busy
            ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
            : const Icon(Icons.nfc),
        label: const Text('Cấp thẻ và ghi xuống chip'),
      ),
    ]);
  }

  // ============================ TÌM PHÒNG / NGƯỜI THUÊ ĐỂ CẤP THẺ ============================
  /// Bỏ dấu tiếng Việt + chữ thường: gõ "nguyen van a" vẫn tìm ra "Nguyễn Văn A".
  static String _norm(String s) {
    const from = 'àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ';
    const to = 'aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd';
    final lower = s.toLowerCase();
    final b = StringBuffer();
    for (final ch in lower.split('')) {
      final i = from.indexOf(ch);
      b.write(i >= 0 ? to[i] : ch);
    }
    return b.toString();
  }

  Widget _roomSearch(List<IssueCandidate> list) {
    final q = _norm(_query.trim());
    final matches = q.isEmpty
        ? list
        : list.where((c) {
            final hay = _norm('${c.propertyName ?? ''} p.${c.roomNumber} phong ${c.roomNumber} '
                '${c.fullName ?? ''} ${c.phoneNumber ?? ''} ${c.email ?? ''}');
            return q.split(RegExp(r'\s+')).every(hay.contains);
          }).toList();
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      TextField(
        controller: _searchCtrl,
        decoration: InputDecoration(
          labelText: 'Tìm phòng / người thuê',
          hintText: 'Số phòng, tên, SĐT, email, tên khu...',
          prefixIcon: const Icon(Icons.search),
          border: const OutlineInputBorder(),
          suffixIcon: _query.isEmpty
              ? null
              : IconButton(
                  icon: const Icon(Icons.clear),
                  onPressed: () => setState(() {
                    _searchCtrl.clear();
                    _query = '';
                  }),
                ),
        ),
        onChanged: (v) => setState(() => _query = v),
      ),
      const SizedBox(height: 4),
      Text('${matches.length}/${list.length} phòng có hợp đồng hiệu lực', style: Theme.of(context).textTheme.bodySmall),
      const SizedBox(height: 4),
      if (matches.isEmpty)
        const Padding(
          padding: EdgeInsets.all(12),
          child: Text('Không tìm thấy phòng / người thuê phù hợp', textAlign: TextAlign.center),
        )
      else
        Card(
          margin: EdgeInsets.zero,
          child: Column(children: [
            for (final c in matches) ...[
              ListTile(
                dense: true,
                leading: CircleAvatar(
                  backgroundColor: c.ready ? Colors.green.shade100 : Colors.red.shade100,
                  child: Text(c.roomNumber ?? '', style: const TextStyle(fontSize: 11)),
                ),
                title: Text(c.fullName ?? '—'),
                subtitle: Text(
                  '${c.propertyName ?? ''} • ${c.phoneNumber ?? ''}'
                  '${c.currentCardId != null ? ' • đang có thẻ' : ''}'
                  '${c.ready ? '' : '\n⚠ Thiếu: ${c.missing.join(', ')}'}',
                ),
                isThreeLine: !c.ready,
                trailing: const Icon(Icons.chevron_right),
                onTap: () {
                  FocusScope.of(context).unfocus();
                  setState(() => _sel = c);
                },
              ),
              const Divider(height: 1),
            ],
          ]),
        ),
    ]);
  }

  Widget _readerCard() {
    final r = _reader;
    String text;
    Color color = Colors.blueGrey;
    if (r == null) {
      text = 'Đang kiểm tra đầu đọc...';
    } else if (r['error'] != null) {
      text = r['error'].toString();
      color = Colors.red;
    } else if (r['cardPresent'] == false) {
      text = 'Cây quẹt chưa có thẻ – cắm 1 thẻ TRẮNG vào cây (the_1_<UID>.bat… → "Cắm vào cây") rồi bấm ⟳.';
      color = Colors.orange;
    } else if (r['registered'] == true && r['status'] != 'REVOKED') {
      text = 'Thẻ trong cây (${r['cardUid']}) đã có chủ – phòng ${r['roomNumber'] ?? '—'}.\n'
          'Rút thẻ này ra và cắm 1 thẻ TRẮNG vào cây quẹt để cấp.';
      color = Colors.orange;
    } else {
      text = 'Thẻ trắng sẵn sàng: ${r['cardUid']}';
      color = Colors.green;
    }
    return Card(
      child: ListTile(
        leading: Icon(Icons.nfc, color: color),
        title: const Text('Đầu đọc thẻ'),
        subtitle: Text(text, style: TextStyle(color: color)),
        trailing: IconButton(tooltip: 'Đọc lại thẻ trong cây quẹt', icon: const Icon(Icons.refresh), onPressed: _inspect),
      ),
    );
  }
}

/// Chọn tủ trống có sẵn của khu, hoặc nhập số tủ mới.
class _GiaoTuDialog extends StatefulWidget {
  final List<LockerItem> trong;
  final String khu;
  final String nguoi;

  const _GiaoTuDialog({required this.trong, required this.khu, required this.nguoi});

  @override
  State<_GiaoTuDialog> createState() => _GiaoTuDialogState();
}

class _GiaoTuDialogState extends State<_GiaoTuDialog> {
  int? _id; // null = thêm tủ mới
  final _so = TextEditingController();
  String? _loi;

  @override
  void initState() {
    super.initState();
    if (widget.trong.isNotEmpty) _id = widget.trong.first.id;
  }

  @override
  void dispose() {
    _so.dispose();
    super.dispose();
  }

  void _ok() {
    if (_id != null) {
      Navigator.pop(context, (id: _id, so: widget.trong.firstWhere((l) => l.id == _id).lockerNumber));
      return;
    }
    final so = _so.text.trim().toUpperCase();
    if (!RegExp(r'^[A-Z0-9-]{1,10}$').hasMatch(so)) {
      setState(() => _loi = 'Số tủ 1-10 ký tự (chữ, số, gạch ngang), VD A01');
      return;
    }
    Navigator.pop(context, (id: null, so: so));
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: const Text('Giao tủ bưu kiện'),
        content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Text('${widget.nguoi} • ${widget.khu}', style: const TextStyle(color: Colors.grey)),
          const SizedBox(height: 8),
          DropdownButtonFormField<int?>(
            initialValue: _id,
            decoration: const InputDecoration(labelText: 'Tủ'),
            items: [
              for (final l in widget.trong) DropdownMenuItem<int?>(value: l.id, child: Text('Tủ ${l.lockerNumber} (trống)')),
              const DropdownMenuItem<int?>(value: null, child: Text('+ Thêm tủ mới')),
            ],
            onChanged: (v) => setState(() {
              _id = v;
              _loi = null;
            }),
          ),
          if (_id == null)
            TextField(
              controller: _so,
              autofocus: true,
              textCapitalization: TextCapitalization.characters,
              decoration: InputDecoration(labelText: 'Số tủ mới', hintText: 'VD A01', errorText: _loi),
              onSubmitted: (_) => _ok(),
            ),
          const SizedBox(height: 8),
          const Text('Tủ mới hiện ngay bên dãy tủ của cây quẹt. Số tủ được ghi lên chip khi cấp thẻ.',
              style: TextStyle(fontSize: 12, color: Colors.grey)),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(onPressed: _ok, child: const Text('Giao tủ')),
        ],
      );
}
