import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:image_picker/image_picker.dart';
import 'package:intl/intl.dart';

import '../../api/Register/Register_API.dart';
import '../../api/Register/Register_DTO.dart';
import '../HomePage/landlady/Tab/TabUser/TinhThanh.dart';

/// Người thuê tự đăng ký tài khoản (POST /api/auth/register). Ảnh chân dung bắt buộc – được ghi lên thẻ khi cấp.
/// Quy tắc kiểm tra khớp RegisterDTO ở backend để báo lỗi ngay trên form.
class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final _formKey = GlobalKey<FormState>();
  final _name = TextEditingController();
  final _phone = TextEditingController();
  final _cccd = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _confirm = TextEditingController();
  final _dobFmt = DateFormat('dd/MM/yyyy');

  DateTime? _dob;
  String? _hometown;
  Uint8List? _photo;
  bool _loading = false;
  bool _hidePassword = true;
  bool _triedSubmit = false;

  @override
  void dispose() {
    for (final c in [_name, _phone, _cccd, _email, _password, _confirm]) {
      c.dispose();
    }
    super.dispose();
  }

  InputDecoration _deco(String label, IconData icon, {Widget? suffix}) => InputDecoration(
        labelText: label,
        prefixIcon: Icon(icon, color: Colors.blueAccent),
        suffixIcon: suffix,
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
      );

  Future<void> _pickPhoto(ImageSource src) async {
    final x = await ImagePicker().pickImage(source: src, maxWidth: 800, maxHeight: 800, imageQuality: 85);
    if (x == null) return;
    final bytes = await x.readAsBytes();
    if (!mounted) return;
    setState(() => _photo = bytes);
  }

  Future<void> _pickDob() async {
    final now = DateTime.now();
    final d = await showDatePicker(
      context: context,
      initialDate: _dob ?? DateTime(now.year - 20, 1, 1),
      firstDate: DateTime(1900),
      lastDate: now.subtract(const Duration(days: 1)),
      helpText: 'Chọn ngày sinh',
    );
    if (d != null && mounted) setState(() => _dob = d);
  }

  Future<void> _submit() async {
    setState(() => _triedSubmit = true);
    final formOk = _formKey.currentState!.validate();
    if (!formOk || _photo == null || _dob == null || _hometown == null) {
      _snack('Vui lòng điền đủ thông tin, chọn ảnh chân dung, ngày sinh và quê quán', Colors.orange);
      return;
    }
    setState(() => _loading = true);
    try {
      final msg = await RegisterAPI.registerUser(RegisterRequest(
        email: _email.text.trim(),
        password: _password.text,
        fullName: _name.text.trim(),
        phoneNumber: _phone.text.trim(),
        identityNumber: _cccd.text.trim(),
        dateOfBirth: DateFormat('yyyy-MM-dd').format(_dob!),
        hometown: _hometown!,
        photoBase64: base64Encode(_photo!),
      ));
      if (!mounted) return;
      _snack(msg.isNotEmpty ? msg : 'Đăng ký thành công! Hãy đăng nhập.', Colors.green);
      Navigator.of(context).pop(_email.text.trim()); // màn đăng nhập điền sẵn email
    } catch (e) {
      if (!mounted) return;
      _snack(e.toString().replaceAll('Exception: ', ''), Colors.redAccent);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  void _snack(String text, Color color) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(text), backgroundColor: color));
  }

  // ---------- Kiểm tra (khớp RegisterDTO) ----------
  String? _vName(String? v) {
    final s = v?.trim() ?? '';
    if (s.isEmpty) return 'Vui lòng nhập họ tên';
    if (s.length > 100) return 'Họ tên tối đa 100 ký tự';
    if (!RegExp(r'^[\p{L}\s]+$', unicode: true).hasMatch(s)) return 'Họ tên chỉ gồm chữ cái và khoảng trắng';
    return null;
  }

  String? _vPhone(String? v) =>
      RegExp(r'^0\d{9}$').hasMatch(v?.trim() ?? '') ? null : 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 0';

  String? _vCccd(String? v) =>
      RegExp(r'^(\d{9}|\d{12})$').hasMatch(v?.trim() ?? '') ? null : 'CCCD/CMND gồm 9 hoặc 12 chữ số';

  String? _vEmail(String? v) {
    final s = v?.trim() ?? '';
    if (s.isEmpty) return 'Vui lòng nhập email';
    if (!RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$').hasMatch(s)) return 'Email không hợp lệ';
    return null;
  }

  String? _vPassword(String? v) {
    final s = v ?? '';
    if (s.length < 6 || s.length > 72) return 'Mật khẩu từ 6 đến 72 ký tự';
    return null;
  }

  String? _vConfirm(String? v) => v == _password.text ? null : 'Mật khẩu nhập lại không khớp';

  @override
  Widget build(BuildContext context) {
    final missingPhoto = _triedSubmit && _photo == null;
    final missingDob = _triedSubmit && _dob == null;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Đăng ký người thuê'),
        backgroundColor: Colors.blueAccent,
        foregroundColor: Colors.white,
      ),
      body: Readable(maxWidth: 560, child: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 640), // tablet: form không kéo dãn hết màn
            child: Form(
              key: _formKey,
              // sau lần bấm ĐĂNG KÝ đầu tiên: sửa trường nào thì lỗi trường đó tự cập nhật/biến mất
              autovalidateMode: _triedSubmit ? AutovalidateMode.onUserInteraction : AutovalidateMode.disabled,
              child: ListView(
                padding: const EdgeInsets.all(20),
                children: [
                  // Ảnh chân dung (ghi lên thẻ)
                  Center(
                    child: Column(children: [
                      GestureDetector(
                        onTap: _loading ? null : () => _pickPhoto(ImageSource.gallery),
                        child: Container(
                          width: 120,
                          height: 150,
                          decoration: BoxDecoration(
                            color: Colors.blue.shade50,
                            borderRadius: BorderRadius.circular(12),
                            border: Border.all(
                                color: _photo != null ? Colors.green : (missingPhoto ? Colors.redAccent : Colors.blueAccent),
                                width: 1.5),
                          ),
                          clipBehavior: Clip.antiAlias,
                          child: _photo != null
                              ? Image.memory(_photo!, fit: BoxFit.cover)
                              : const Column(mainAxisAlignment: MainAxisAlignment.center, children: [
                                  Icon(Icons.add_a_photo, color: Colors.blueAccent, size: 34),
                                  SizedBox(height: 6),
                                  Text('Ảnh chân dung', textAlign: TextAlign.center, style: TextStyle(fontSize: 12)),
                                ]),
                        ),
                      ),
                      TextButton.icon(
                        onPressed: _loading ? null : () => _pickPhoto(ImageSource.camera),
                        icon: const Icon(Icons.photo_camera),
                        label: const Text('Chụp ảnh'),
                      ),
                      if (missingPhoto)
                        const Text('Bắt buộc có ảnh chân dung (được ghi lên thẻ)',
                            style: TextStyle(color: Colors.redAccent, fontSize: 12)),
                    ]),
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                      controller: _name,
                      textCapitalization: TextCapitalization.words,
                      decoration: _deco('Họ và tên', Icons.person),
                      validator: _vName),
                  const SizedBox(height: 12),
                  TextFormField(
                      controller: _phone,
                      keyboardType: TextInputType.phone,
                      decoration: _deco('Số điện thoại', Icons.phone),
                      validator: _vPhone),
                  const SizedBox(height: 12),
                  TextFormField(
                      controller: _cccd,
                      keyboardType: TextInputType.number,
                      decoration: _deco('CCCD / CMND', Icons.badge),
                      validator: _vCccd),
                  const SizedBox(height: 12),
                  InkWell(
                    onTap: _loading ? null : _pickDob,
                    borderRadius: BorderRadius.circular(12),
                    child: InputDecorator(
                      decoration: _deco('Ngày sinh', Icons.cake).copyWith(
                          errorText: missingDob ? 'Vui lòng chọn ngày sinh' : null),
                      child: Text(_dob == null ? 'Chạm để chọn' : _dobFmt.format(_dob!)),
                    ),
                  ),
                  const SizedBox(height: 12),
                  QueQuanPicker(onChanged: (v) => setState(() => _hometown = v)),
                  if (_triedSubmit && _hometown == null)
                    const Padding(
                      padding: EdgeInsets.only(top: 4, left: 12),
                      child: Text('Vui lòng chọn quê quán', style: TextStyle(color: Colors.redAccent, fontSize: 12)),
                    ),
                  const SizedBox(height: 12),
                  TextFormField(
                      controller: _email,
                      keyboardType: TextInputType.emailAddress,
                      decoration: _deco('Email đăng nhập', Icons.email),
                      validator: _vEmail),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _password,
                    obscureText: _hidePassword,
                    decoration: _deco('Mật khẩu', Icons.lock,
                        suffix: IconButton(
                          icon: Icon(_hidePassword ? Icons.visibility_off : Icons.visibility),
                          onPressed: () => setState(() => _hidePassword = !_hidePassword),
                        )),
                    validator: _vPassword,
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                      controller: _confirm,
                      obscureText: _hidePassword,
                      decoration: _deco('Nhập lại mật khẩu', Icons.lock_outline),
                      validator: _vConfirm),
                  const SizedBox(height: 24),
                  SizedBox(
                    height: 52,
                    child: ElevatedButton(
                      onPressed: _loading ? null : _submit,
                      style: ElevatedButton.styleFrom(
                        backgroundColor: Colors.blueAccent,
                        foregroundColor: Colors.white,
                        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                      ),
                      child: _loading
                          ? const SizedBox(
                              width: 24, height: 24, child: CircularProgressIndicator(color: Colors.white, strokeWidth: 2.5))
                          : const Text('Đăng ký', style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold)),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      )),
    );
  }
}
