// Đường dẫn: lib/Source/scr/HomePage/landlady/SmartCard/SharedItemScreen.dart
//
// ĐỒ CHO MƯỢN (chủ trọ): thêm / sửa / xóa vật dụng dùng chung từng khu trọ, xem ai đang mượn.
// Người thuê mượn / trả ở máy quẹt bằng cách CHỌN trong danh sách này (thẻ + PIN).

import 'package:flutter/material.dart';
import 'package:qlpt_frontend/Source/scr/widgets/Readable.dart';
import 'package:flutter/services.dart';
import 'package:qlpt_frontend/Source/api/SmartCard/SharedItemAPI.dart';

import 'CardDialogs.dart';

class SharedItemScreen extends StatefulWidget {
  const SharedItemScreen({super.key});

  @override
  State<SharedItemScreen> createState() => _SharedItemScreenState();
}

class _SharedItemScreenState extends State<SharedItemScreen> {
  List<SharedItemGroup> _groups = const [];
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
      final g = await SharedItemAPI.list();
      if (mounted) setState(() => _groups = g);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _run(Future<void> Function() job, String ok) async {
    try {
      await job();
      if (!mounted) return;
      CardDialogs.toast(context, ok);
      await _load();
    } catch (e) {
      if (mounted) CardDialogs.toast(context, e.toString(), error: true);
    }
  }

  Future<void> _add([SharedItemGroup? group]) async {
    if (_groups.isEmpty) {
      CardDialogs.toast(context, 'Bạn chưa có khu trọ nào', error: true);
      return;
    }
    final r = await showDialog<({int propertyId, String name, int quantity})>(
      context: context,
      builder: (_) => _ItemDialog(groups: _groups, propertyId: group?.propertyId ?? _groups.first.propertyId),
    );
    if (r == null) return;
    await _run(() => SharedItemAPI.create(r.propertyId, r.name, r.quantity), 'Đã thêm "${r.name}"');
  }

  Future<void> _edit(SharedItem it) async {
    final r = await showDialog<({int propertyId, String name, int quantity})>(
      context: context,
      builder: (_) => _ItemDialog(item: it),
    );
    if (r == null) return;
    await _run(() => SharedItemAPI.update(it.id, name: r.name, quantity: r.quantity), 'Đã lưu "${r.name}"');
  }

  Future<void> _delete(SharedItem it) async {
    if (it.borrowed > 0) {
      CardDialogs.toast(context, '"${it.name}" đang được mượn (${it.borrowed}) – chờ trả hết rồi mới xóa', error: true);
      return;
    }
    if (!await CardDialogs.confirm(context, 'Xóa vật dụng?',
        'Xóa "${it.name}" khỏi danh sách cho mượn? Lịch sử mượn cũ vẫn được giữ.')) {
      return;
    }
    await _run(() => SharedItemAPI.delete(it.id), 'Đã xóa "${it.name}"');
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Đồ cho mượn'), actions: [
          IconButton(tooltip: 'Tải lại', icon: const Icon(Icons.refresh), onPressed: _load),
        ]),
        floatingActionButton: FloatingActionButton.extended(
          heroTag: 'add-shared-item',
          onPressed: _loading ? null : () => _add(),
          icon: const Icon(Icons.add),
          label: const Text('Thêm đồ'),
        ),
        body: Readable(maxWidth: Readable.page, child: _loading
            ? const Center(child: CircularProgressIndicator())
            : _error != null
                ? Center(child: Text(_error!, style: const TextStyle(color: Colors.red)))
                : RefreshIndicator(
                    onRefresh: _load,
                    child: ListView(
                      padding: const EdgeInsets.only(bottom: 88),
                      children: [
                        const Padding(
                          padding: EdgeInsets.fromLTRB(16, 12, 16, 4),
                          child: Text('Người thuê quẹt thẻ + PIN ở cây quẹt, chọn đồ trong danh sách để mượn / trả.',
                              style: TextStyle(fontSize: 12, color: Colors.grey)),
                        ),
                        for (final g in _groups) _group(g),
                      ],
                    ),
                  )),
      );

  Widget _group(SharedItemGroup g) => Card(
        margin: const EdgeInsets.fromLTRB(12, 8, 12, 4),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          ListTile(
            leading: const Icon(Icons.apartment, color: Colors.indigo),
            title: Text(g.propertyName, style: const TextStyle(fontWeight: FontWeight.bold)),
            subtitle: Text('${g.items.length} vật dụng'),
            trailing: IconButton(tooltip: 'Thêm đồ cho khu này', icon: const Icon(Icons.add_circle_outline), onPressed: () => _add(g)),
          ),
          const Divider(height: 1),
          if (g.items.isEmpty)
            const Padding(padding: EdgeInsets.all(16), child: Text('Chưa có đồ cho mượn', style: TextStyle(color: Colors.grey))),
          for (final it in g.items) _item(it),
        ]),
      );

  Widget _item(SharedItem it) => ExpansionTile(
        leading: CircleAvatar(
          backgroundColor: it.available > 0 ? Colors.teal.shade50 : Colors.orange.shade50,
          child: Text('${it.available}', style: TextStyle(color: it.available > 0 ? Colors.teal : Colors.orange)),
        ),
        title: Text(it.name),
        subtitle: Text('Còn ${it.available} / ${it.quantity}${it.borrowed > 0 ? ' • đang mượn ${it.borrowed}' : ''}'),
        trailing: Row(mainAxisSize: MainAxisSize.min, children: [
          IconButton(tooltip: 'Sửa', icon: const Icon(Icons.edit), onPressed: () => _edit(it)),
          IconButton(tooltip: 'Xóa', icon: const Icon(Icons.delete_outline, color: Colors.red), onPressed: () => _delete(it)),
        ]),
        children: [
          if (it.borrowers.isEmpty)
            const ListTile(dense: true, title: Text('Không ai đang mượn', style: TextStyle(color: Colors.grey))),
          for (final b in it.borrowers)
            ListTile(
              dense: true,
              leading: const Icon(Icons.person, size: 20),
              title: Text('${b.holderName ?? '—'}${b.roomNumber == null ? '' : ' – phòng ${b.roomNumber}'}'),
              subtitle: Text('Mượn lúc ${b.borrowedAt ?? '—'}'),
            ),
        ],
      );
}

