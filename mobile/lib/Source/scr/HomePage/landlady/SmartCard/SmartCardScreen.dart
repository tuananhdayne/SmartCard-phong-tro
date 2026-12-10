// Đường dẫn: lib/Source/scr/HomePage/landlady/SmartCard/SmartCardScreen.dart
//
// DANH SÁCH THẺ THÔNG MINH (chủ trọ)
//  - PagedListView: ListView.builder + ScrollController phân trang (20 thẻ/trang).
//  - Mỗi dòng là 1 ValueListenableBuilder: khóa/mở thẻ hay sửa ở màn chi tiết chỉ rebuild đúng dòng đó.
//  - Ảnh: AppNetworkImage 48x48 -> chỉ giải mã ~144px thay vì ảnh gốc.

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardAPI.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SmartCardDTO.dart';
import 'package:qlpt_frontend/Source/cache/MediaCachePolicy.dart';
import 'package:qlpt_frontend/Source/perf/PerfMonitor.dart';
import 'package:qlpt_frontend/Source/scr/Common/PagedListView.dart';
import 'package:qlpt_frontend/Source/scr/HomePage/landlady/Narbar_Flotter/Narbar.dart';

import 'CardDialogs.dart';
import 'DoorCodeDialog.dart';
import 'IssueCardScreen.dart';
import 'LockerScreen.dart';
import 'SharedItemScreen.dart';
import 'SmartCardDetailScreen.dart';

class SmartCardScreen extends StatefulWidget {
  /// true = nằm trong tab "Thẻ" ở thanh dưới của LandladyScreen (không có AppBar riêng).
  final bool embedded;

  const SmartCardScreen({super.key, this.embedded = false});

  @override
  State<SmartCardScreen> createState() => _SmartCardScreenState();
}

class _SmartCardScreenState extends State<SmartCardScreen> {
  final GlobalKey<PagedListViewState<SmartCardItem>> _listKey = GlobalKey();
  String? _status; // null = tất cả

  static const Map<String?, String> _filters = {
    null: 'Tất cả',
    'ACTIVE': 'Hoạt động',
    'LOCKED': 'Đang khóa',
    'REVOKED': 'Đã thu hồi',
  };

  Future<PageResult<SmartCardItem>> _fetch(int page, int size) async {
    final result = await SmartCardAPI.list(page: page, size: size, status: _status);
    // Theo dõi chủ phòng để dọn cache ảnh của chủ cũ sau 30 ngày
    for (final c in result.items) {
      if (c.isRevoked) continue;
      MediaCachePolicy.onRoomOwner(
        roomId: c.roomId,
        currentOwnerId: c.tenantId,
        previousOwnerId: c.previousOwnerId,
        ownerChangedAt: c.ownerChangedAt,
      );
    }
    return result;
  }

