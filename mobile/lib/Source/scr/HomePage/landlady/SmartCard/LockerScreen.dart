// Đường dẫn: lib/Source/scr/HomePage/landlady/SmartCard/LockerScreen.dart
//
// TỦ BƯU KIỆN (chủ trọ): đăng ký tủ cho từng khu trọ, giao tủ cho người thuê (đang có hợp đồng ở khu đó),
// thu hồi / xóa tủ. Người thuê quẹt thẻ + PIN ở máy quẹt => chỉ mở được đúng tủ của mình.

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/ParcelLockerAPI.dart';

import 'CardDialogs.dart';

class LockerScreen extends StatefulWidget {
  const LockerScreen({super.key});

  @override
  State<LockerScreen> createState() => _LockerScreenState();
}

class _LockerScreenState extends State<LockerScreen> {
  List<LockerItem> _items = const [];
  List<LockerPropertyOption> _options = const [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final r = await Future.wait([ParcelLockerAPI.list(), ParcelLockerAPI.options()]);
      if (!mounted) return;
      setState(() {
        _items = r[0] as List<LockerItem>;
        _options = r[1] as List<LockerPropertyOption>;
      });
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _add() async {
    await _load(); // danh sách người thuê / tủ mới nhất
    if (!mounted) return;
    if (_options.isEmpty) {
      CardDialogs.toast(context, 'Bạn chưa có khu trọ nào', error: true);
      return;
    }
    final r = await showDialog<({int propertyId, String number, int? tenantId})>(
      context: context,
      builder: (_) => _AddLockerDialog(options: _options, chuaCoTu: _chuaCoTu),
    );
    if (r == null || !mounted) return;
    try {
      await ParcelLockerAPI.create(r.propertyId, r.number, tenantId: r.tenantId);
      if (!mounted) return;
      CardDialogs.toast(context, 'Đã đăng ký tủ ${r.number.toUpperCase()}');
      _load();
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    }
  }

  /// Người thuê CHƯA có tủ ở khu này (mỗi người 1 dòng; [giu] = người đang giữ tủ đang sửa, vẫn hiện).
  List<LockerTenantOption> _chuaCoTu(int propertyId, {int? giu}) {
    final coTu = {for (final l in _items) if (l.propertyId == propertyId && l.tenantId != null) l.tenantId!};
    final daThem = <int>{};
    final opt = _options.where((o) => o.propertyId == propertyId).firstOrNull;
    return [
      for (final t in opt?.tenants ?? const <LockerTenantOption>[])
        if ((t.tenantId == giu || !coTu.contains(t.tenantId)) && daThem.add(t.tenantId)) t,
    ];
  }

  Future<void> _assign(LockerItem l) async {
    await _load(); // luôn lấy danh sách người thuê / tủ mới nhất
    if (!mounted) return;
    final tenants = _chuaCoTu(l.propertyId).where((t) => t.tenantId != l.tenantId).toList();
    final picked = await showDialog<int?>(
      context: context,
      builder: (ctx) => SimpleDialog(
        title: Text('Giao tủ ${l.lockerNumber}'),
        children: [
          if (tenants.isEmpty)
            const Padding(
                padding: EdgeInsets.all(16),
                child: Text('Không còn người thuê nào chưa có tủ ở khu này (hoặc khu chưa có hợp đồng hiệu lực)')),
          for (final t in tenants)
            SimpleDialogOption(
              onPressed: () => Navigator.pop(ctx, t.tenantId),
              child: Text('${t.fullName} – phòng ${t.roomNumber}'),
            ),
          if (l.tenantId != null)
            SimpleDialogOption(
              onPressed: () => Navigator.pop(ctx, -1),
              child: const Text('Thu hồi tủ (để trống)', style: TextStyle(color: Colors.red)),
            ),
        ],
      ),
    );
    if (picked == null || !mounted) return;
    try {
      await ParcelLockerAPI.assign(l.id, picked == -1 ? null : picked);
      if (!mounted) return;
      CardDialogs.toast(context, picked == -1 ? 'Đã thu hồi tủ ${l.lockerNumber}' : 'Đã giao tủ ${l.lockerNumber}');
      _load();
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    }
  }

  Future<void> _delete(LockerItem l) async {
    if (!await CardDialogs.confirm(context, 'Xóa tủ ${l.lockerNumber}', 'Tủ sẽ bị xóa khỏi khu trọ. Tiếp tục?')) return;
    try {
      await ParcelLockerAPI.delete(l.id);
      if (mounted) _load();
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: Colors.blueAccent,
        foregroundColor: Colors.white,
        title: const Text('Tủ bưu kiện'),
        actions: [IconButton(tooltip: 'Tải lại', icon: const Icon(Icons.refresh), onPressed: _loading ? null : _load)],
      ),
      floatingActionButton: FloatingActionButton.extended(
        heroTag: 'add-locker',
        onPressed: _loading ? null : _add,
        icon: const Icon(Icons.add),
        label: const Text('Đăng ký tủ'),
      ),
      body: Readable(maxWidth: Readable.page, child: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(child: Text(_error!))
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(12, 12, 12, 90),
                    children: [
                      const Padding(
                        padding: EdgeInsets.only(bottom: 8),
                        child: Text('Người thuê quẹt thẻ + PIN ở máy quẹt rồi bấm "Mở tủ nhận bưu kiện"; máy chỉ mở đúng tủ đã giao.',
                            style: TextStyle(color: Colors.blueGrey)),
                      ),
                      if (_items.isEmpty)
                        Padding(
                          padding: const EdgeInsets.only(top: 60),
                          child: Column(children: [
                            Icon(Icons.inventory_2_outlined, size: 56, color: Colors.blueGrey.shade200),
                            const SizedBox(height: 12),
                            const Text('Chưa có tủ nào', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
                            const SizedBox(height: 4),
                            Text('Bấm "Đăng ký tủ" để thêm tủ và giao cho người thuê',
                                style: TextStyle(color: Colors.grey.shade600)),
                          ]),
                        ),
                      for (final l in _items)
                        Card(
                          child: ListTile(
                            leading: CircleAvatar(
                              backgroundColor: l.tenantId == null ? Colors.grey.shade300 : Colors.indigo.shade100,
                              child: Text(l.lockerNumber, style: const TextStyle(fontSize: 12, fontWeight: FontWeight.bold)),
                            ),
                            title: Text('Tủ ${l.lockerNumber}'),
                            subtitle: Text('${l.propertyName}\n${l.tenantName == null ? 'Chưa giao – chạm để giao' : 'Giao cho ${l.tenantName}'}'),
                            isThreeLine: true,
                            onTap: () => _assign(l),
                            trailing: IconButton(
                              tooltip: 'Xóa tủ',
                              icon: const Icon(Icons.delete_outline, color: Colors.red),
                              onPressed: () => _delete(l),
                            ),
                          ),
                        ),
                    ],
                  ),
                )),
    );
  }
}

