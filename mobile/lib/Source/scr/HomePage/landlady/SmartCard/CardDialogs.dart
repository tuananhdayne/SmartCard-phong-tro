// Đường dẫn: lib/Source/scr/HomePage/landlady/SmartCard/CardDialogs.dart
//
// Dialog dùng chung cho thao tác thẻ (nhập PIN, số tiền, mã OTP, thông báo kết quả).
// Mỗi dialog là StatefulWidget tự giữ TextEditingController và dispose trong State.dispose()
// (không dispose bằng whenComplete -> tránh lỗi "controller used after being disposed" khi dialog đang đóng).

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

class CardDialogs {
  static String date(DateTime? d) =>
      d == null ? '—' : '${d.day.toString().padLeft(2, '0')}/${d.month.toString().padLeft(2, '0')}/${d.year}';

  static String dateTime(DateTime? d) => d == null
      ? '—'
      : '${date(d)} ${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}';

  /// 12500 -> "12.500"
  static String money(int? v) {
    if (v == null) return '—';
    final s = v.abs().toString();
    final b = StringBuffer(v < 0 ? '-' : '');
    for (var i = 0; i < s.length; i++) {
      if (i > 0 && (s.length - i) % 3 == 0) b.write('.');
      b.write(s[i]);
    }
    return b.toString();
  }

  /// Số tiền trên chip (đơn vị 1.000đ) -> "1.500.000đ".
  static String vnd(int? donViChip) => donViChip == null ? '—' : '${money(donViChip * 1000)}đ';

  /// Số dư thẻ: nằm trong chip => chỉ hiện khi thẻ đang cắm trong cây.
  static String balance(int? donViChip, bool inReader) =>
      inReader && donViChip != null ? vnd(donViChip) : 'Cắm thẻ để xem'; // ngắn: nằm cạnh số thẻ trên hình tấm thẻ

  static Color statusColor(String status) => switch (status) {
        'ACTIVE' => Colors.green,
        'LOCKED' => Colors.orange,
        _ => Colors.grey,
      };

  static String statusLabel(String status) => switch (status) {
        'ACTIVE' => 'Hoạt động',
        'LOCKED' => 'Đang khóa',
        'REVOKED' => 'Đã thu hồi',
        _ => status,
      };

  /// Nhập PIN 4-8 số. Trả null nếu hủy.
  static Future<String?> askPin(BuildContext context, {String title = 'Nhập mã PIN của thẻ', String? message}) =>
      showDialog<String>(context: context, builder: (_) => _PinDialog(title: title, message: message));

  /// Nhập số tiền (1 - 30.000 theo giới hạn ví trên chip) + ghi chú.
  static Future<({int amount, String? note})?> askAmount(BuildContext context, {required String title}) =>
      showDialog<({int amount, String? note})>(context: context, builder: (_) => _AmountDialog(title: title));

  /// Nhập mã OTP 6 số người thuê nhận trên điện thoại (+ PIN nếu thanh toán). Có đếm ngược hết hạn.
  static Future<({String otp, String? pin})?> askOtp(
    BuildContext context, {
    required String title,
    required String message,
    required int expiresInSeconds,
    bool needPin = false,
  }) =>
      showDialog<({String otp, String? pin})>(
        context: context,
        barrierDismissible: false,
        builder: (_) => _OtpDialog(title: title, message: message, expiresInSeconds: expiresInSeconds, needPin: needPin),
      );

  /// Hiện PIN ngẫu nhiên đúng 1 lần (server không lưu PIN, đóng hộp thoại là không xem lại được).
  static Future<void> showPinOnce(BuildContext context, String pin, {required String title, String? holder}) =>
      showDialog<void>(
        context: context,
        barrierDismissible: false,
        builder: (ctx) => AlertDialog(
          title: Text(title),
          content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(holder == null ? 'PIN của thẻ:' : 'PIN thẻ của $holder:'),
            const SizedBox(height: 8),
            Center(
              child: SelectableText(pin,
                  key: const ValueKey('initial-pin'),
                  style: const TextStyle(fontSize: 34, fontWeight: FontWeight.bold, letterSpacing: 6, fontFamily: 'monospace')),
            ),
            const SizedBox(height: 8),
            const Text('• PIN chỉ hiện 1 lần – server KHÔNG lưu PIN (chỉ lưu bản băm để xác minh khi quên PIN).\n'
                '• Đưa trực tiếp cho người thuê và nhắc họ đổi sang PIN riêng ở máy quẹt.\n'
                '• Người thuê nên giữ PIN này: quên PIN thì tự đặt lại bằng PIN ban đầu + CCCD + ngày sinh.',
                style: TextStyle(fontSize: 12, color: Colors.grey)),
          ]),
          actions: [FilledButton(onPressed: () => Navigator.pop(ctx), child: const Text('Đã đưa PIN cho người thuê'))],
        ),
      );

  static Future<bool> confirm(BuildContext context, String title, String message) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: Text(message),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Đồng ý')),
        ],
      ),
    );
    return ok == true;
  }

  static void toast(BuildContext context, String message, {bool error = false}) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(
        content: Text(message),
        backgroundColor: error ? Colors.redAccent : Colors.green.shade600,
        behavior: SnackBarBehavior.floating,
      ));
  }
}

