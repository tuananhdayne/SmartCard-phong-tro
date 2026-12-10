// Đường dẫn: lib/Source/scr/widgets/Motion.dart
//
// Chuyển động dùng chung – chỉ dùng khi nó cho thấy "cái gì vừa thay đổi" sau thao tác của người dùng
// (đổi tab, sang bước kế tiếp, kết quả quẹt thẻ). Không có hiệu ứng tự chạy để trang trí.
// Máy bật "Giảm chuyển động" (MediaQuery.disableAnimations) => tắt hết.

import 'package:flutter/material.dart';

bool _giamChuyenDong(BuildContext context) => MediaQuery.maybeDisableAnimationsOf(context) ?? false;

/// Mờ dần + trượt nhẹ lên mỗi khi [index] đổi. Dùng bọc IndexedStack / thân tab (giữ nguyên state).
class TabFade extends StatefulWidget {
  final int index;
  final Widget child;
  const TabFade({super.key, required this.index, required this.child});

  @override
  State<TabFade> createState() => _TabFadeState();
}

class _TabFadeState extends State<TabFade> with SingleTickerProviderStateMixin {
  late final AnimationController _c =
      AnimationController(vsync: this, duration: const Duration(milliseconds: 220), value: 1);
  late final Animation<double> _t = CurvedAnimation(parent: _c, curve: Curves.easeOutCubic);

  @override
  void didUpdateWidget(TabFade old) {
    super.didUpdateWidget(old);
    if (old.index != widget.index && !_giamChuyenDong(context)) _c.forward(from: 0);
  }

  @override
  void dispose() {
    _c.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => FadeTransition(
        opacity: _t,
        child: SlideTransition(
          position: Tween(begin: const Offset(0, 0.012), end: Offset.zero).animate(_t),
          child: widget.child,
        ),
      );
}

/// Chuyển giữa các bước (chờ thẻ → nhập PIN → đã xác thực): mờ chéo + phóng nhẹ từ 0.97.
/// Mỗi bước con cần Key riêng (ValueKey) để AnimatedSwitcher biết là bước mới.
class StepSwitcher extends StatelessWidget {
  final Widget child;
  const StepSwitcher({super.key, required this.child});

  @override
  Widget build(BuildContext context) {
    if (_giamChuyenDong(context)) return child;
    return AnimatedSwitcher(
      duration: const Duration(milliseconds: 280),
      switchInCurve: Curves.easeOutCubic,
      switchOutCurve: Curves.easeInCubic,
      layoutBuilder: (cur, prev) => Stack(alignment: Alignment.topCenter, children: [...prev, if (cur != null) cur]),
      transitionBuilder: (child, a) => FadeTransition(
        opacity: a,
        child: ScaleTransition(scale: Tween(begin: 0.97, end: 1.0).animate(a), child: child),
      ),
      child: child,
    );
  }
}

/// Kết quả quẹt thẻ ở kiosk: dấu tích / dấu X lớn bật lên giữa màn ~1,2 giây rồi tự tắt.
/// Người đứng trước máy quẹt nhìn thấy ngay từ xa, không phải đọc snackbar nhỏ.
class ResultFlash {
  static Future<void> show(BuildContext context, {required bool ok, required String message}) async {
    final giam = _giamChuyenDong(context);
    final nav = Navigator.of(context, rootNavigator: true);
    final f = showGeneralDialog(
      context: context,
      barrierDismissible: true,
      barrierLabel: message,
      barrierColor: Colors.black54,
      transitionDuration: Duration(milliseconds: giam ? 0 : 260),
      pageBuilder: (_, __, ___) => _ResultCard(ok: ok, message: message),
      transitionBuilder: (_, a, __, child) {
        final t = CurvedAnimation(parent: a, curve: Curves.easeOutBack, reverseCurve: Curves.easeIn);
        return FadeTransition(
          opacity: a,
          child: ScaleTransition(scale: Tween(begin: 0.8, end: 1.0).animate(t), child: child),
        );
      },
    );
    var dong = false;
    f.then((_) => dong = true);
    await Future.delayed(Duration(milliseconds: ok ? 1200 : 1800));
    if (!dong && nav.canPop()) nav.pop();
  }
}

class _ResultCard extends StatelessWidget {
  final bool ok;
  final String message;
  const _ResultCard({required this.ok, required this.message});

  @override
  Widget build(BuildContext context) {
    final mau = ok ? const Color(0xFF34D399) : const Color(0xFFF87171);
    return Center(
      child: Material(
        color: const Color(0xFF1E293B),
        borderRadius: BorderRadius.circular(24),
        child: Padding(
          padding: const EdgeInsets.fromLTRB(32, 28, 32, 24),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 280),
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              Container(
                width: 88,
                height: 88,
                decoration: BoxDecoration(shape: BoxShape.circle, color: mau.withValues(alpha: 0.15)),
                child: Icon(ok ? Icons.check_rounded : Icons.close_rounded, size: 56, color: mau),
              ),
              const SizedBox(height: 16),
              Text(message,
                  textAlign: TextAlign.center,
                  style: const TextStyle(color: Colors.white, fontSize: 18, fontWeight: FontWeight.w600)),
            ]),
          ),
        ),
      ),
    );
  }
}