class _AddLockerDialog extends StatefulWidget {
  final List<LockerPropertyOption> options;
  final List<LockerTenantOption> Function(int propertyId) chuaCoTu; // chỉ người chưa có tủ

  const _AddLockerDialog({required this.options, required this.chuaCoTu});

  @override
  State<_AddLockerDialog> createState() => _AddLockerDialogState();
}

class _AddLockerDialogState extends State<_AddLockerDialog> {
  late LockerPropertyOption _prop = widget.options.first;
  final _number = TextEditingController();
  int? _tenantId;

  @override
  void dispose() {
    _number.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: const Text('Đăng ký tủ bưu kiện'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          DropdownButtonFormField<int>(
            initialValue: _prop.propertyId,
            decoration: const InputDecoration(labelText: 'Khu trọ'),
            items: [
              for (final o in widget.options) DropdownMenuItem(value: o.propertyId, child: Text(o.propertyName)),
            ],
            onChanged: (v) => setState(() {
              _prop = widget.options.firstWhere((o) => o.propertyId == v);
              _tenantId = null;
            }),
          ),
          TextField(
            controller: _number,
            textCapitalization: TextCapitalization.characters,
            maxLength: 10,
            decoration: const InputDecoration(labelText: 'Số tủ (VD: 01, A12)'),
          ),
          DropdownButtonFormField<int?>(
            key: ValueKey(_prop.propertyId),
            initialValue: _tenantId,
            isExpanded: true,
            decoration: const InputDecoration(labelText: 'Giao cho người thuê', helperText: 'Không bắt buộc, giao sau cũng được'),
            items: [
              const DropdownMenuItem<int?>(value: null, child: Text('— Để trống —')),
              for (final t in widget.chuaCoTu(_prop.propertyId))
                DropdownMenuItem<int?>(value: t.tenantId, child: Text('${t.fullName} – phòng ${t.roomNumber}', overflow: TextOverflow.ellipsis)),
            ],
            onChanged: (v) => setState(() => _tenantId = v),
          ),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(
            onPressed: () {
              final n = _number.text.trim();
              if (n.isEmpty) return;
              Navigator.pop(context, (propertyId: _prop.propertyId, number: n, tenantId: _tenantId));
            },
            child: const Text('Đăng ký'),
          ),
        ],
      );
}