/// Trường nhập số (PIN / OTP / tiền) dùng chung.
class _DigitsField extends StatelessWidget {
  final TextEditingController controller;
  final String label;
  final IconData icon;
  final int maxLength;
  final bool obscure;
  final bool autofocus;
  final String? errorText;
  final VoidCallback? onSubmitted;

  const _DigitsField({
    required this.controller,
    required this.label,
    required this.icon,
    required this.maxLength,
    this.obscure = false,
    this.autofocus = false,
    this.errorText,
    this.onSubmitted,
  });

  @override
  Widget build(BuildContext context) => TextField(
        controller: controller,
        autofocus: autofocus,
        obscureText: obscure,
        keyboardType: TextInputType.number,
        maxLength: maxLength,
        inputFormatters: [FilteringTextInputFormatter.digitsOnly],
        onSubmitted: onSubmitted == null ? null : (_) => onSubmitted!(),
        decoration: InputDecoration(labelText: label, prefixIcon: Icon(icon), errorText: errorText, counterText: ''),
      );
}

class _PinDialog extends StatefulWidget {
  final String title;
  final String? message;

  const _PinDialog({required this.title, this.message});

  @override
  State<_PinDialog> createState() => _PinDialogState();
}

class _PinDialogState extends State<_PinDialog> {
  final _ctrl = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  void _submit() {
    if (_ctrl.text.length < 4) {
      setState(() => _error = 'PIN gồm 4 - 8 chữ số');
      return;
    }
    Navigator.pop(context, _ctrl.text);
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text(widget.title),
        content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          if (widget.message != null) Padding(padding: const EdgeInsets.only(bottom: 8), child: Text(widget.message!)),
          _DigitsField(
            controller: _ctrl,
            label: 'Mã PIN (4 - 8 số)',
            icon: Icons.pin,
            maxLength: 8,
            obscure: true,
            autofocus: true,
            errorText: _error,
            onSubmitted: _submit,
          ),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(onPressed: _submit, child: const Text('Xác nhận')),
        ],
      );
}

class _AmountDialog extends StatefulWidget {
  final String title;

  const _AmountDialog({required this.title});

  @override
  State<_AmountDialog> createState() => _AmountDialogState();
}

class _AmountDialogState extends State<_AmountDialog> {
  final _amount = TextEditingController();
  final _note = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _amount.dispose();
    _note.dispose();
    super.dispose();
  }

  /// Nhập VND (tự chèn dấu chấm: 100.100.000). Chip lưu theo đơn vị 1.000đ => phải chia hết cho 1.000.
  void _submit() {
    final vnd = int.tryParse(_amount.text.replaceAll('.', '')) ?? 0;
    if (vnd < 1000 || vnd > 30000000) {
      setState(() => _error = 'Số tiền từ 1.000đ đến 30.000.000đ');
      return;
    }
    if (vnd % 1000 != 0) {
      setState(() => _error = 'Số tiền phải tròn nghìn (VD 150.000)');
      return;
    }
    final note = _note.text.trim();
    Navigator.pop(context, (amount: vnd ~/ 1000, note: note.isEmpty ? null : note));
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text(widget.title),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            TextField(
              controller: _amount,
              autofocus: true,
              keyboardType: TextInputType.number,
              inputFormatters: [FilteringTextInputFormatter.digitsOnly, _ThousandsFormatter()],
              onChanged: (_) => setState(() {}),
              decoration: InputDecoration(
                labelText: 'Số tiền nạp (VND)',
                hintText: 'VD 500.000',
                prefixIcon: const Icon(Icons.payments),
                suffixText: 'đ',
                errorText: _error,
                helperText: 'Tối đa 30.000.000đ, tròn nghìn',
              ),
            ),
            TextField(
              controller: _note,
              maxLength: 200,
              decoration: const InputDecoration(labelText: 'Ghi chú (không bắt buộc)', prefixIcon: Icon(Icons.notes), counterText: ''),
            ),
            const SizedBox(height: 8),
            const Text('Bước tiếp theo: hệ thống gửi mã xác nhận tới điện thoại người thuê.',
                style: TextStyle(fontSize: 12, color: Colors.grey)),
          ]),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(onPressed: _submit, child: const Text('Gửi mã OTP')),
        ],
      );
}

