// Đường dẫn: lib/Source/scr/HomePage/User/UserScreen.dart

import 'package:qlpt_frontend/Source/scr/widgets/Motion.dart';
import 'dart:async';

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:flutter/services.dart';
import 'package:qlpt_frontend/Source/scr/widgets/TopToast.dart';
import 'package:intl/intl.dart';
import 'package:firebase_messaging/firebase_messaging.dart';

import 'package:qlpt_frontend/Source/api/API_total.dart';
import 'package:qlpt_frontend/Source/api/User/Total/UserAPI.dart';
import 'package:qlpt_frontend/Source/api/User/Total/UserDTO.dart';
import 'package:qlpt_frontend/Source/api/User/pay/PayApi.dart';
import 'package:qlpt_frontend/Source/api/User/pay/PayDTO.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/User/UseInforScreen.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/User/Card/MyCardScreen.dart';
import 'package:qlpt_frontend/Source/cache/AppNetworkImage.dart';
import 'package:qlpt_frontend/Source/security/Security.dart';

class UserScreen extends StatefulWidget {
  const UserScreen({super.key});

  @override
  State<UserScreen> createState() => _UserScreenState();
}

class _UserScreenState extends State<UserScreen> {
  int _currentIndex = 0; // Quản lý Tab dưới cùng
  final formatCurrency = NumberFormat.currency(locale: 'vi_VN', symbol: 'đ');

  MyRoomResponse? _myRoom;
  bool _isLoading = true;
  String _errorMessage = "";

  StreamSubscription<RemoteMessage>? _fcmSub;
  bool _isPaymentQrOpen = false;

  @override
  void initState() {
    super.initState();
    // Hiện ngay thông tin phòng lưu trong máy, sau đó đồng bộ với server (ETag)
    UserAPI.cachedMyRoom().then((cached) {
      if (mounted && cached != null && _myRoom == null) {
        setState(() {
          _myRoom = cached;
          _isLoading = false;
        });
      }
    });
    _fetchMyRoom();

    // --- KHỞI TẠO LẮNG NGHE FCM ---
    _setupFCMListener();
  }

  @override
  void dispose() {
    _fcmSub?.cancel();
    super.dispose();
  }

  // --- HÀM LẮNG NGHE FCM ---
  void _setupFCMListener() {
    _fcmSub = FirebaseMessaging.onMessage.listen((RemoteMessage message) {
      if (!mounted) return;
      debugPrint("UserScreen nhận được FCM: ${message.notification?.title}");

      final title = message.notification?.title;
      if (title == "Thanh toán tự động thành công" ||
          title == "Thanh toán thành công" ||
          title == "Cập nhật giá dịch vụ" ||
          title == "Hóa đơn mới") {
        // Chỉ đóng khi đang mở đúng popup QR thanh toán (tránh đóng nhầm dialog PIN ở tab Thẻ)
        if (_isPaymentQrOpen && Navigator.canPop(context)) {
          Navigator.pop(context);
        }

        // Hiển thị thông báo trên màn hình
        _showSnackBar("🎉 ${message.notification?.body}", Colors.green);

        // Cập nhật lại thông tin phòng
        _fetchMyRoom();
      }
    });
  }

