import 'package:flutter/material.dart';

/// Thông báo nổi trên ROOT overlay – luôn nằm TRÊN dialog / bottom sheet.
/// SnackBar của Scaffold bị dialog và bottom sheet che => người dùng không đọc được câu báo lỗi
/// ("Vui lòng chọn ảnh…", "Tiền cọc không hợp lệ"…) trong khi dialog vẫn mở.
class TopToast {
  static OverlayEntry? _current;

  static void show(BuildContext context, String message, Color color,
      {Duration duration = const Duration(seconds: 4)}) {
    final overlay = Overlay.maybeOf(context, rootOverlay: true);
    if (overlay == null) return;
    hide();
    late final OverlayEntry entry;
    entry = OverlayEntry(
      builder: (ctx) => Positioned(
        left: 16,
        right: 16,
        bottom: 24 + MediaQuery.of(ctx).viewInsets.bottom + MediaQuery.of(ctx).padding.bottom,
        // Web / tablet: không trải hết bề ngang cửa sổ (tối đa 560, căn giữa)
        child: Center(child: ConstrainedBox(constraints: const BoxConstraints(maxWidth: 560), child: Material(
          color: Colors.transparent,
          child: GestureDetector(
            onTap: hide,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
              decoration: BoxDecoration(
                color: color,
                borderRadius: BorderRadius.circular(10),
                boxShadow: const [BoxShadow(color: Colors.black26, blurRadius: 8, offset: Offset(0, 3))],
              ),
              child: Text(message, style: const TextStyle(color: Colors.white, fontSize: 15)),
            ),
          ),
        ))),
      ),
    );
    _current = entry;
    overlay.insert(entry);
    Future.delayed(duration, () {
      if (entry.mounted) entry.remove();
      if (identical(_current, entry)) _current = null;
    });
  }

  static void hide() {
    final e = _current;
    _current = null;
    if (e != null && e.mounted) e.remove();
  }
}
