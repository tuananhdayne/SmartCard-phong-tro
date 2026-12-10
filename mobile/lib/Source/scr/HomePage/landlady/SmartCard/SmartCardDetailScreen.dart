// Đường dẫn: lib/Source/scr/HomePage/landlady/SmartCard/SmartCardDetailScreen.dart
//
// CHI TIẾT THẺ (chủ trọ) – 1 trang cuộn, không còn tab nhỏ:
//   [Hình thẻ cư dân] -> [Ra vào / tủ đồ: chỉ cần PIN] -> [Ví: OTP gửi về điện thoại người thuê]
//   -> [Chip & PIN] -> [Thông tin] -> [Quẹt thẻ gần đây | Giao dịch gần đây + "Xem tất cả"].
// Nhận ValueNotifier của dòng trong danh sách -> cập nhật ở đây thì dòng ngoài danh sách tự đổi theo.

import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Motion.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:image_picker/image_picker.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardAPI.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardDTO.dart';

import 'CardDialogs.dart';
import 'ResidentCardView.dart';

/// Lỗi OTP/PIN có thể nhập lại với CÙNG mã (sai mã, sai PIN còn lượt) – trả false nếu phải gửi mã mới.
bool walletErrorRetryable(Object e) {
  if (e is! CardApiException) return false;
  final m = e.message.toLowerCase();
  const fatal = ['hết hạn', 'bị hủy', 'không tồn tại', 'bị khóa', 'không khớp với giao dịch'];
  if (fatal.any(m.contains)) return false;
  if (e.pinTriesRemaining != null) return e.pinTriesRemaining! > 0;
  return e.statusCode == 400 && (m.contains('sai mã') || m.contains('pin'));
}

class SmartCardDetailScreen extends StatefulWidget {
  final ValueNotifier<SmartCardItem> item;

  const SmartCardDetailScreen({super.key, required this.item});

  @override
  State<SmartCardDetailScreen> createState() => _SmartCardDetailScreenState();
}

class _SmartCardDetailScreenState extends State<SmartCardDetailScreen> {
  SmartCardDetail? _detail;
  bool _busy = false;
  Object? _error;
  int _historyToken = 0; // tăng -> 2 khối "gần đây" tải lại

  /// Dữ liệu đọc từ CHIP sau khi người thuê nhập PIN. null = đang ẨN (chỉ hiện họ tên + UID).
  CardReadResult? _chip;
  Uint8List? _chipImg;
  bool get _an => _chip == null;