/// Chèn dấu chấm hàng nghìn khi gõ: 100100000 -> 100.100.000 (giới hạn 8 chữ số).
class _ThousandsFormatter extends TextInputFormatter {
  @override
  TextEditingValue formatEditUpdate(TextEditingValue oldValue, TextEditingValue newValue) {
    var digits = newValue.text.replaceAll('.', '');
    if (digits.length > 8) return oldValue;
    digits = digits.replaceFirst(RegExp(r'^0+(?=\d)'), '');
    final s = digits.isEmpty ? '' : CardDialogs.money(int.parse(digits));
    return TextEditingValue(text: s, selection: TextSelection.collapsed(offset: s.length));
  }
}

class _OtpDialog extends StatefulWidget {
  final String title;
  final String message;
  final int expiresInSeconds;
  final bool needPin;

  const _OtpDialog({required this.title, required this.message, required this.expiresInSeconds, required this.needPin});

  @override
  State<_OtpDialog> createState() => _OtpDialogState();
}

class _OtpDialogState extends State<_OtpDialog> {
  final _otp = TextEditingController();
  final _pin = TextEditingController();
  late final DateTime _expiresAt; // gán ngay trong initState (không để lazy -> mốc hết hạn không bị trễ)
  Timer? _timer;
  int _left = 0;
  String? _otpError, _pinError;

  @override
  void initState() {
    super.initState();
    _expiresAt = DateTime.now().add(Duration(seconds: widget.expiresInSeconds));
    _left = widget.expiresInSeconds;
    _timer = Timer.periodic(const Duration(seconds: 1), (_) {
      final left = _expiresAt.difference(DateTime.now()).inSeconds;
      if (!mounted) return;
      setState(() => _left = left < 0 ? 0 : left);
      if (left <= 0) _timer?.cancel();
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _otp.dispose();
    _pin.dispose();
    super.dispose();
  }

  void _submit() {
    final otpOk = RegExp(r'^\d{6}$').hasMatch(_otp.text);
    final pinOk = !widget.needPin || _pin.text.length >= 4;
    setState(() {
      _otpError = otpOk ? null : 'Mã OTP gồm 6 chữ số';
      _pinError = pinOk ? null : 'PIN gồm 4 - 8 chữ số';
    });
    if (!otpOk || !pinOk) return;
    Navigator.pop(context, (otp: _otp.text, pin: widget.needPin ? _pin.text : null));
  }

  @override
  Widget build(BuildContext context) {
    final expired = _left <= 0;
    final mm = (_left ~/ 60).toString();
    final ss = (_left % 60).toString().padLeft(2, '0');
    return AlertDialog(
      title: Text(widget.title),
      content: SingleChildScrollView(
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(widget.message),
          const SizedBox(height: 8),
          Row(children: [
            Icon(Icons.timer_outlined, size: 18, color: expired ? Colors.red : Colors.grey),
            const SizedBox(width: 4),
            Text(expired ? 'Mã đã hết hạn – đóng và gửi lại' : 'Hết hạn sau $mm:$ss',
                style: TextStyle(color: expired ? Colors.red : Colors.grey.shade700)),
          ]),
          _DigitsField(
            controller: _otp,
            label: 'Mã OTP (6 số)',
            icon: Icons.sms_outlined,
            maxLength: 6,
            autofocus: true,
            errorText: _otpError,
            onSubmitted: widget.needPin ? null : _submit,
          ),
          if (widget.needPin)
            _DigitsField(
              controller: _pin,
              label: 'PIN của thẻ',
              icon: Icons.pin,
              maxLength: 8,
              obscure: true,
              errorText: _pinError,
              onSubmitted: _submit,
            ),
        ]),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
        FilledButton(onPressed: expired ? null : _submit, child: const Text('Xác nhận')),
      ],
    );
  }
}
