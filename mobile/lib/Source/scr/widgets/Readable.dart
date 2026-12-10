// Giới hạn bề ngang nội dung trên màn rộng (web desktop, tablet ngang).
// Không có widget này, form đăng nhập rộng 1340px, công tắc nằm cách chữ mô tả cả màn hình.
// Trên điện thoại (hẹp hơn maxWidth) không đổi gì.
import 'package:flutter/material.dart';

class Readable extends StatelessWidget {
  final double maxWidth;
  final Widget child;
  const Readable({super.key, this.maxWidth = 720, required this.child});

  /// Bề rộng gợi ý theo loại màn
  static const double form = 460;   // đăng nhập, form ngắn
  static const double page = 720;   // nội dung đọc / cài đặt
  static const double list = 960;   // danh sách, lưới phòng

  @override
  Widget build(BuildContext context) => Align(
        alignment: Alignment.topCenter,
        child: ConstrainedBox(
          constraints: BoxConstraints(maxWidth: maxWidth),
          // Lấp đúng bề ngang đã giới hạn (Align chỉ cho ràng buộc lỏng -> Column sẽ co theo nội dung)
          child: SizedBox(width: double.infinity, child: child),
        ),
      );
}
