package main;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Đọc khóa bí mật theo thứ tự: -D&lt;sysProp&gt; &gt; biến môi trường &gt; file .env (tìm từ thư mục chạy đi lên).
 * Không có khóa => dừng ngay với hướng dẫn, thay vì chạy với khóa mặc định ai cũng biết.
 */
final class Secrets {
    private Secrets() {}

    static String get(String sysProp, String envKey) {
        String v = System.getProperty(sysProp);
        if (blank(v)) v = System.getenv(envKey);
        if (blank(v)) v = fromDotEnv(envKey);
        if (blank(v)) {
            throw new IllegalStateException("Thiếu khóa " + envKey
                    + " – ở thư mục gốc repo chạy: java tools/GenSecrets.java (hoặc truyền -D" + sysProp + "=...)");
        }
        return v.trim();
    }

    private static String fromDotEnv(String key) {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 5 && dir != null; i++, dir = dir.getParent()) {
            Path f = dir.resolve(".env");
            if (!Files.isRegularFile(f)) continue;
            try {
                for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                    if (line.startsWith(key + "=")) return line.substring(key.length() + 1);
                }
            } catch (IOException ignored) {
                // đọc lỗi => coi như không có
            }
        }
        return null;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