  int get _id => widget.item.value.id;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final d = await SmartCardAPI.detail(_id);
      if (!mounted) return;
      widget.item.value = d.card;
      setState(() {
        _detail = d;
        _error = null;
        _historyToken++;
      });
    } catch (e) {
      if (mounted) setState(() => _error = e);
    }
  }

  /// Chạy 1 thao tác có lớp phủ chờ. [rethrowError] = true -> ném lỗi cho caller tự xử lý.
  Future<T?> _run<T>(Future<T> Function() action, {String? success, bool rethrowError = false}) async {
    if (_busy) return null;
    setState(() => _busy = true);
    try {
      final r = await action();
      if (mounted && success != null) CardDialogs.toast(context, success);
      return r;
    } catch (e) {
      if (rethrowError) rethrow;
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
      return null;
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  /// Mọi thao tác THAY ĐỔI thẻ của chủ trọ đều cần người thuê nhập PIN (chip tự kiểm).
  Future<String?> _tenantPin(String viec) => CardDialogs.askPin(context,
      title: 'Người thuê nhập PIN', message: 'Cần PIN của người thuê để $viec (thẻ phải đang cắm ở đầu đọc).');

  // ============================ VÍ: CHỦ TRỌ CHỈ ĐƯỢC NẠP (chỉ cần OTP người thuê) ============================
  Future<void> _wallet() async {
    const title = 'Nạp tiền vào thẻ';
    final input = await CardDialogs.askAmount(context, title: title);
    if (input == null || !mounted) return;
    // Thao tác nhạy cảm: hỏi lại cho chắc trước khi gửi OTP
    final c = widget.item.value;
    final ok = await CardDialogs.confirm(context, 'Xác nhận nạp tiền',
        'Bạn có chắc chắn nạp ${CardDialogs.vnd(input.amount)} vào thẻ của ${c.holderName ?? 'người thuê'}'
        '${c.roomNumber == null ? '' : ' (phòng ${c.roomNumber})'}?\n\nSố tiền: ${CardDialogs.vnd(input.amount)}');
    if (!ok || !mounted) return;

    // 1) Server gửi mã OTP tới điện thoại người thuê
    final ticket = await _run(() => SmartCardAPI.walletOtp(_id, 'CREDIT', input.amount));
    if (ticket == null || !mounted) return;
    final expiresAt = DateTime.now().add(Duration(seconds: ticket.expiresInSeconds));

    // 2) Nhập OTP (không cần PIN). Sai mã -> nhập lại với CÙNG mã cho tới khi hết hạn.
    String? lastError;
    while (mounted) {
      final left = expiresAt.difference(DateTime.now()).inSeconds;
      if (left <= 0) {
        CardDialogs.toast(context, 'Mã xác nhận đã hết hạn, hãy thực hiện lại', error: true);
        return;
      }
      final where = ticket.pushSent ? 'điện thoại' : 'app (mục Thẻ của tôi)';
      final msg = StringBuffer('Nạp ${CardDialogs.vnd(ticket.amount)} – '
          '${ticket.holderName ?? 'người thuê'}${ticket.roomNumber == null ? '' : ' (phòng ${ticket.roomNumber})'}.\n'
          'Mã 6 số đã gửi tới $where của người thuê.');
      if (lastError != null) msg.write('\n\n⚠ $lastError');
      final code = await CardDialogs.askOtp(context,
          title: title, message: msg.toString(), expiresInSeconds: left, needPin: false); // Nạp chỉ cần OTP người thuê
      if (code == null || !mounted) return;

      try {
        final r = await _run(
          () => SmartCardAPI.credit(_id, ticket.amount, requestId: ticket.requestId, otp: code.otp, description: input.note),
          rethrowError: true,
        );
        if (r == null || !mounted) return;
        widget.item.value = widget.item.value.copyWith(lastKnownBalance: r.balance);
        setState(() => _historyToken++);
        final kq = 'Đã nạp ${CardDialogs.vnd(ticket.amount)}\nSố dư ${CardDialogs.vnd(r.balance)}';
        if (r.macValid) {
          ResultFlash.show(context, ok: true, message: kq); // dấu ✓ giữa màn, như kiosk
        } else {
          CardDialogs.toast(context, '$kq – chữ ký chip không hợp lệ', error: true);
        }
        return;
      } catch (e) {
        if (!mounted) return;
        if (!walletErrorRetryable(e)) {
          CardDialogs.toast(context, e.toString(), error: true);
          return;
        }
        lastError = e.toString();
      }
    }
  }

  // ============================ CHIP / PIN ============================
  Future<void> _readChip() async {
    final pin = await CardDialogs.askPin(context);
    if (pin == null || !mounted) return;
    final r = await _run(() => SmartCardAPI.readCard(_id, pin));
    if (r == null || !mounted) return;
    if (r.balance != null) widget.item.value = widget.item.value.copyWith(lastKnownBalance: r.balance);
    Uint8List? img;
    if (r.photoBase64 != null && r.photoBase64!.isNotEmpty) {
      try {
        img = base64Decode(r.photoBase64!);
      } catch (_) {
        img = null; // dữ liệu ảnh hỏng không làm sập dialog
      }
    }
    setState(() {
      _chip = r;
      _chipImg = img;
    });
    CardDialogs.toast(context,
        r.matchesServer ? 'Đã đọc chip – dữ liệu khớp server' : 'Đã đọc chip – không khớp server, nên ghi lại xuống thẻ',
        error: !r.matchesServer);
  }

  /// Người thuê quên PIN: server gửi mã về app người thuê -> người thuê đọc mã -> chủ trọ nhập
  /// -> server sinh PIN ngẫu nhiên mới, ghi xuống chip (lệnh có chữ ký), hiện 1 lần.
  Future<void> _resetPin() async {
    final ok = await CardDialogs.confirm(context, 'Đặt lại PIN',
        'Server sẽ gửi mã xác nhận về app của người thuê. Người thuê đọc mã cho bạn nhập để đặt PIN mới. Tiếp tục?');
    if (!ok || !mounted) return;
    final t = await _run(() => SmartCardAPI.resetPinRequest(_id));
    if (t == null || !mounted) return;
    while (mounted) {
      final r = await CardDialogs.askOtp(context,
          title: 'Mã đặt lại PIN',
          message: t.pushSent
              ? 'Đã gửi mã tới điện thoại người thuê. Nhập mã người thuê đọc cho bạn.'
              : 'Người thuê mở app (Thẻ của tôi) để xem mã, rồi đọc cho bạn nhập.',
          expiresInSeconds: t.expiresInSeconds);
      if (r == null || !mounted) return;
      String? err;
      String? pin;
      try {
        pin = await SmartCardAPI.resetPinConfirm(_id, t.requestId, r.otp);
      } catch (e) {
        err = e.toString();
      }
      if (!mounted) return;
      if (pin != null) {
        await CardDialogs.showPinOnce(context, pin, title: 'PIN mới của thẻ', holder: _detail?.card.holderName);
        return;
      }
      CardDialogs.toast(context, err ?? 'Lỗi', error: true);
      if (err != null && (err.contains('hết hạn') || err.contains('quá'))) return;
    }
  }

  Future<void> _changePhoto() async {
    final x = await ImagePicker().pickImage(source: ImageSource.gallery, maxWidth: 800, imageQuality: 80);
    if (x == null || !mounted) return;
    final bytes = await x.readAsBytes();
    if (!mounted) return;
    final pin = await _tenantPin('đổi ảnh trên thẻ');
    if (pin == null || !mounted) return;
    final d = await _run(() => SmartCardAPI.updatePhoto(_id, bytes, pin), success: 'Đã cập nhật ảnh (server + chip)');
    if (d == null || !mounted) return;
    widget.item.value = d.card; // photoVersion tăng -> cacheKey mới
    setState(() => _detail = d);
  }

  Future<void> _editInfo() async {
    final d = _detail;
    if (d == null) return;
    final r = await showDialog<({String name, DateTime? dob, DateTime? exp})>(
      context: context,
      builder: (_) => _EditInfoDialog(name: d.card.holderName ?? '', dob: d.dateOfBirth, exp: d.card.expiryDate),
    );
    if (r == null || !mounted) return;
    final pin = await _tenantPin('sửa thông tin trên thẻ');
    if (pin == null || !mounted) return;
    final res = await _run(() => SmartCardAPI.updateInfo(_id, pin: pin, holderName: r.name, dateOfBirth: r.dob, expiryDate: r.exp),
        success: 'Đã cập nhật thông tin');
    if (res == null || !mounted) return;
    widget.item.value = res.card;
    setState(() => _detail = res);
  }

  /// Ghi lại họ tên / ngày sinh / ảnh trong hồ sơ người thuê xuống chip (thẻ đang cắm ở đầu đọc).
  Future<void> _sync() async {
    final pin = await _tenantPin('ghi hồ sơ mới xuống thẻ');
    if (pin == null || !mounted) return;
    final res = await _run(() => SmartCardAPI.syncCard(_id, pin), success: 'Đã ghi lại hồ sơ người thuê xuống thẻ');
    if (res == null || !mounted) return;
    widget.item.value = res.card;
    setState(() => _detail = res);
  }

  Future<void> _setStatus(String status) async {
    if (status == 'REVOKED' &&
        !await CardDialogs.confirm(context, 'Thu hồi thẻ', 'Thẻ sẽ không dùng được nữa. Tiếp tục?')) {
      return;
    }
    if (!mounted) return;
    // Khóa / mở khóa / thu hồi: chủ trọ tự quyết, KHÔNG cần PIN người thuê.
    if (status == 'ACTIVE') {
      // PIN trên chip (nếu bị khóa do nhập sai) tự gỡ khóa lần tới cắm vào cây
      if (!await CardDialogs.confirm(context, 'Mở khóa thẻ', 'Mở khóa thẻ này? Người thuê dùng lại được ngay.')) return;
    } else if (status == 'LOCKED') {
      if (!await CardDialogs.confirm(context, 'Khóa thẻ',
          'Khóa thẻ này? Thẻ không dùng được ở cây quẹt; chip bị khóa luôn lần tới cắm vào cây.')) {
        return;
      }
    }
    if (!mounted) return;
    final r = await _run(() => SmartCardAPI.setStatus(_id, status), success: 'Đã đổi trạng thái');
    if (r != null) widget.item.value = r;
  }

  // ============================ UI ============================
  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFFF3F6F4),
      appBar: AppBar(
        backgroundColor: Colors.blueAccent,
        foregroundColor: Colors.white,
        title: ValueListenableBuilder<SmartCardItem>(
          valueListenable: widget.item,
          builder: (_, c, _) => Text(c.holderName ?? 'Thẻ #${c.id}'),
        ),
        actions: [
          PopupMenuButton<String>(
            tooltip: 'Trạng thái thẻ',
            onSelected: _setStatus,
            // Chỉ bật thao tác hợp lệ với trạng thái hiện tại
            itemBuilder: (_) {
              final st = widget.item.value.status;
              return [
                PopupMenuItem(value: 'ACTIVE', enabled: st == 'LOCKED', child: const Text('Mở khóa (kích hoạt lại)')),
                PopupMenuItem(value: 'LOCKED', enabled: st == 'ACTIVE', child: const Text('Khóa thẻ')),
                PopupMenuItem(value: 'REVOKED', enabled: st != 'REVOKED', child: const Text('Thu hồi thẻ')),
              ];
            },
          ),
        ],
      ),
      body: Readable(maxWidth: Readable.page, child: Stack(children: [
        _body(),
        if (_busy)
          const Positioned.fill(
            child: ColoredBox(color: Color(0x33000000), child: Center(child: CircularProgressIndicator())),
          ),
      ])),
    );
  }

  Widget _body() {
    if (_error != null && _detail == null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const Icon(Icons.cloud_off, size: 48, color: Colors.grey),
            const SizedBox(height: 8),
            Text(_error.toString(), textAlign: TextAlign.center),
            TextButton(onPressed: _load, child: const Text('Thử lại')),
          ]),
        ),
      );
    }
    return RefreshIndicator(
      onRefresh: _load,
      child: ValueListenableBuilder<SmartCardItem>(
        valueListenable: widget.item,
        builder: (context, c, _) {
          final usable = c.isActive && !c.expired; // khóa / thu hồi / hết hạn -> không quẹt, không giao dịch
          return ListView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 32),
            children: [
              ResidentCardView(
                card: c,
                an: _an, // chưa đọc chip + PIN: chỉ họ tên + UID
                chip: _chip, // đã đọc chip: hiện toàn bộ theo dữ liệu chip
                anhChip: _chipImg,
                dateOfBirth: _an ? null : _detail?.dateOfBirth,
                photoCacheKey: c.photoCacheKey,
                photoGroup: c.photoGroup,
                onChangePhoto: c.isRevoked || _an ? null : _changePhoto,
              ),
              if (!usable)
                _notice(c.isRevoked
                    ? 'Thẻ đã thu hồi – chỉ xem lịch sử.'
                    : c.expired
                        ? 'Thẻ đã hết hạn – sửa "Hạn sử dụng" để dùng tiếp.'
                        : 'Thẻ đang khóa – mở khóa ở menu ⋮ để dùng.'),
              const SizedBox(height: 16),
              _whoDoesWhat(),
              const SizedBox(height: 8),
              _section('Ví trên thẻ', 'Nạp tiền: chỉ cần mã OTP gửi về điện thoại người thuê', [
                CardActionButton(
                  icon: Icons.add_card,
                  label: 'Nạp tiền cho người thuê',
                  color: Colors.green,
                  onTap: usable ? _wallet : null,
                ),
              ]),
              _section('Chip & PIN', 'Thẻ phải đang cắm ở đầu đọc. Thao tác ghi thẻ cần PIN người thuê.', [
                if (c.chipSyncPending)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: Text('Thông tin ghi trên chip đã đổi (hồ sơ người thuê hoặc tủ bưu kiện) – cắm thẻ, bấm "Ghi lại xuống thẻ".',
                        style: TextStyle(color: Colors.orange.shade800)),
                  ),
                Wrap(spacing: 8, runSpacing: 8, children: [
                  _btn(Icons.sync, 'Ghi lại xuống thẻ', c.isRevoked ? null : _sync),
                  _btn(Icons.memory, 'Đọc chip', c.isRevoked ? null : _readChip),
                  _btn(Icons.restart_alt, 'Đặt lại PIN (mã từ app người thuê)', c.isRevoked ? null : _resetPin),
                ]),
              ]),
              if (_an)
                _section('Thông tin', 'Đang ẩn – bấm "Đọc chip", người thuê nhập PIN để xem đầy đủ', [
                  _row('Họ tên', c.holderName),
                  _row('Card UID', c.cardUid),
                  const SizedBox(height: 8),
                  FilledButton.icon(
                    onPressed: c.isRevoked ? null : _readChip,
                    icon: const Icon(Icons.lock_open),
                    label: const Text('Đọc chip + PIN để xem'),
                  ),
                ])
              else
                _section('Thông tin (đọc từ chip)', _chip!.matchesServer ? 'Khớp với dữ liệu server' : 'Không khớp server – nên "Ghi lại xuống thẻ"', [
                  if (_chipImg != null)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 8),
                      child: Row(children: [
                        ClipRRect(
                          borderRadius: BorderRadius.circular(8),
                          child: Image.memory(_chipImg!, width: 72, height: 90, fit: BoxFit.cover, gaplessPlayback: true,
                              errorBuilder: (_, _, _) => const Icon(Icons.broken_image, size: 40)),
                        ),
                        const SizedBox(width: 10),
                        const Expanded(child: Text('Ảnh lưu trong chip', style: TextStyle(color: Colors.grey))),
                      ]),
                    ),
                  _row('Họ tên', _chip!.holderName),
                  _row('Ngày sinh', _chip!.dateOfBirth),
                  _row('Số CCCD', _chip!.identityNumber),
                  _row('Số điện thoại', _chip!.phoneNumber),
                  _row('Quê quán', _chip!.hometown),
                  _row('Khu trọ', _chip!.propertyName),
                  _row('Phòng', _chip!.roomNumber),
                  _row('Tủ bưu kiện', _chip!.lockerNumbers ?? 'Chưa được giao'),
                  _row('Ngày đăng ký', _chip!.issuedDate),
                  _row('Hạn sử dụng', '${_chip!.expiryDate ?? '—'}${c.expired ? ' (hết hạn)' : ''}'),
                  _row('Số dư', CardDialogs.vnd(_chip!.balance)),
                  if (_chip!.pinTriesRemaining != null) _row('PIN còn', '${_chip!.pinTriesRemaining} lần thử'),
                  const Divider(),
                  _row('Email', _chip!.tenantEmail),
                  _row('Lần dùng cuối', CardDialogs.dateTime(c.lastSeenAt)),
                  _row('Card UID', c.cardUid),
                  _row('Phiên bản', 'thông tin v${c.infoVersion}, ảnh v${c.photoVersion}'),
                  if (!c.photoAvailable && _detail?.photoPurgedAt != null) _row('Ảnh', 'Đã hết hạn lưu trữ trên server'),
                ], trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                  IconButton(tooltip: 'Sửa thông tin', icon: const Icon(Icons.edit), onPressed: c.isRevoked ? null : _editInfo),
                  IconButton(
                    tooltip: 'Ẩn lại',
                    icon: const Icon(Icons.visibility_off),
                    onPressed: () => setState(() {
                      _chip = null;
                      _chipImg = null;
                    }),
                  ),
                ])),
              if (!_an) ...[
              RecentPreview<CardTransactionItem>(
                title: 'Giao dịch gần đây',
                icon: Icons.receipt_long,
                emptyText: 'Chưa có giao dịch',
                refreshToken: _historyToken,
                fetch: (p, s) => SmartCardAPI.transactions(_id, page: p, size: s),
                tileBuilder: (t) => CardTransactionTile(tx: t),
              ),
              RecentPreview<CardLogItem>(
                title: 'Quẹt thẻ gần đây',
                icon: Icons.history,
                emptyText: 'Chưa có lượt quẹt thẻ',
                refreshToken: _historyToken,
                fetch: (p, s) => SmartCardAPI.logs(_id, page: p, size: s),
                tileBuilder: (l) => CardLogTile(log: l),
              ),
              ],
            ],
          );
        },
      ),
    );
  }

  Widget _notice(String text) => Container(
        margin: const EdgeInsets.only(top: 12),
        padding: const EdgeInsets.all(10),
        decoration: BoxDecoration(color: Colors.orange.shade50, borderRadius: BorderRadius.circular(10)),
        child: Row(children: [
          const Icon(Icons.info_outline, color: Colors.orange),
          const SizedBox(width: 8),
          Expanded(child: Text(text)),
        ]),
      );

  // Trước: một đoạn chữ dài trên nền cam (cam lẽ ra dành cho cảnh báo). Nay: 2 dòng "ai làm gì", nền trung tính.
  Widget _whoDoesWhat() {
    Widget row(IconData icon, String who, String what) => Padding(
          padding: const EdgeInsets.symmetric(vertical: 4),
          child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Icon(icon, size: 18, color: Colors.blueGrey.shade600),
            const SizedBox(width: 10),
            Expanded(
              child: Text.rich(TextSpan(children: [
                TextSpan(text: '$who\n', style: const TextStyle(fontWeight: FontWeight.w600, color: Colors.black87)),
                TextSpan(text: what, style: TextStyle(color: Colors.grey.shade700, fontSize: 13, height: 1.35)),
              ])),
            ),
          ]),
        );
    return Container(
      margin: const EdgeInsets.only(bottom: 4),
      padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
      decoration: BoxDecoration(
        color: Colors.blueGrey.shade50,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(children: [
        row(Icons.contactless_outlined, 'Người thuê – ở máy quẹt (thẻ + PIN)',
            'Mở cổng, tủ bưu kiện, mượn / trả đồ, thanh toán'),
        row(Icons.admin_panel_settings_outlined, 'Chủ trọ – tại đây',
            'Nạp tiền (OTP người thuê), khóa / mở / thu hồi thẻ, đặt lại PIN. Xem hoặc sửa dữ liệu trên chip cần PIN người thuê.'),
      ]),
    );
  }

  Widget _btn(IconData icon, String label, VoidCallback? onTap) =>
      OutlinedButton.icon(onPressed: onTap, icon: Icon(icon, size: 18), label: Text(label));

  Widget _section(String title, String? subtitle, List<Widget> children, {Widget? trailing}) => Card(
        margin: const EdgeInsets.only(bottom: 12),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Row(children: [
              Expanded(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(title, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 15)),
                  if (subtitle != null)
                    Text(subtitle, style: TextStyle(fontSize: 12, color: Colors.grey.shade600)),
                ]),
              ),
              if (trailing != null) trailing,
            ]),
            const SizedBox(height: 10),
            ...children,
          ]),
        ),
      );

  Widget _row(String k, String? v) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 3),
        child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          SizedBox(width: 120, child: Text(k, style: TextStyle(color: Colors.grey.shade700))),
          Expanded(child: Text(v == null || v.isEmpty ? '—' : v)),
        ]),
      );
}

