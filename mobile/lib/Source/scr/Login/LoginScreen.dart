import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/User/UseScreen.dart';
import 'package:qlpt_frontend/Source/scr/Login/CardQuetScreen.dart';
import 'package:qlpt_frontend/Source/scr/Login/RegisterScreen.dart';
import '../../api/Login/LoginAPI.dart';
import '../../security/Security.dart';
import '../HomePage/landlady/landladyScreen.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final TextEditingController _emailController = TextEditingController();
  final TextEditingController _passwordController = TextEditingController();

  bool _isPasswordVisible = false;
  bool _isLoading = false;
  String _errorMessage = "";

  @override
  void dispose() {
    _emailController.dispose();
    _passwordController.dispose();
    super.dispose();
  }

  Future<void> _handleLogin() async {
    String email = _emailController.text.trim();
    String password = _passwordController.text.trim();

    if (email.isEmpty || password.isEmpty) {
      setState(() {
        _errorMessage = "Vui lòng nhập đầy đủ Email và Mật khẩu!";
      });
      return;
    }

    setState(() {
      _isLoading = true;
      _errorMessage = "";
    });

    String result = await LoginAPI.login(email, password);

    if (!mounted) return;
    setState(() {
      _isLoading = false;
    });

    if (result == "SUCCESS") {
      String? role = await Security.getRole();

      if (!mounted) return;

      // App chỉ có giao diện Chủ trọ / Người thuê. Vai trò khác (ADMIN…) trước đây báo "thành công" rồi đứng yên.
      if (role != "LANDLORD" && role != "TENANT") {
        await Security.logout();
        if (!mounted) return;
        setState(() => _errorMessage = "Tài khoản quyền ${role ?? 'không xác định'} không dùng được ứng dụng này");
        return;
      }

      // Bỏ snackbar "Đăng nhập thành công với quyền LANDLORD!": lộ tên kỹ thuật, chuyển màn đã là phản hồi.

      if (role == "LANDLORD") {
        Navigator.pushReplacement(
          context,
          MaterialPageRoute(builder: (context) => const LandladyScreen()),
        );
      } else if (role == "TENANT") {
        Navigator.pushReplacement(
          context,
          MaterialPageRoute(builder: (context) => const UserScreen()),
        );
      }
    } else {
      setState(() {
        _errorMessage = result;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.white,
      body: Readable(maxWidth: Readable.form, child: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 40.0),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const SizedBox(height: 40),

              // 1. Tiêu đề Logo
              const Icon(Icons.home_work_rounded, size: 80, color: Colors.blueAccent),
              const SizedBox(height: 16),
              const Text(
                "Quản lý phòng trọ",
                textAlign: TextAlign.center,
                style: TextStyle(
                  fontSize: 28,
                  fontWeight: FontWeight.bold,
                  color: Colors.blueAccent,
                ),
              ),
              const SizedBox(height: 8),
              const Text(
                "Đăng nhập để tiếp tục",
                textAlign: TextAlign.center,
                style: TextStyle(fontSize: 16, color: Colors.grey),
              ),
              const SizedBox(height: 50),

              // 2. Ô nhập Email
              TextField(
                controller: _emailController,
                keyboardType: TextInputType.emailAddress,
                decoration: InputDecoration(
                  labelText: "Email",
                  prefixIcon: const Icon(Icons.email_outlined),
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
              ),
              const SizedBox(height: 20),

              // 3. Ô nhập Mật khẩu
              TextField(
                controller: _passwordController,
                obscureText: !_isPasswordVisible,
                decoration: InputDecoration(
                  labelText: "Mật khẩu",
                  prefixIcon: const Icon(Icons.lock_outline),
                  suffixIcon: IconButton(
                    icon: Icon(
                      _isPasswordVisible ? Icons.visibility : Icons.visibility_off,
                      color: Colors.grey,
                    ),
                    onPressed: () {
                      setState(() {
                        _isPasswordVisible = !_isPasswordVisible;
                      });
                    },
                  ),
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
              ),
              const SizedBox(height: 12),

              // 4. Quên mật khẩu
              Align(
                alignment: Alignment.centerRight,
                child: TextButton(
                  // Trước: TODO – bấm không có gì xảy ra. Backend chưa có đặt lại mật khẩu => nói rõ cần liên hệ ai.
                  onPressed: () => showDialog<void>(
                    context: context,
                    builder: (ctx) => AlertDialog(
                      icon: const Icon(Icons.lock_reset, color: Colors.blueAccent),
                      title: const Text('Quên mật khẩu'),
                      content: const Text(
                        'Ứng dụng chưa hỗ trợ tự đặt lại mật khẩu.\n\n'
                        'Người thuê: nhờ chủ trọ cấp lại mật khẩu.\n'
                        'Chủ trọ: liên hệ người quản trị hệ thống.',
                      ),
                      actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Đã hiểu'))],
                    ),
                  ),
                  child: const Text("Quên mật khẩu?"),
                ),
              ),

              // 5. Hiển thị Lỗi
              if (_errorMessage.isNotEmpty) ...[
                Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(color: Colors.red.shade50, borderRadius: BorderRadius.circular(12)),
                  child: Row(children: [
                    Icon(Icons.error_outline, color: Colors.red.shade700, size: 20),
                    const SizedBox(width: 8),
                    Expanded(child: Text(_errorMessage, style: TextStyle(color: Colors.red.shade800))),
                  ]),
                ),
                const SizedBox(height: 12),
              ],
              const SizedBox(height: 10),

              // 6. Nút Đăng nhập
              SizedBox(
                height: 50,
                child: ElevatedButton(
                  style: ElevatedButton.styleFrom(
                    backgroundColor: Colors.blueAccent,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(12),
                    ),
                  ),
                  onPressed: _isLoading ? null : _handleLogin,
                  child: _isLoading
                      ? const SizedBox(
                    height: 24,
                    width: 24,
                    child: CircularProgressIndicator(
                      color: Colors.white,
                      strokeWidth: 3,
                    ),
                  )
                      : const Text(
                    "Đăng nhập",
                    style: TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.bold,
                      color: Colors.white,
                    ),
                  ),
                ),
              ),

              const SizedBox(height: 24),

              // 7. Chuyển sang Đăng ký
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  const Text("Chưa có tài khoản?"),
                  TextButton(
                    onPressed: () async {
                      final email = await Navigator.push<String>(
                          context, MaterialPageRoute(builder: (_) => const RegisterScreen()));
                      if (email != null && mounted) {
                        _emailController.text = email; // đăng ký xong: điền sẵn email để đăng nhập
                        _passwordController.clear();
                      }
                    },
                    child: const Text(
                      "Đăng ký ngay",
                      style: TextStyle(fontWeight: FontWeight.bold),
                    ),
                  )
                ],
              ),

              const Divider(height: 36),

              // 8. Mở Trạm Quẹt Thẻ (Kiosk) không cần đăng nhập
              OutlinedButton.icon(
                style: OutlinedButton.styleFrom(
                  padding: const EdgeInsets.symmetric(vertical: 14),
                  side: BorderSide(color: Colors.blueGrey.shade200),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
                onPressed: () {
                  Navigator.push(
                    context,
                    MaterialPageRoute(builder: (_) => const CardQuetScreen()),
                  );
                },
                icon: Icon(Icons.contactless_rounded, color: Colors.blueGrey.shade700),
                label: Text(
                  "Mở trạm quẹt thẻ (kiosk)",
                  style: TextStyle(
                    color: Colors.blueGrey.shade800,
                    fontWeight: FontWeight.w600,
                    fontSize: 15,
                  ),
                ),
              ),
            ],
          ),
        ),
      )),
    );
  }
}