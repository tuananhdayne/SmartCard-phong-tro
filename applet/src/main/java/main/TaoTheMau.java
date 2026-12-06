package main;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * SẢN XUẤT SẴN THẺ TEST: the_1.the, the_2.the, the_3.the (mỗi thẻ 1 file, 1 chip riêng, cặp khóa RSA riêng).
 * Thẻ ra lò còn TRẮNG (PIN sản xuất 2703); chủ trọ cấp thẻ thì server mới ghi khóa, thông tin, PIN ngẫu nhiên.
 * File đã có thì giữ nguyên (không ghi đè thẻ đang dùng).
 *
 * Chạy: gradlew :applet:taoTheMau -Dbridge.card.dir=D:\...\the_ao   (mặc định 3 thẻ)
 */
public final class TaoTheMau {

    private TaoTheMau() {}

    public static void main(String[] args) throws Exception {
        Path dir = Paths.get(System.getProperty("bridge.card.dir", "the_ao")).toAbsolutePath();
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 3;
        System.out.println("Kho thẻ: " + dir);
        for (int i = 1; i <= n; i++) {
            Path f = dir.resolve("the_" + i + ".the");
            System.out.println("  the_" + i + " -> UID " + CardService.sanXuatThe(f));
        }
    }
}