  void _showSnackBar(String message, Color color) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(message), backgroundColor: color, behavior: SnackBarBehavior.floating),
    );
  }

  // Gọi API lấy thông tin phòng đang thuê
  Future<void> _fetchMyRoom() async {
    setState(() {
      _isLoading = _myRoom == null; // Đã có dữ liệu cũ thì giữ nguyên trên màn hình, khỏi vòng xoay
      _errorMessage = "";
    });
    try {
      var room = await UserAPI.getMyRoomInfo();
      if (!mounted) return;
      setState(() {
        _myRoom = room;
        _isLoading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _errorMessage = e.toString().replaceAll("Exception: ", "");
        _isLoading = false;
      });
    }
  }

  // ================= HÀM XEM ẢNH CÔNG TƠ =================
  void _showMeterImageDialog(String imageUrl) async {
    String? token = await Security.getToken();

    String fixedUrl = imageUrl.trim();
    if (fixedUrl.contains("http://localhost:8080")) {
      fixedUrl = fixedUrl.replaceAll("http://localhost:8080", ApiTotal.baseUrl);
    } else if (!fixedUrl.startsWith("http")) {
      fixedUrl = "${ApiTotal.baseUrl}${fixedUrl.startsWith('/') ? '' : '/'}$fixedUrl";
    }

    if (!mounted) return;

    showDialog(
      context: context,
      builder: (context) {
        return Dialog(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                padding: const EdgeInsets.all(16),
                decoration: const BoxDecoration(
                  color: Colors.green,
                  borderRadius: BorderRadius.vertical(top: Radius.circular(16)),
                ),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    const Text("Ảnh minh chứng", style: TextStyle(color: Colors.white, fontSize: 18, fontWeight: FontWeight.bold)),
                    InkWell(
                      onTap: () => Navigator.pop(context),
                      child: const Icon(Icons.close, color: Colors.white),
                    )
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.all(8.0),
                child: InteractiveViewer(
                  panEnabled: true,
                  boundaryMargin: const EdgeInsets.all(20),
                  minScale: 0.5,
                  maxScale: 4,
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(8),
                    child: AppNetworkImage(
                      url: fixedUrl,
                      authenticated: false,
                      extraHeaders: {
                        if (token != null) "Authorization": "Bearer $token",
                        "ngrok-skip-browser-warning": "true",
                      },
                      fit: BoxFit.contain,
                      placeholder: (context) => const SizedBox(
                        height: 300,
                        child: Center(child: CircularProgressIndicator(color: Colors.green)),
                      ),
                      errorBuilder: (context, error) {
                        return SizedBox(
                          height: 220,
                          child: Padding(
                            padding: const EdgeInsets.all(12.0),
                            child: Column(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                const Icon(Icons.broken_image, size: 50, color: Colors.grey),
                                const SizedBox(height: 10),
                                const Text("Không thể tải ảnh công tơ", style: TextStyle(color: Colors.grey, fontWeight: FontWeight.bold)),
                                const SizedBox(height: 4),
                                Text(
                                  fixedUrl,
                                  style: const TextStyle(color: Colors.redAccent, fontSize: 11),
                                  textAlign: TextAlign.center,
                                  maxLines: 2,
                                  overflow: TextOverflow.ellipsis,
                                ),
                              ],
                            ),
                          ),
                        );
                      },
                    ),
                  ),
                ),
              ),
              TextButton(
                onPressed: () => Navigator.pop(context),
                child: const Text("Đóng", style: TextStyle(color: Colors.green, fontSize: 16)),
              ),
              const SizedBox(height: 8),
            ],
          ),
        );
      },
    );
  }

  // ================= HÀM XỬ LÝ THANH TOÁN =================
  void _showPaymentDialog(int invoiceId) async {
    showDialog(
      context: context,
      barrierDismissible: false,
      builder: (context) => const Center(child: CircularProgressIndicator(color: Colors.green)),
    );

    try {
      VietQRResponse qrData = await PayAPI.getVietQR(invoiceId);

      if (!mounted) return;
      Navigator.pop(context);

      String qrImageUrl = qrData.qrUrl;
      if (qrImageUrl.contains("http://localhost:8080")) {
        qrImageUrl = qrImageUrl.replaceAll("http://localhost:8080", ApiTotal.baseUrl);
      }

      if (!mounted) return;
      _isPaymentQrOpen = true;
      showDialog(
        context: context,
        builder: (context) {
          return Dialog(
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Container(
                    padding: const EdgeInsets.all(16),
                    // Đầu hộp nền trắng (trước: dải cam đặc) – để mã QR và số tiền là thứ nổi bật nhất.
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text("Thanh toán hóa đơn", style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
                        IconButton(
                          tooltip: "Đóng",
                          onPressed: () => Navigator.pop(context),
                          icon: const Icon(Icons.close),
                        )
                      ],
                    ),
                  ),
                  const Text("Quét mã QR bằng ứng dụng ngân hàng", style: TextStyle(fontSize: 14, color: Colors.grey)),
                  const SizedBox(height: 16),
                  ClipRRect(
                    borderRadius: BorderRadius.circular(12),
                    child: AppNetworkImage(
                      url: qrImageUrl,
                      authenticated: false,
                      height: 250,
                      width: 250,
                      fit: BoxFit.contain, // cover cắt mất logo VietQR ở mép trên
                      placeholder: (context) => const SizedBox(
                        height: 250,
                        width: 250,
                        child: Center(child: CircularProgressIndicator(color: Colors.green)),
                      ),
                      errorBuilder: (context, error) => const SizedBox(
                        height: 250,
                        width: 250,
                        child: Icon(Icons.broken_image, size: 50, color: Colors.grey),
                      ),
                    ),
                  ),
                  const SizedBox(height: 16),
                  const Divider(),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 8),
                    child: Column(
                      children: [
                        _buildPaymentDetailRow("Ngân hàng:", qrData.bankId ?? "---"),
                        _buildPaymentDetailRow("Số tài khoản:", qrData.accountNo ?? "---", copy: true),
                        _buildPaymentDetailRow("Chủ thẻ:", qrData.accountName ?? "---"),
                        _buildPaymentDetailRow("Số tiền:", formatCurrency.format(qrData.amount), big: true),
                        _buildPaymentDetailRow("Nội dung:", qrData.transferContent ?? "---", copy: true),
                      ],
                    ),
                  ),
                  const SizedBox(height: 10),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 20),
                    child: Row(children: [
                      Icon(Icons.info_outline, size: 18, color: Colors.blueGrey.shade500),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text("Giữ nguyên nội dung chuyển khoản để hệ thống tự xác nhận.",
                            style: TextStyle(fontSize: 13, color: Colors.grey.shade700)),
                      ),
                    ]),
                  ),
                  const SizedBox(height: 16),
                ],
              ),
            ),
          );
        },
      ).whenComplete(() => _isPaymentQrOpen = false);
    } catch (e) {
      if (!mounted) return;
      Navigator.pop(context);
      _showSnackBar(e.toString().replaceAll("Exception: ", ""), Colors.red);
    }
  }

  /// [copy]: có nút sao chép (số tài khoản, nội dung chuyển khoản – hay bị gõ sai). [big]: số tiền.
  Widget _buildPaymentDetailRow(String label, String value, {bool copy = false, bool big = false}) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          Text(label, style: const TextStyle(color: Colors.grey, fontSize: 14)),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              value,
              textAlign: TextAlign.right,
              style: TextStyle(fontWeight: FontWeight.bold, fontSize: big ? 20 : 14, color: Colors.black87),
            ),
          ),
          if (copy)
            IconButton(
              tooltip: "Sao chép",
              visualDensity: VisualDensity.compact,
              icon: Icon(Icons.copy_rounded, size: 18, color: Colors.green.shade700),
              onPressed: () {
                Clipboard.setData(ClipboardData(text: value));
                TopToast.show(context, "Đã sao chép ${label.replaceAll(":", "").toLowerCase()}", Colors.green); // snackbar bị dialog che
              },
            ),
        ],
      ),
    );
  }

  // ================= UI BOTTOM SHEET: LỊCH SỬ HÓA ĐƠN =================
  void _showInvoiceHistory() {
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: Colors.transparent,
      builder: (context) {
        return Container(
          height: MediaQuery.of(context).size.height * 0.9,
          decoration: const BoxDecoration(
            color: Colors.white,
            borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
          ),
          child: FutureBuilder<List<MyInvoiceResponse>>(
            future: UserAPI.getMyInvoices(),
            builder: (context, snapshot) {
              if (snapshot.connectionState == ConnectionState.waiting) {
                return const Center(child: CircularProgressIndicator(color: Colors.green));
              }
              if (snapshot.hasError) {
                return Center(child: Text("Lỗi: ${snapshot.error}", style: const TextStyle(color: Colors.red)));
              }

              List<MyInvoiceResponse> invoices = snapshot.data ?? [];

              return Column(
                children: [
                  const SizedBox(height: 16),
                  Container(width: 50, height: 5, decoration: BoxDecoration(color: Colors.grey.shade300, borderRadius: BorderRadius.circular(10))),
                  const SizedBox(height: 16),
                  const Text("Hóa đơn của tôi", style: TextStyle(fontSize: 22, fontWeight: FontWeight.bold, color: Colors.green)),
                  const Divider(height: 30),
                  if (invoices.isEmpty)
                    const Expanded(child: Center(child: Text("Bạn chưa có hóa đơn nào!"))),
                  if (invoices.isNotEmpty)
                    Expanded(
                      child: ListView.builder(
                        padding: const EdgeInsets.symmetric(horizontal: 16),
                        itemCount: invoices.length,
                        itemBuilder: (ctx, index) {
                          var inv = invoices[index];
                          bool isPaid = inv.status == 'PAID';

                          return Card(
                            margin: const EdgeInsets.only(bottom: 16),
                            elevation: 0,
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(16),
                              side: BorderSide(color: isPaid ? Colors.green.shade300 : Colors.orange.shade300, width: 1.5),
                            ),
                            child: ExpansionTile(
                              // Chưa trả = cần làm (cam), không phải lỗi (đỏ)
                              backgroundColor: isPaid ? Colors.green.shade50 : Colors.orange.shade50,
                              collapsedBackgroundColor: isPaid ? Colors.green.shade50 : Colors.orange.shade50,
                              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
                              collapsedShape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
                              leading: CircleAvatar(
                                backgroundColor: isPaid ? Colors.green : Colors.orange.shade700,
                                child: Icon(isPaid ? Icons.check : Icons.schedule, color: Colors.white),
                              ),
                              title: Text("Kỳ ${inv.billingCycle}", style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 18)),
                              subtitle: Text.rich(
                                TextSpan(children: [
                                  TextSpan(
                                    text: isPaid ? "Đã thanh toán\n" : "Chưa thanh toán – hạn ${_ngayVN(inv.dueDate)}\n",
                                    style: TextStyle(
                                        color: isPaid ? Colors.green.shade800 : Colors.orange.shade900, fontWeight: FontWeight.w600),
                                  ),
                                  TextSpan(
                                    text: formatCurrency.format(inv.totalAmount),
                                    style: const TextStyle(color: Colors.black87, fontWeight: FontWeight.bold, fontSize: 16),
                                  ),
                                ]),
                              ),
                              children: [
                                Container(
                                  padding: const EdgeInsets.all(16),
                                  decoration: BoxDecoration(
                                    color: Colors.white,
                                    borderRadius: const BorderRadius.vertical(bottom: Radius.circular(16)),
                                    border: Border(top: BorderSide(color: Colors.grey.shade300)),
                                  ),
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      // Trước không có dòng tiền phòng: các khoản cộng lại 445.000 trong khi tổng 3.945.000.
                                      // Server không trả riêng tiền phòng => phần còn lại của tổng hóa đơn.
                                      Builder(builder: (_) {
                                        final listed = inv.electricTotal + inv.waterTotal +
                                            inv.extraServices.fold<double>(0, (t, s) => t + s.appliedPrice);
                                        final rest = inv.totalAmount - listed;
                                        if (rest <= 0.5) return const SizedBox.shrink();
                                        return Padding(
                                          padding: const EdgeInsets.only(bottom: 8),
                                          child: Row(children: [
                                            const Expanded(child: Text("Tiền phòng & phí khác:", style: TextStyle(fontWeight: FontWeight.bold))),
                                            Text(formatCurrency.format(rest), style: const TextStyle(fontWeight: FontWeight.bold)),
                                          ]),
                                        );
                                      }),
                                      const Text("Chỉ số tiêu thụ", style: TextStyle(fontWeight: FontWeight.bold, color: Colors.grey)),
                                      const SizedBox(height: 8),
                                      Row(
                                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                        children: [
                                          const Text("Điện:"),
                                          Text("${inv.oldElectricity} → ${inv.newElectricity} = ${inv.electricUsage} kWh", style: const TextStyle(fontWeight: FontWeight.bold)),
                                        ],
                                      ),
                                      const SizedBox(height: 4),
                                      Row(
                                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                        children: [
                                          const Text("Thành tiền:"),
                                          Text(formatCurrency.format(inv.electricTotal), style: const TextStyle(fontWeight: FontWeight.bold)),
                                        ],
                                      ),
                                      const Divider(),
                                      Row(
                                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                        children: [
                                          const Text("Nước:"),
                                          Text("${inv.oldWater} → ${inv.newWater} = ${inv.waterUsage} khối", style: const TextStyle(fontWeight: FontWeight.bold)),
                                        ],
                                      ),
                                      const SizedBox(height: 4),
                                      Row(
                                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                        children: [
                                          const Text("Thành tiền:"),
                                          Text(formatCurrency.format(inv.waterTotal), style: const TextStyle(fontWeight: FontWeight.bold)),
                                        ],
                                      ),
                                      const Divider(),
                                      const Text("Dịch vụ khác", style: TextStyle(fontWeight: FontWeight.bold, color: Colors.grey)),
                                      const SizedBox(height: 8),
                                      if (inv.extraServices.isEmpty) const Text("Không có dịch vụ thêm."),
                                      ...inv.extraServices.map((srv) => Row(
                                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                        children: [
                                          Text(srv.serviceName),
                                          Text(formatCurrency.format(srv.appliedPrice), style: const TextStyle(fontWeight: FontWeight.bold)),
                                        ],
                                      )),
                                      const SizedBox(height: 16),
                                      const Divider(),
                                      Row(
                                        mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                                        children: [
                                          if (inv.meterImageUrl != null && inv.meterImageUrl!.isNotEmpty)
                                            OutlinedButton.icon(
                                              onPressed: () => _showMeterImageDialog(inv.meterImageUrl!),
                                              icon: const Icon(Icons.image, color: Colors.blue, size: 18),
                                              label: const Text("Ảnh công tơ", style: TextStyle(color: Colors.blue)),
                                              style: OutlinedButton.styleFrom(
                                                side: const BorderSide(color: Colors.blue),
                                                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
                                              ),
                                            ),
                                          if (!isPaid)
                                            ElevatedButton.icon(
                                              onPressed: () {
                                                Navigator.pop(context);
                                                _showPaymentDialog(inv.invoiceId!);
                                              },
                                              icon: const Icon(Icons.qr_code_2, color: Colors.white, size: 18),
                                              label: const Text("Thanh toán", style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold)),
                                              style: ElevatedButton.styleFrom(
                                                backgroundColor: Colors.orange.shade500,
                                                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
                                              ),
                                            )
                                        ],
                                      )
                                    ],
                                  ),
                                )
                              ],
                            ),
                          );
                        },
                      ),
                    ),
                ],
              );
            },
          ),
        );
      },
    );
  }

  // ================= GIAO DIỆN CHÍNH (TAB 1) =================
  Widget _buildHomeTab() {
    if (_isLoading) {
      return const Center(child: CircularProgressIndicator(color: Colors.green));
    }

    if (_errorMessage.isNotEmpty) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 20),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(Icons.error_outline, size: 80, color: Colors.red.shade300),
              const SizedBox(height: 16),
              Text(
                _errorMessage,
                textAlign: TextAlign.center,
                style: const TextStyle(fontSize: 16, color: Colors.red),
              ),
              const SizedBox(height: 16),
              ElevatedButton.icon(
                style: ElevatedButton.styleFrom(
                  backgroundColor: Colors.green,
                  foregroundColor: Colors.white,
                  shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                ),
                onPressed: _fetchMyRoom,
                icon: const Icon(Icons.refresh),
                label: const Text("Thử lại"),
              ),
            ],
          ),
        ),
      );
    }

    if (_myRoom == null) {
      return const Center(child: Text("Không có dữ liệu phòng."));
    }

    return RefreshIndicator(
      color: Colors.green,
      onRefresh: _fetchMyRoom,
      child: SingleChildScrollView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(20.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Text("Phòng bạn đang thuê:", style: TextStyle(fontSize: 16, color: Colors.grey, fontWeight: FontWeight.bold)),
            const SizedBox(height: 12),
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                gradient: LinearGradient(colors: [Colors.green.shade600, Colors.green.shade400]),
                borderRadius: BorderRadius.circular(20),
                boxShadow: [BoxShadow(color: Colors.green.withOpacity(0.3), blurRadius: 10, offset: const Offset(0, 5))],
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text("Phòng ${_myRoom!.roomNumber}", style: const TextStyle(fontSize: 28, fontWeight: FontWeight.bold, color: Colors.white)),
                      const Icon(Icons.meeting_room, size: 40, color: Colors.white70),
                    ],
                  ),
                  const SizedBox(height: 8),
                  Text(_myRoom!.propertyName, style: const TextStyle(fontSize: 18, color: Colors.white, fontWeight: FontWeight.w500)),
                  const SizedBox(height: 4),
                  Text(_myRoom!.propertyAddress ?? "Chưa cập nhật địa chỉ", style: const TextStyle(color: Colors.white70, fontSize: 13)),
                  const Divider(color: Colors.white54, height: 30),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text("Giá phòng gốc:", style: TextStyle(color: Colors.white, fontSize: 14)),
                      Text(formatCurrency.format(_myRoom!.basePrice), style: const TextStyle(color: Colors.white, fontSize: 18, fontWeight: FontWeight.bold)),
                    ],
                  )
                ],
              ),
            ),
            const SizedBox(height: 30),
            ElevatedButton(
              style: ElevatedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 16),
                backgroundColor: Colors.orange.shade500,
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
                elevation: 4,
              ),
              onPressed: _showInvoiceHistory,
              child: const Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Icon(Icons.receipt_long, color: Colors.white, size: 28),
                  SizedBox(width: 12),
                  Text("Xem hóa đơn & thanh toán", style: TextStyle(color: Colors.white, fontSize: 16, fontWeight: FontWeight.bold)),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  // ================= GIAO DIỆN CÁ NHÂN (TAB 2) =================
  Widget _buildProfileTab() {
    return const UseInforScreen();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.grey[100],
      appBar: AppBar(
        title: Text(
          _currentIndex == 0 ? "Phòng của tôi" : (_currentIndex == 1 ? "Thẻ của tôi" : "Cá nhân"),
          style: const TextStyle(fontWeight: FontWeight.bold, color: Colors.white),
        ),
        backgroundColor: Colors.green,
        elevation: 0,
        centerTitle: true,
      ),
      body: Readable(maxWidth: Readable.page, child: TabFade(
        index: _currentIndex,
        child: _currentIndex == 0 ? _buildHomeTab() : (_currentIndex == 1 ? const MyCardScreen() : _buildProfileTab()),
      )),
      bottomNavigationBar: BottomNavigationBar(
        currentIndex: _currentIndex,
        selectedItemColor: Colors.green,
        onTap: (index) => setState(() => _currentIndex = index),
        items: const [
          BottomNavigationBarItem(icon: Icon(Icons.home), label: "Phòng của tôi"),
          BottomNavigationBarItem(icon: Icon(Icons.credit_card), label: "Thẻ của tôi"),
          BottomNavigationBarItem(icon: Icon(Icons.person), label: "Cá nhân"),
        ],
      ),
    );
  }
}

/// "2027-01-09" -> "09/01/2027"
String _ngayVN(String? iso) {
  if (iso == null || iso.isEmpty) return '---';
  final m = RegExp(r'^(\d{4})-(\d{2})-(\d{2})').firstMatch(iso);
  return m == null ? iso : '${m[3]}/${m[2]}/${m[1]}';
}
