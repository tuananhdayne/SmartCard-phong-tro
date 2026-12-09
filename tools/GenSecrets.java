import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sinh khóa bí mật cho toàn hệ thống vào file .env (KHÔNG commit) rồi phát khóa cho từng thành phần.
 *
 * Chạy ở thư mục gốc repo (Windows / Linux như nhau, cần JDK 17+):
 *     java tools/GenSecrets.java
 *
 *  - Chưa có .env  => sinh khóa mới ngẫu nhiên (SecureRandom).
 *  - Đã có .env    => GIỮ NGUYÊN (khóa AES mất là mất dữ liệu đã mã hóa), chỉ ghi lại các file dẫn xuất.
 *  - Ép sinh lại:   java tools/GenSecrets.java --force   (phải xóa DB + phát lại thẻ sau đó)
 *
 * File được ghi (đều nằm trong .gitignore):
 *     .env                              backend (spring.config.import), docker compose, Card Bridge
 *     mobile/dart_defines.json          flutter run --dart-define-from-file=dart_defines.json
 *     terminal/MayQuetThe/mayquet.json  máy quẹt thẻ (C#)
 */
public class GenSecrets {

    private static final SecureRandom RNG = new SecureRandom();

    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toAbsolutePath();
        if (!Files.isDirectory(root.resolve("backend")) || !Files.isDirectory(root.resolve("mobile"))) {
            System.err.println("Hãy chạy ở thư mục gốc repo:  java tools/GenSecrets.java");
            System.exit(1);
        }
        boolean force = args.length > 0 && args[0].equals("--force");
        Path envFile = root.resolve(".env");

        Map<String, String> env;
        if (Files.exists(envFile) && !force) {
            env = readEnv(envFile);
            System.out.println("Đã có .env – giữ nguyên khóa, chỉ cập nhật file dẫn xuất.");
            // .env cũ thiếu biến mới (vd. LANDLORD_*) => bổ sung, không đụng khóa đang có
            StringBuilder them = new StringBuilder();
            for (Map.Entry<String, String> kv : landlord().entrySet()) {
                if (!env.containsKey(kv.getKey())) {
                    env.put(kv.getKey(), kv.getValue());
                    them.append(kv.getKey()).append('=').append(kv.getValue()).append('\n');
                }
            }
            if (them.length() > 0) {
                Files.writeString(envFile, them.toString(), StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
                System.out.println("Bổ sung vào .env: " + them.toString().replaceAll("=[^\n]*", "").replace('\n', ' '));
            }
        } else {
            env = generate();
            Files.writeString(envFile, render(env), StandardCharsets.UTF_8);
            System.out.println((force ? "ĐÃ SINH LẠI" : "Đã sinh") + " khóa mới vào .env");
            if (force) System.out.println("  => Xóa DB (docker compose down -v) và phát lại thẻ: dữ liệu cũ không giải mã được nữa.");
        }

        Files.writeString(root.resolve("mobile/dart_defines.json"), """
                {
                  "KIOSK_ID": "%s",
                  "KIOSK_SECRET": "%s",
                  "RSA_PUBLIC_KEY": "%s"
                }
                """.formatted(env.get("KIOSK_ID"), env.get("KIOSK_SECRET"), env.get("RSA_PUBLIC_KEY")), StandardCharsets.UTF_8);

        Files.writeString(root.resolve("terminal/MayQuetThe/mayquet.json"), """
                {
                  "ServerUrl": "http://127.0.0.1:8080",
                  "BridgeUrl": "http://127.0.0.1:8088",
                  "TerminalId": "%s",
                  "TerminalSecret": "%s",
                  "BridgeSecret": "%s"
                }
                """.formatted(env.get("TERMINAL_ID"), env.get("TERMINAL_SECRET"), env.get("CARD_BRIDGE_TERMINAL_SECRET")),
                StandardCharsets.UTF_8);

        System.out.println("Đã ghi mobile/dart_defines.json và terminal/MayQuetThe/mayquet.json");
        System.out.println("Tài khoản chủ trọ: " + env.get("LANDLORD_EMAIL") + " / " + env.get("LANDLORD_PASSWORD"));
    }

    private static Map<String, String> generate() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048, RNG);
        KeyPair kp = g.generateKeyPair();
        Base64.Encoder b64 = Base64.getEncoder();

        Map<String, String> e = new LinkedHashMap<>();
        e.put("DB_PASSWORD", hex(16));
        e.put("JWT_SECRET", hex(48));
        e.put("RSA_PRIVATE_KEY", b64.encodeToString(kp.getPrivate().getEncoded())); // PKCS#8
        e.put("RSA_PUBLIC_KEY", b64.encodeToString(kp.getPublic().getEncoded()));   // X.509 – app Flutter
        e.put("AES_256_KEY", b64.encodeToString(bytes(32)));
        e.put("CARD_GATEWAY_SECRET", hex(32));          // server <-> Card Bridge
        e.put("CARD_BRIDGE_TERMINAL_SECRET", hex(32));  // máy quẹt <-> Card Bridge
        e.put("TERMINAL_ID", "MAY-QUET-01");
        e.put("TERMINAL_SECRET", hex(32));              // máy quẹt -> server
        e.put("KIOSK_ID", "KIOSK-APP-01");
        e.put("KIOSK_SECRET", hex(32));                 // app kiosk -> server
        e.put("PAYMENT_SEPAY_WEBHOOK_API_KEY", "");     // điền nếu dùng SePay thật
        e.putAll(landlord());
        return e;
    }

    /** Tài khoản chủ trọ đầu tiên – backend tạo khi DB chưa có chủ trọ (đăng ký qua app chỉ ra người thuê). */
    private static Map<String, String> landlord() {
        Map<String, String> e = new LinkedHashMap<>();
        e.put("LANDLORD_EMAIL", "chutro@qlpt.local");
        e.put("LANDLORD_PASSWORD", "Ct@" + hex(6));
        return e;
    }

    private static String render(Map<String, String> e) {
        StringBuilder sb = new StringBuilder("""
                # KHÓA BÍ MẬT – sinh bởi: java tools/GenSecrets.java
                # KHÔNG commit file này. Mất AES_256_KEY = mất dữ liệu đã mã hóa trong DB.
                """);
        e.forEach((k, v) -> sb.append(k).append('=').append(v).append('\n'));
        return sb.toString();
    }

    static Map<String, String> readEnv(Path f) throws Exception {
        Map<String, String> m = new LinkedHashMap<>();
        for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
            line = line.trim();
            int i = line.indexOf('=');
            if (line.isEmpty() || line.startsWith("#") || i < 1) continue;
            m.put(line.substring(0, i).trim(), line.substring(i + 1).trim());
        }
        return m;
    }

    private static byte[] bytes(int n) {
        byte[] b = new byte[n];
        RNG.nextBytes(b);
        return b;
    }

    private static String hex(int n) {
        return HexFormat.of().formatHex(bytes(n));
    }
}