/// Thêm (chọn khu trọ) hoặc sửa (tên, số lượng) 1 vật dụng.
class _ItemDialog extends StatefulWidget {
  final List<SharedItemGroup> groups;
  final int? propertyId;
  final SharedItem? item;

  const _ItemDialog({this.groups = const [], this.propertyId, this.item});

  @override
  State<_ItemDialog> createState() => _ItemDialogState();
}

class _ItemDialogState extends State<_ItemDialog> {
  late final TextEditingController _name = TextEditingController(text: widget.item?.name ?? '');
  late final TextEditingController _qty = TextEditingController(text: '${widget.item?.quantity ?? 1}');
  late int? _propertyId = widget.propertyId;
  String? _error;

  @override
  void dispose() {
    _name.dispose();
    _qty.dispose();
    super.dispose();
  }

  void _submit() {
    final name = _name.text.trim();
    final q = int.tryParse(_qty.text) ?? 0;
    final minQ = widget.item?.borrowed ?? 0;
    if (name.isEmpty) return setState(() => _error = 'Nhập tên vật dụng');
    if (q < 1 || q > 999) return setState(() => _error = 'Số lượng từ 1 đến 999');
    if (q < minQ) return setState(() => _error = 'Đang có $minQ lượt mượn – số lượng không được nhỏ hơn $minQ');
    Navigator.pop(context, (propertyId: _propertyId ?? 0, name: name, quantity: q));
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text(widget.item == null ? 'Thêm đồ cho mượn' : 'Sửa "${widget.item!.name}"'),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            if (widget.item == null)
              DropdownButtonFormField<int>(
                initialValue: _propertyId,
                decoration: const InputDecoration(labelText: 'Khu trọ', prefixIcon: Icon(Icons.apartment)),
                items: [for (final g in widget.groups) DropdownMenuItem(value: g.propertyId, child: Text(g.propertyName))],
                onChanged: (v) => setState(() => _propertyId = v),
              ),
            TextField(
              controller: _name,
              autofocus: true,
              maxLength: 80,
              decoration: const InputDecoration(labelText: 'Tên vật dụng', hintText: 'VD Thang nhôm', prefixIcon: Icon(Icons.inventory_2)),
            ),
            TextField(
              controller: _qty,
              keyboardType: TextInputType.number,
              inputFormatters: [FilteringTextInputFormatter.digitsOnly],
              maxLength: 3,
              decoration: InputDecoration(labelText: 'Số lượng', prefixIcon: const Icon(Icons.numbers), errorText: _error, counterText: ''),
              onSubmitted: (_) => _submit(),
            ),
          ]),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(onPressed: _submit, child: Text(widget.item == null ? 'Thêm' : 'Lưu')),
        ],
      );
}
