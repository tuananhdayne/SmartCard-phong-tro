// Đường dẫn: lib/Source/scr/Login/CardQuetScreen.dart

import 'package:qlpt_frontend/Source/scr/widgets/Motion.dart';
import 'package:qlpt_frontend/Source/scr/widgets/TopToast.dart';
import 'dart:async';
import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';
import 'package:qlpt_frontend/Source/api/Card_quet/Card_Quet_DTO.dart';
import 'package:qlpt_frontend/Source/api/Card_quet/Card_quetAPI.dart';

class CardQuetScreen extends StatefulWidget {
  const CardQuetScreen({super.key});

  @override
  State<CardQuetScreen> createState() => _CardQuetScreenState();
}

class _CardQuetScreenState extends State<CardQuetScreen> {
  final _moneyFmt = NumberFormat.currency(locale: 'vi_VN', symbol: 'đ');

  /// Ví trên chip tính theo ĐƠN VỊ 1.000đ (như server MayQuetService.DON_VI và CardDialogs.vnd).
  /// Trước đây kiosk hiển thị / gửi thẳng số đơn vị: số dư 100.000đ hiện "100 đ", ô "5000" trừ 5.000.000đ.
  static const int _donVi = 1000;
  String _vnd(int donViChip) => _moneyFmt.format(donViChip * _donVi);
  final TextEditingController _pinCtrl = TextEditingController();

  bool _loading = false;
  bool _obscurePin = true;
  String? _error;

  Timer? _pollTimer;
  bool _polling = false;
  int _lastTapId = 0;

  KioskScanResult? _scanned;
  KioskChipInfo? _chipInfo;
  String _verifiedPin = '';
  int _balance = 0;
  int _pollFails = 0;      // lỗi poll liên tiếp
  String? _pollError;     // hiện trên màn chờ khi poll lỗi liên tục (server tắt, thiếu KIOSK_SECRET, sai chữ ký…)

  @override
  void initState() {
    super.initState();
    _startListeningReader();
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    _pinCtrl.dispose();
    super.dispose();
  }

  /// Tự động lắng nghe tín hiệu quẹt thẻ từ đầu đọc Java Card qua Spring Boot.
  void _startListeningReader() {
    _pollTimer?.cancel();
    _pollOnce();
    _pollTimer = Timer.periodic(const Duration(milliseconds: 1200), (_) => _pollOnce());
  }

  Future<void> _pollOnce() async {
    if (_polling || _scanned != null || !mounted) return;
    _polling = true;
    try {
      final res = await CardQuetAPI.poll(afterTapId: _lastTapId);
      if (!mounted) return;
      if (_pollFails > 0 || _pollError != null) {
        setState(() {
          _pollFails = 0;
          _pollError = null;
        });
      }

      if (res.hasTap && res.card != null) {
        _lastTapId = res.tapId;
        _pollTimer?.cancel();
        HapticFeedback.mediumImpact();
        setState(() {
          _scanned = res.card;
          _chipInfo = null;
          _verifiedPin = '';
          _error = null;
          _pinCtrl.clear();
        });
      }
    } catch (e) {
      // 1–2 lần lỗi: bỏ qua (mạng chập chờn). Lỗi liên tục: báo trên màn chờ thay vì đứng chờ im lặng mãi.
      _pollFails++;
      if (_pollFails >= 3 && mounted) {
        // Lỗi mạng (server tắt, sai IP) => câu dễ hiểu; lỗi từ server (sai chữ ký, thiếu khóa…) giữ nguyên lý do
        final raw = e.toString();
        final mang = e is TimeoutException || raw.contains('SocketException') || raw.contains('ClientException') ||
            raw.contains('Connection refused') || raw.contains('Connection closed');
        setState(() => _pollError = mang
            ? 'Kiểm tra máy chủ đã bật và điện thoại cùng mạng với máy chủ.'
            : raw.replaceAll('Exception: ', ''));
      }
    } finally {
      _polling = false;
    }
  }

  void _toast(String msg, {bool error = false}) {
    if (!mounted) return;
    TopToast.show(context, msg, error ? Colors.red.shade700 : Colors.green.shade700);
  }

