// Đường dẫn: lib/Source/scr/HomePage/landlady/LandladyScreen.dart

import 'package:qlpt_frontend/Source/scr/widgets/Motion.dart';
import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:qlpt_frontend/Source/perf/PerfLabScreen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/Narbar_Flotter/Flooler.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/Narbar_Flotter/Narbar.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/ServiceRoom/ServiceRoomScreen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/SmartCard/SmartCardScreen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/Tab/room/Dashboard_Properti_Screen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/Tab/TabUser/Manage_User_Screen.dart';
import 'package:qlpt_frontend/Source/security/Security.dart';
import '../../Login/LoginScreen.dart';

class LandladyScreen extends StatefulWidget {
  const LandladyScreen({super.key});

  @override
  State<LandladyScreen> createState() => _LandladyScreenState();
}

class _LandladyScreenState extends State<LandladyScreen> {
  int _selectedIndex = 0;

  final List<String> _titles = const [
    "Nhà trọ",
    "Dịch vụ & hóa đơn",
    "Khách thuê",
    "Thẻ thông minh",
    "Cài đặt"
  ];

  // Khởi tạo 1 lần duy nhất trong initState để không bị tạo mới lại khi build()
  late final List<Widget> _screens;

  @override
  void initState() {
    super.initState();
    _screens = [
      const DashboardPropertiScreen(),
      const ServiceRoomScreen(),
      const ManageUserScreen(),
      const SmartCardScreen(embedded: true),
      _buildSettingsTab(),
    ];
  }

  void _onItemTapped(int index) {
    if (_selectedIndex == index) return;
    setState(() {
      _selectedIndex = index;
    });
  }

  // Trước: icon bánh răng to giữa màn + nút "Đăng xuất" đỏ đặc (nút nổi bật nhất app lại là đăng xuất).
  // Nay: danh sách cài đặt thường thấy; đăng xuất là dòng chữ đỏ ở cuối.
  Widget _buildSettingsTab() {
    return ListView(
      padding: const EdgeInsets.symmetric(vertical: 12),
      children: [
        const ListTile(
          leading: CircleAvatar(
            backgroundColor: Color(0x1A448AFF),
            child: Icon(Icons.person_outline, color: Colors.blueAccent),
          ),
          title: Text('Tài khoản chủ trọ', style: TextStyle(fontWeight: FontWeight.w600)),
          subtitle: Text('Quản lý nhà trọ, dịch vụ, khách thuê và thẻ'),
        ),
        const Divider(height: 24),
        ListTile(
          leading: const Icon(Icons.speed_outlined),
          title: const Text('Hiệu năng & dữ liệu demo'),
          subtitle: const Text('Tạo dữ liệu thử, đo tốc độ, bật / tắt tối ưu'),
          trailing: const Icon(Icons.chevron_right),
          onTap: () => Navigator.push(context, MaterialPageRoute(builder: (_) => const PerfLabScreen())),
        ),
        const Divider(height: 24),
        ListTile(
          leading: const Icon(Icons.logout, color: Colors.red),
          title: const Text('Đăng xuất', style: TextStyle(color: Colors.red, fontWeight: FontWeight.w600)),
          onTap: () async {
            await Security.logout();
            if (!mounted) return;
            Navigator.pushReplacement(
              context,
              MaterialPageRoute(builder: (context) => const LoginScreen()),
            );
          },
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: Navbar(title: _titles[_selectedIndex]),
      // IndexedStack giúp giữ nguyên state và vị trí cuộn của các tab
      body: Readable(maxWidth: Readable.list, child: TabFade(
        index: _selectedIndex,
        child: IndexedStack(
          index: _selectedIndex,
          children: _screens,
        ),
      )),
      bottomNavigationBar: Footer(
        currentIndex: _selectedIndex,
        onTap: _onItemTapped,
      ),
    );
  }
}