/// Dialog sửa thông tin – tự quản lý controller (dispose trong State.dispose).
class _EditInfoDialog extends StatefulWidget {
  final String name;
  final DateTime? dob, exp;

  const _EditInfoDialog({required this.name, this.dob, this.exp});

  @override
  State<_EditInfoDialog> createState() => _EditInfoDialogState();
}

class _EditInfoDialogState extends State<_EditInfoDialog> {
  late final _name = TextEditingController(text: widget.name);
  late DateTime? _dob = widget.dob;
  late DateTime? _exp = widget.exp;
  String? _error;

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: const Text('Sửa thông tin thẻ'),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            TextField(
              controller: _name,
              maxLength: 64,
              decoration: InputDecoration(labelText: 'Họ tên', errorText: _error, counterText: ''),
            ),
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Ngày sinh'),
              subtitle: Text(CardDialogs.date(_dob)),
              trailing: const Icon(Icons.calendar_month),
              onTap: () async {
                final p = await showDatePicker(
                    context: context, initialDate: _dob ?? DateTime(2000), firstDate: DateTime(1900), lastDate: DateTime.now());
                if (p != null && mounted) setState(() => _dob = p);
              },
            ),
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Hạn sử dụng'),
              subtitle: Text(CardDialogs.date(_exp)),
              trailing: const Icon(Icons.event),
              onTap: () async {
                final p = await showDatePicker(
                    context: context, initialDate: _exp ?? DateTime.now(), firstDate: DateTime(2000), lastDate: DateTime(2100));
                if (p != null && mounted) setState(() => _exp = p);
              },
            ),
          ]),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(
            onPressed: () {
              final n = _name.text.trim();
              if (n.isEmpty) {
                setState(() => _error = 'Nhập họ tên');
                return;
              }
              Navigator.pop(context, (name: n, dob: _dob, exp: _exp));
            },
            child: const Text('Lưu & ghi chip'),
          ),
        ],
      );
}