  Future<void> _showReader() async {
    try {
      final r = await SmartCardAPI.readerStatus();
      if (!mounted) return;
      final cards = (r['virtualCards'] as List?)?.join(', ') ?? '—';
      showDialog(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('Đầu đọc thẻ (Card Bridge)'),
          content: Text('Chế độ: ${r['mode']}\n'
              'Có thẻ: ${r['cardPresent'] == true ? 'Có' : 'Không'}\n'
              'Khe: ${r['slot'] ?? '—'}\n'
              'Card UID: ${r['cardUid'] ?? '—'}\n'
              'PIN còn: ${r['pinTriesRemaining'] ?? '—'} lần\n'
              'Thẻ ảo: $cards'),
          actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Đóng'))],
        ),
      );
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    }
  }

  void _openLockers() => Navigator.push(context, MaterialPageRoute(builder: (_) => const LockerScreen()));
  void _openItems() => Navigator.push(context, MaterialPageRoute(builder: (_) => const SharedItemScreen()));

  Future<void> _toggleLock(ValueNotifier<SmartCardItem> item) async {
    final c = item.value;
    final next = c.isLocked ? 'ACTIVE' : 'LOCKED';
    // Khóa / mở khóa: chủ trọ tự quyết, KHÔNG cần PIN người thuê – chỉ xác nhận
    final ok = await CardDialogs.confirm(
        context,
        next == 'ACTIVE' ? 'Mở khóa thẻ' : 'Khóa thẻ',
        next == 'ACTIVE'
            ? 'Mở khóa thẻ của ${c.holderName}?'
            : 'Khóa thẻ của ${c.holderName}? Chip bị khóa luôn lần tới cắm vào cây.');
    if (!ok || !mounted) return;
    try {
      item.value = await SmartCardAPI.setStatus(c.id, next); // Chỉ dòng này rebuild
      if (mounted) CardDialogs.toast(context, next == 'LOCKED' ? 'Đã khóa thẻ' : 'Đã mở khóa thẻ');
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    }
  }

  void _setFilter(String? v) {
    if (v == _status) return;
    setState(() => _status = v);
    _listKey.currentState?.refresh();
  }

  /// Thanh lọc trạng thái + nút đầu đọc (dùng khi nhúng trong tab, thay cho AppBar).
  // Trước: chip lọc + 4 icon không chữ chung một hàng → chip bị cắt ("Hoạt…"), icon khó đoán.
  // Nay: hàng lối tắt có nhãn, hàng dưới là bộ lọc trạng thái.
  Widget _toolbar() => Padding(
        padding: const EdgeInsets.fromLTRB(12, 10, 12, 0),
        child: Column(children: [
          Row(children: [
            _shortcut(Icons.markunread_mailbox_outlined, 'Tủ bưu kiện', _openLockers),
            _shortcut(Icons.inventory_2_outlined, 'Đồ cho mượn', _openItems),
            _shortcut(Icons.pin_outlined, 'Mã chung', () => DoorCodeDialog.show(context)),
            _shortcut(Icons.nfc, 'Đầu đọc', _showReader),
          ]),
          const SizedBox(height: 8),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(children: [
              for (final e in _filters.entries)
                Padding(
                  padding: const EdgeInsets.only(right: 6),
                  child: ChoiceChip(
                    label: Text(e.value),
                    selected: _status == e.key,
                    onSelected: (_) => _setFilter(e.key),
                    visualDensity: VisualDensity.compact,
                  ),
                ),
            ]),
          ),
        ]),
      );

  Widget _shortcut(IconData icon, String label, VoidCallback onTap) => Expanded(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 3),
          child: Material(
            color: Colors.white,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
              side: BorderSide(color: Colors.grey.shade200),
            ),
            clipBehavior: Clip.antiAlias,
            child: InkWell(
              onTap: onTap,
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 10),
                child: Column(mainAxisSize: MainAxisSize.min, children: [
                  Icon(icon, color: Colors.blueAccent, size: 24),
                  const SizedBox(height: 4),
                  Text(label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w500)),
                ]),
              ),
            ),
          ),
        ),
      );

  @override
  Widget build(BuildContext context) {
    final list = PagedListView<SmartCardItem>(
      key: _listKey,
      fetch: _fetch,
      emptyText: 'Chưa cấp thẻ nào',
      emptyIcon: Icons.credit_card_off,
      itemBuilder: (context, item, index) => ValueListenableBuilder<SmartCardItem>(
        valueListenable: item,
        builder: (context, c, _) {
          PerfCounters.rowBuilds++; // đếm số lần dòng thẻ được build (phép đo "sửa 1 dòng")
          return _CardTile(
            card: c,
            onTap: () => Navigator.push(
              context,
              MaterialPageRoute(builder: (_) => SmartCardDetailScreen(item: item)),
            ),
            onToggleLock: c.isRevoked ? null : () => _toggleLock(item),
          );
        },
      ),
    );
    final fab = FloatingActionButton.extended(
      heroTag: 'issue-card',
      onPressed: () async {
        final created = await Navigator.push<bool>(context, MaterialPageRoute(builder: (_) => const IssueCardScreen()));
        if (created == true) _listKey.currentState?.refresh();
      },
      icon: const Icon(Icons.add_card),
      label: const Text('Cấp thẻ'),
    );
    if (widget.embedded) {
      return Scaffold(
        floatingActionButton: fab,
        body: Column(children: [_toolbar(), const MaChungBanner(), Expanded(child: list)]),
      );
    }
    return Scaffold(
      appBar: Navbar(
        title: 'Thẻ thông minh',
        actions: [
          IconButton(tooltip: 'Tủ bưu kiện', icon: const Icon(Icons.markunread_mailbox, color: Colors.white), onPressed: _openLockers),
          IconButton(tooltip: 'Đồ cho mượn', icon: const Icon(Icons.inventory_2, color: Colors.white), onPressed: _openItems),
          IconButton(tooltip: 'Mã chung nhà trọ', icon: const Icon(Icons.pin, color: Colors.white), onPressed: () => DoorCodeDialog.show(context)),
          IconButton(tooltip: 'Đầu đọc thẻ', icon: const Icon(Icons.nfc, color: Colors.white), onPressed: _showReader),
          PopupMenuButton<String?>(
            tooltip: 'Lọc trạng thái',
            icon: const Icon(Icons.filter_list, color: Colors.white),
            initialValue: _status,
            onSelected: _setFilter,
            itemBuilder: (_) => _filters.entries
                .map((e) => PopupMenuItem<String?>(value: e.key, child: Text(e.value)))
                .toList(),
          ),
        ],
      ),
      floatingActionButton: fab,
      body: Column(children: [const MaChungBanner(), Expanded(child: list)]),
    );
  }
}

class _CardTile extends StatelessWidget {
  final SmartCardItem card;
  final VoidCallback onTap;
  final VoidCallback? onToggleLock;

  const _CardTile({required this.card, required this.onTap, this.onToggleLock});

  @override
  Widget build(BuildContext context) {
    final color = CardDialogs.statusColor(card.status);
    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
      child: ListTile(
        onTap: onTap,
        contentPadding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        // Thông tin người thuê ẨN ở danh sách: chỉ họ tên + UID (vào chi tiết, đọc chip + PIN mới xem đầy đủ)
        leading: CircleAvatar(
          radius: 24,
          backgroundColor: color.withValues(alpha: 0.12),
          child: Icon(Icons.credit_card, color: color),
        ),
        title: Text(card.holderName ?? '—', maxLines: 1, overflow: TextOverflow.ellipsis,
            style: const TextStyle(fontWeight: FontWeight.bold)),
        subtitle: FittedBox(
          fit: BoxFit.scaleDown,
          alignment: Alignment.centerLeft,
          child: Text('UID ${card.cardUid}', style: const TextStyle(fontSize: 13, letterSpacing: 0.3)),
        ),
        trailing: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          crossAxisAlignment: CrossAxisAlignment.end,
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
              decoration: BoxDecoration(color: color.withValues(alpha: 0.12), borderRadius: BorderRadius.circular(10)),
              child: Text(CardDialogs.statusLabel(card.status), style: TextStyle(color: color, fontSize: 11, fontWeight: FontWeight.w600)),
            ),
            if (onToggleLock != null)
              InkWell(
                onTap: onToggleLock,
                child: Padding(
                  padding: const EdgeInsets.only(top: 4),
                  child: Icon(card.isLocked ? Icons.lock_open : Icons.lock_outline, size: 20, color: Colors.blueGrey),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