  /// Xác thực PIN & đọc dữ liệu giải mã AES trên chip.
  Future<void> _onVerifyPin() async {
    final pin = _pinCtrl.text.trim();
    if (pin.length < 4 || pin.length > 8) {
      setState(() => _error = 'Mã PIN phải gồm 4 đến 8 chữ số');
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final info = await CardQuetAPI.readChip(_scanned!.cardUid, pin);
      if (!mounted) return;
      setState(() {
        _verifiedPin = pin;
        _chipInfo = info;
        _balance = info.balance;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString().replaceFirst('Exception: ', ''));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  /// Xác thực RSA mở cổng / tủ đồ / mượn trả vật dụng.
  Future<void> _onDoorAction(String action, String title, {bool askNote = false}) async {
    String? note;
    if (askNote) {
      note = await _askTextDialog(title, 'Nhập tên / mã vật dụng (VD: Máy khoan #02)');
      if (note == null) return;
    }

    setState(() => _loading = true);
    try {
      final res = await CardQuetAPI.access(
        cardUid: _scanned!.cardUid,
        pin: _verifiedPin,
        action: action,
        note: note,
      );
      if (mounted) ResultFlash.show(context, ok: res.granted, message: res.message); // thấy được từ xa
    } catch (e) {
      // Server từ chối (vd. chưa được giao tủ) cũng là kết quả "không mở" -> cùng kiểu ✗ giữa màn, không phải snackbar đáy
      if (mounted) ResultFlash.show(context, ok: false, message: e.toString().replaceFirst('Exception: ', ''));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  /// Thanh toán dịch vụ bằng ví trên thẻ (OTP + PIN + MAC).
  Future<void> _onOpenPaymentDialog() async {
    final amountCtrl = TextEditingController(text: '5000');
    final descCtrl = TextEditingController(text: 'Thanh toán giặt sấy');

    String? amountError;
    // Kiểm tra ngay trong hộp thoại: sai thì báo dưới ô số tiền, hộp thoại không đóng (trước: đóng rồi mới báo lỗi)
    int? checkAmount() {
      final v = int.tryParse(amountCtrl.text.replaceAll(RegExp(r'[^0-9]'), '')) ?? 0;
      if (v <= 0 || v % _donVi != 0) {
        amountError = 'Số tiền phải là số dương, tròn nghìn (ví dụ 5000)';
        return null;
      }
      if (v ~/ _donVi > _balance) {
        amountError = 'Số dư không đủ (còn ${_vnd(_balance)})';
        return null;
      }
      amountError = null;
      return v;
    }

    final vnd = await showDialog<int>(
      context: context,
      builder: (ctx) => StatefulBuilder(builder: (ctx, setD) => AlertDialog(
        title: const Text('Thanh toán bằng ví trên thẻ'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text('Số dư hiện tại: ${_vnd(_balance)}',
                style: TextStyle(fontWeight: FontWeight.bold, color: _balance > 0 ? Colors.green : Colors.orange.shade800)),
            const SizedBox(height: 12),
            TextField(
              controller: amountCtrl,
              keyboardType: TextInputType.number,
              onChanged: (_) { if (amountError != null) setD(() => amountError = null); },
              decoration: InputDecoration(
                labelText: 'Số tiền cần thanh toán (đồng)',
                helperText: 'Tròn nghìn, ví dụ 5000',
                errorText: amountError,
                border: const OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 6,
              children: [2000, 5000, 10000, 20000].map((v) {
                return ActionChip(
                  label: Text(_moneyFmt.format(v)),
                  onPressed: () => setD(() { amountCtrl.text = v.toString(); amountError = null; }),
                );
              }).toList(),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: descCtrl,
              decoration: const InputDecoration(
                labelText: 'Nội dung dịch vụ',
                border: OutlineInputBorder(),
              ),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Hủy')),
          ElevatedButton(
            onPressed: () {
              final v = checkAmount();
              if (v == null) { setD(() {}); return; }
              Navigator.pop(ctx, v);
            },
            child: const Text('Gửi mã OTP'),
          ),
        ],
      )),
    );

    if (vnd == null || !mounted) return;
    final amount = vnd ~/ _donVi; // gửi server theo đơn vị chip

    setState(() => _loading = true);
    WalletOtpTicket ticket;
    try {
      ticket = await CardQuetAPI.requestWalletOtp(cardUid: _scanned!.cardUid, amount: amount);
    } catch (e) {
      if (mounted) {
        setState(() => _loading = false);
        _toast(e.toString().replaceFirst('Exception: ', ''), error: true);
      }
      return;
    }
    if (mounted) setState(() => _loading = false);

    final otpCtrl = TextEditingController();
    final payOk = await showDialog<bool>(
      context: context,
      barrierDismissible: false,
      builder: (ctx) => AlertDialog(
        title: const Text('Nhập mã OTP'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(ticket.message ?? 'Mã 6 số đã gửi về app người thuê.',
                style: const TextStyle(fontSize: 13)),
            const SizedBox(height: 12),
            TextField(
              controller: otpCtrl,
              autofocus: true, // trước không tự focus: người dùng gõ mã mà không vào ô nào
              keyboardType: TextInputType.number,
              maxLength: 6,
              textAlign: TextAlign.center,
              style: const TextStyle(fontSize: 24, fontWeight: FontWeight.bold, letterSpacing: 6),
              decoration: const InputDecoration(
                hintText: '000000',
                counterText: '',
                border: OutlineInputBorder(),
              ),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          ElevatedButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Xác nhận thanh toán'),
          ),
        ],
      ),
    );

    if (payOk != true || !mounted) return;
    if (!RegExp(r'^\d{6}$').hasMatch(otpCtrl.text.trim())) {
      _toast('Mã OTP gồm 6 chữ số – bấm thanh toán lại để nhận mã mới', error: true);
      return;
    }
    setState(() => _loading = true);
    try {
      final result = await CardQuetAPI.executeWallet(
        cardUid: _scanned!.cardUid,
        amount: amount,
        requestId: ticket.requestId,
        otp: otpCtrl.text.trim(),
        pin: _verifiedPin,
        description: descCtrl.text.trim(),
      );
      if (!mounted) return;
      setState(() => _balance = result.balance);
      ResultFlash.show(
        context,
        ok: result.macValid,
        message: result.macValid
            ? 'Đã thanh toán – số dư còn ${_vnd(result.balance)}'
            : 'Chữ ký biên lai từ chip không hợp lệ',
      );
    } catch (e) {
      _toast(e.toString().replaceFirst('Exception: ', ''), error: true);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<String?> _askTextDialog(String title, String hint) async {
    final ctrl = TextEditingController();
    return showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: TextField(
          controller: ctrl,
          decoration: InputDecoration(hintText: hint, border: const OutlineInputBorder()),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Hủy')),
          ElevatedButton(onPressed: () => Navigator.pop(ctx, ctrl.text), child: const Text('Xác nhận')),
        ],
      ),
    );
  }

  void _resetSession() {
    setState(() {
      _scanned = null;
      _chipInfo = null;
      _verifiedPin = '';
      _balance = 0;
      _error = null;
      _pinCtrl.clear();
    });
    _startListeningReader();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0F172A),
      appBar: AppBar(
        backgroundColor: const Color(0xFF1E293B),
        foregroundColor: Colors.white,
        title: const Text('Trạm quẹt thẻ'),
        actions: [
          if (_scanned != null)
            TextButton.icon(
              onPressed: _resetSession,
              icon: const Icon(Icons.eject, color: Colors.orangeAccent),
              label: const Text('Rút thẻ', style: TextStyle(color: Colors.orangeAccent, fontWeight: FontWeight.w600)),
            ),
        ],
      ),
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 480),
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(20),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_error != null)
                  Container(
                    margin: const EdgeInsets.only(bottom: 16),
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: Colors.red.withOpacity(0.15),
                      border: Border.all(color: Colors.redAccent),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Row(
                      children: [
                        const Icon(Icons.error_outline, color: Colors.redAccent),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Text(_error!, style: const TextStyle(color: Colors.redAccent)),
                        ),
                      ],
                    ),
                  ),
                // Chuyển bước mượt (chờ thẻ → PIN → đã xác thực) để người dùng thấy màn đã đổi.
                StepSwitcher(
                  child: _scanned == null
                      ? KeyedSubtree(key: const ValueKey('wait'), child: _buildWaitingReaderStep())
                      : _chipInfo == null
                          ? KeyedSubtree(key: const ValueKey('pin'), child: _buildPinInputStep())
                          : KeyedSubtree(key: const ValueKey('ok'), child: _buildVerifiedDashboard()),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  // Màn hình 1: Tự động lắng nghe đầu đọc Java Card
  Widget _buildWaitingReaderStep() {
    return Card(
      color: const Color(0xFF1E293B),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(
          children: [
            Container(
              padding: const EdgeInsets.all(22),
              decoration: BoxDecoration(
                color: Colors.green.withOpacity(0.15),
                shape: BoxShape.circle,
              ),
              child: const Icon(Icons.contactless_rounded, size: 80, color: Colors.greenAccent),
            ),
            const SizedBox(height: 20),
            const Text(
              'Đang chờ quẹt thẻ…',
              style: TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 10),
            const Text(
              'Đặt thẻ lên đầu đọc, hoặc bấm "QUÉT\u00A0THẺ" trên phần mềm đầu đọc Java Card.\nThông tin thẻ sẽ tự hiện ngay khi quẹt.',
              textAlign: TextAlign.center,
              style: TextStyle(color: Colors.white70, fontSize: 13, height: 1.5),
            ),
            const SizedBox(height: 24),
            const SizedBox(
              width: 28,
              height: 28,
              child: CircularProgressIndicator(color: Colors.greenAccent, strokeWidth: 2.5),
            ),
            if (_pollError != null) ...[
              const SizedBox(height: 20),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: Colors.red.withOpacity(0.15),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Text(
                  'Không kết nối được máy chủ trạm quẹt – đang thử lại…\n$_pollError',
                  textAlign: TextAlign.center,
                  style: const TextStyle(color: Colors.redAccent, fontSize: 13, height: 1.4),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }

  // Màn hình 2: Nhập mã PIN xác nhận với Spring Boot
  Widget _buildPinInputStep() {
    final s = _scanned!;
    return Card(
      color: const Color(0xFF1E293B),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
              decoration: BoxDecoration(
                color: s.usable ? Colors.green.withOpacity(0.2) : Colors.red.withOpacity(0.2),
                borderRadius: BorderRadius.circular(20),
              ),
              child: Text(
                'Đã nhận thẻ – UID ${s.cardUid}',
                style: TextStyle(
                  color: s.usable ? Colors.greenAccent : Colors.redAccent,
                  fontWeight: FontWeight.bold,
                  fontSize: 12,
                ),
              ),
            ),
            const SizedBox(height: 12),
            Text(
              s.holderName ?? 'Cư dân',
              style: const TextStyle(color: Colors.white, fontSize: 20, fontWeight: FontWeight.bold),
            ),
            Text(
              'Phòng ${s.roomNumber ?? '---'}',
              style: const TextStyle(color: Colors.white70, fontSize: 14),
            ),
            if (!s.usable && s.denyReason != null) ...[
              const SizedBox(height: 12),
              Text(
                '⚠️ ${s.denyReason}',
                textAlign: TextAlign.center,
                style: const TextStyle(color: Colors.orangeAccent, fontWeight: FontWeight.bold),
              ),
            ],
            const SizedBox(height: 20),
            if (s.isUnregistered)
              SizedBox(
                width: double.infinity,
                height: 48,
                child: OutlinedButton(
                  style: OutlinedButton.styleFrom(
                    foregroundColor: Colors.orangeAccent,
                    side: const BorderSide(color: Colors.orangeAccent),
                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                  ),
                  onPressed: _resetSession,
                  child: const Text('Chờ thẻ khác', style: TextStyle(fontWeight: FontWeight.bold)),
                ),
              )
            else ...[
              TextField(
                controller: _pinCtrl,
                autofocus: true,
                obscureText: _obscurePin,
                keyboardType: TextInputType.number,
                maxLength: 8,
                textAlign: TextAlign.center,
                style: const TextStyle(color: Colors.white, fontSize: 24, letterSpacing: 8),
                decoration: InputDecoration(
                  hintText: 'Nhập PIN thẻ',
                  hintStyle: const TextStyle(color: Colors.white38, fontSize: 15, letterSpacing: 2),
                  counterText: '',
                  filled: true,
                  fillColor: const Color(0xFF0F172A),
                  suffixIcon: IconButton(
                    icon: Icon(_obscurePin ? Icons.visibility_off : Icons.visibility, color: Colors.white54),
                    onPressed: () => setState(() => _obscurePin = !_obscurePin),
                  ),
                  border: OutlineInputBorder(borderRadius: BorderRadius.circular(14)),
                ),
                onSubmitted: (_) => _onVerifyPin(),
              ),
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                height: 50,
                child: ElevatedButton(
                  style: ElevatedButton.styleFrom(
                    backgroundColor: Colors.green,
                    foregroundColor: Colors.white,
                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                  ),
                  onPressed: _loading ? null : _onVerifyPin,
                  child: _loading
                      ? const SizedBox(
                    width: 22,
                    height: 22,
                    child: CircularProgressIndicator(color: Colors.white, strokeWidth: 2.5),
                  )
                      : const Text(
                    'Xác nhận PIN',
                    style: TextStyle(fontSize: 14, fontWeight: FontWeight.bold),
                  ),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }

  /// "2027-12-10" -> "10/12/2027" (cùng kiểu với bảng dữ liệu chip bên dưới).
  static String _ngayVN(String? iso) {
    if (iso == null || iso.isEmpty) return '---';
    final m = RegExp(r'^(\d{4})-(\d{2})-(\d{2})').firstMatch(iso);
    return m == null ? iso : '${m[3]}/${m[2]}/${m[1]}';
  }

  // Màn hình 3: Hiển thị thông tin giải mã từ chip + Bảng điều khiển thao tác
  Widget _buildVerifiedDashboard() {
    final info = _chipInfo!;
    final Uint8List? photo = info.photoBytes;
    final parts = info.chipInfoParts;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(20),
          decoration: BoxDecoration(
            gradient: const LinearGradient(
              colors: [Color(0xFF1D4ED8), Color(0xFF0F172A)],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: Colors.greenAccent, width: 1.5),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  ClipRRect(
                    borderRadius: BorderRadius.circular(12),
                    child: Container(
                      width: 72,
                      height: 88,
                      color: Colors.white12,
                      child: photo != null
                          ? Image.memory(photo, fit: BoxFit.cover)
                          : const Icon(Icons.person, size: 42, color: Colors.white54),
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text(
                          'Đã xác thực chip',
                          style: TextStyle(color: Colors.greenAccent, fontSize: 11, fontWeight: FontWeight.bold),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          info.holderName ?? '---',
                          style: const TextStyle(color: Colors.white, fontSize: 19, fontWeight: FontWeight.bold),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          'Phòng ${info.roomNumber ?? '---'}',
                          style: const TextStyle(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600),
                        ),
                        const SizedBox(height: 2),
                        FittedBox(
                          fit: BoxFit.scaleDown,
                          alignment: Alignment.centerLeft,
                          child: Text(
                            'UID ${info.cardUid}',
                            style: const TextStyle(color: Colors.white60, fontSize: 12, fontFamily: 'monospace'),
                          ),
                        ),
                        Text(
                          'Hạn thẻ: ${_ngayVN(info.expiryDate)}',
                          style: const TextStyle(color: Colors.white70, fontSize: 12),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              if (parts.isNotEmpty) ...[
                const Divider(color: Colors.white24, height: 22),
                const Text('Dữ liệu giải mã AES trên chip:',
                    style: TextStyle(color: Colors.white60, fontSize: 11)),
                const SizedBox(height: 6),
                // Trước: nối mọi trường bằng "•" không nhãn (khó biết số nào là CCCD, SĐT, ngày nào là hạn thẻ)
                // và thừa "•" ở cuối khi trường tủ rỗng. Nay: bảng nhãn – giá trị, bỏ trường rỗng.
                for (var i = 0; i < parts.length; i++)
                  if (parts[i].isNotEmpty)
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 3),
                      child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                        SizedBox(
                          width: 104,
                          child: Text(i < KioskChipInfo.chipFieldLabels.length ? KioskChipInfo.chipFieldLabels[i] : 'Khác',
                              style: const TextStyle(color: Colors.white60, fontSize: 13)),
                        ),
                        Expanded(
                          child: Text(parts[i],
                              style: const TextStyle(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600)),
                        ),
                      ]),
                    ),
              ],
              const Divider(color: Colors.white24, height: 22),
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  const Text('Số dư ví trên chip:', style: TextStyle(color: Colors.white70)),
                  Text(
                    _vnd(_balance),
                    style: const TextStyle(
                      color: Colors.amberAccent,
                      fontSize: 20,
                      fontWeight: FontWeight.bold,
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 18),
        const Text('Ra vào và tiện ích (xác thực RSA)',
            style: TextStyle(color: Colors.white54, fontSize: 13, fontWeight: FontWeight.w600)),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(
              child: _actionButton(
                icon: Icons.login,
                label: 'Vào cổng',
                color: _kGate,
                onTap: () => _onDoorAction('DOOR_IN', 'Vào cổng'),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: _actionButton(
                icon: Icons.logout,
                label: 'Ra cổng',
                color: _kGate,
                onTap: () => _onDoorAction('DOOR_OUT', 'Ra cổng'),
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
        _actionButton(
          icon: Icons.inventory_2_outlined,
          label: 'Mở tủ nhận bưu kiện',
          color: _kUtility,
          onTap: () => _onDoorAction('LOCKER_OPEN', 'Mở tủ bưu kiện'),
        ),
        const SizedBox(height: 10),
        Row(
          children: [
            Expanded(
              child: _actionButton(
                icon: Icons.handyman_outlined,
                label: 'Mượn đồ',
                color: _kUtility,
                onTap: () => _onDoorAction('ITEM_BORROW', 'Mượn vật dụng', askNote: true),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: _actionButton(
                icon: Icons.assignment_return_outlined,
                label: 'Trả đồ',
                color: _kUtility,
                onTap: () => _onDoorAction('ITEM_RETURN', 'Trả vật dụng', askNote: true),
              ),
            ),
          ],
        ),
        const SizedBox(height: 18),
        const Text('Thanh toán (OTP, PIN, RSA)',
            style: TextStyle(color: Colors.white54, fontSize: 13, fontWeight: FontWeight.w600)),
        const SizedBox(height: 8),
        _actionButton(
          icon: Icons.payments_outlined,
          label: 'Thanh toán dịch vụ khu trọ',
          color: Colors.orange.shade700,
          primary: true,
          onTap: _onOpenPaymentDialog,
        ),
      ],
    );
  }

  // Trước: 6 nút 6 màu đặc (teal, xám, chàm, tím, tím hồng, cam) → rối mắt.
  // Nay: nút thường = nền tối, chỉ icon mang màu nhóm (cổng: xanh lá, tủ/đồ: xanh dương);
  // chỉ nút thanh toán là nút đặc nổi bật.
  static const _kGate = Color(0xFF34D399);
  static const _kUtility = Color(0xFF60A5FA);

  Widget _actionButton({
    required IconData icon,
    required String label,
    required Color color,
    required VoidCallback onTap,
    bool primary = false,
  }) {
    return SizedBox(
      height: 52,
      child: ElevatedButton.icon(
        style: ElevatedButton.styleFrom(
          elevation: 0,
          backgroundColor: primary ? color : const Color(0xFF1E293B),
          foregroundColor: Colors.white,
          disabledBackgroundColor: const Color(0xFF1E293B),
          side: primary ? null : const BorderSide(color: Colors.white12),
          padding: const EdgeInsets.symmetric(horizontal: 12),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        ),
        onPressed: _loading ? null : onTap,
        icon: Icon(icon, size: 22, color: primary ? Colors.white : color),
        label: Text(label,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(fontWeight: primary ? FontWeight.bold : FontWeight.w600, fontSize: 15)),
      ),
    );
  }
}