/// Dòng nhật ký quẹt thẻ (dùng chung chủ trọ + người thuê).
class CardLogTile extends StatelessWidget {
  final CardLogItem log;

  const CardLogTile({super.key, required this.log});

  @override
  Widget build(BuildContext context) => ListTile(
        dense: true,
        leading: Icon(log.granted ? Icons.check_circle : Icons.cancel, color: log.granted ? Colors.green : Colors.redAccent),
        title: Text(log.actionLabel),
        subtitle: Text([
          CardDialogs.dateTime(log.createdAt),
          if (log.deviceId != null) log.deviceId!,
          if (!log.granted && log.reason != null) log.reason!,
          if (log.note != null) log.note!,
        ].join(', ')),
      );
}

/// Dòng giao dịch ví (dùng chung chủ trọ + người thuê).
class CardTransactionTile extends StatelessWidget {
  final CardTransactionItem tx;

  const CardTransactionTile({super.key, required this.tx});

  @override
  Widget build(BuildContext context) => ListTile(
        dense: true,
        leading: Icon(tx.isCredit ? Icons.arrow_downward : Icons.arrow_upward, color: tx.isCredit ? Colors.green : Colors.orange),
        title: Text('${tx.isCredit ? '+' : '-'}${CardDialogs.vnd(tx.amount)}, số dư ${CardDialogs.vnd(tx.balanceAfter)}'),
        subtitle: Text('${CardDialogs.dateTime(tx.createdAt)}${tx.description == null ? '' : ' – ${tx.description}'}'),
        trailing: Icon(tx.macValid ? Icons.verified_user : Icons.gpp_bad, size: 18, color: tx.macValid ? Colors.green : Colors.red),
      );
}
