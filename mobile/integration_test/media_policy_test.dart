// KIỂM TRA CHỨC NĂNG chính sách lưu ảnh trên máy (lib/Source/cache/MediaCachePolicy.dart).
// Không phải bài đo hiệu năng: chỉ kiểm tra đúng/sai 3 luật, bằng cách "tua nhanh" đồng hồ của chính sách.
//   1. Ảnh giữ tối đa 90 ngày kể từ lúc tải về.
//   2. Phòng đổi chủ: ảnh của chủ cũ (CCCD, ảnh thẻ...) bị xóa sau 30 ngày, ảnh chủ mới giữ nguyên.
//   3. Có phiên bản mới thì bản cũ cùng nhóm bị xóa ngay.
// Chạy:  flutter test integration_test/media_policy_test.dart -d <máy>
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:qlpt_frontend/Source/cache/AppCacheManager.dart';
import 'package:qlpt_frontend/Source/cache/MediaCachePolicy.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  final cm = AppCacheManager.instance;
  final realNow = DateTime.now();
  final tag = 'policytest-${realNow.millisecondsSinceEpoch}';
  // File nhỏ chỉ để có 1 file thật trong thư mục cache của app (không liên quan dữ liệu đo).
  final bytes = Uint8List.fromList(List.filled(256, 7));
  const room = 990001; // id phòng không tồn tại -> không đụng dữ liệu thật

  Future<bool> onDisk(String k) async => await cm.getFileFromCache(k) != null;
  Future<void> put(String k, MediaCacheTag t) async {
    await cm.putFile('https://policy.test/$k', bytes, key: k, fileExtension: 'jpg');
    await MediaCachePolicy.track(k, t);
  }

  tearDown(() => MediaCachePolicy.clock = DateTime.now);

  testWidgets('Ảnh quá 90 ngày bị xóa, 89 ngày vẫn giữ', (_) async {
    final k = '$tag-90d';
    await put(k, const MediaCacheTag());
    MediaCachePolicy.clock = () => realNow.add(const Duration(days: 89));
    await MediaCachePolicy.runCleanupNow();
    expect(await onDisk(k), isTrue);
    MediaCachePolicy.clock = () => realNow.add(const Duration(days: 91));
    await MediaCachePolicy.runCleanupNow();
    expect(await onDisk(k), isFalse);
    expect(await MediaCachePolicy.isTracked(k), isFalse);
  });

  testWidgets('Đổi chủ: ảnh chủ cũ bị xóa sau 30 ngày, ảnh chủ mới giữ', (_) async {
    MediaCachePolicy.clock = () => realNow;
    final oldImg = '$tag-cccd-owner1', newImg = '$tag-cccd-owner2';
    await MediaCachePolicy.onRoomOwner(roomId: room, currentOwnerId: 1);
    await put(oldImg, const MediaCacheTag(group: 'cccd:1', ownerId: 1, roomId: room));
    await MediaCachePolicy.onRoomOwner(roomId: room, currentOwnerId: 2, previousOwnerId: 1, ownerChangedAt: realNow);
    await put(newImg, const MediaCacheTag(group: 'cccd:2', ownerId: 2, roomId: room));
    MediaCachePolicy.clock = () => realNow.add(const Duration(days: 29));
    await MediaCachePolicy.runCleanupNow();
    expect(await onDisk(oldImg), isTrue, reason: '29 ngày: chưa được xóa');
    MediaCachePolicy.clock = () => realNow.add(const Duration(days: 31));
    await MediaCachePolicy.runCleanupNow();
    expect(await onDisk(oldImg), isFalse, reason: '31 ngày: phải xóa ảnh chủ cũ');
    expect(await onDisk(newImg), isTrue, reason: 'ảnh chủ mới không được xóa');
    await cm.removeFile(newImg);
  });

  testWidgets('Phiên bản mới về thì bản cũ bị xóa ngay', (_) async {
    MediaCachePolicy.clock = () => realNow;
    final v1 = '$tag-photo:v1', v2 = '$tag-photo:v2';
    await put(v1, MediaCacheTag(group: '$tag-photo'));
    await put(v2, MediaCacheTag(group: '$tag-photo'));
    expect(await onDisk(v1), isFalse);
    expect(await onDisk(v2), isTrue);
    await cm.removeFile(v2);
  });
}
