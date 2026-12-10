package com.example.QLPT.TheThongMinh;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.*;
import java.util.*;
import java.sql.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * TEST TOÀN HỆ THỐNG THẺ: app (HTTP, handshake RSA + JWT) -> Spring Boot :8080 -> Card Bridge :8088 -> chip jCardSim.
 * Cần đang chạy: PostgreSQL, backend (run_backend.bat), bridge (gradlew :applet:runBridge hoặc runTerminal).
 * Chạy:  mvnw test -Dtest=CardSystemE2ETest -De2e=true
 * Tự tạo dữ liệu riêng (*@e2e.test, phòng E2E-10x) và tự xóa sau khi chạy – không đụng dữ liệu thật.
 */
@EnabledIfSystemProperty(named = "e2e", matches = "true")
class CardSystemE2ETest {
    static final String API = System.getProperty("e2e.api", "http://localhost:8080"), BRIDGE = "http://127.0.0.1:8088";
    static String GW_SECRET; // CARD_GATEWAY_SECRET trong .env
    static final ObjectMapper OM = new ObjectMapper();
    static final HttpClient HTTP = HttpClient.newHttpClient();
    static PublicKey handshakeKey;
    static int pass, fail;
    static String section = "";
    static final List<String> failures = new ArrayList<>();

    record Res(int status, JsonNode json, String raw) {
        String msg() { return json != null && json.has("message") ? json.get("message").asText() : raw; }
        JsonNode get(String f) { return json == null ? OM.missingNode() : json.path(f); }
    }

    static void sec(String s) { section = s; System.out.println("\n=== " + s + " ==="); }

    static void check(String name, boolean ok, Object detail) {
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  -> " + detail));
        if (ok) pass++; else { fail++; failures.add(section + " / " + name + " -> " + detail); }
    }

    static void check(String name, boolean ok) { check(name, ok, ""); }

    // ============================ HTTP ============================
    static String handshake() throws Exception {
        Cipher c = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        c.init(Cipher.ENCRYPT_MODE, handshakeKey);
        return Base64.getEncoder().encodeToString(c.doFinal(String.valueOf(System.currentTimeMillis()).getBytes()));
    }

    static Res call(String method, String path, String token, Object body, boolean withHandshake) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(API + path));
        if (withHandshake) b.header("X-App-RSA-Payload", handshake());
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (body == null) b.method(method, HttpRequest.BodyPublishers.noBody());
        else b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(OM.writeValueAsString(body)));
        return parse(HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    static Res call(String method, String path, String token, Object body) throws Exception {
        return call(method, path, token, body, true);
    }

    static Res parse(HttpResponse<String> r) {
        JsonNode j = null;
        try { j = OM.readTree(r.body()); } catch (Exception ignored) { }
        return new Res(r.statusCode(), j, r.body());
    }

    static Res issue(String token, long roomId, byte[] jpeg) throws Exception {
        String boundary = "----e2e" + System.nanoTime();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"data\"\r\nContent-Type: application/json\r\n\r\n"
                + "{\"roomId\":" + roomId + "}\r\n").getBytes());
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").getBytes());
        out.write(jpeg);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes());
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + "/api/landlady/cards/issue"))
                .header("X-App-RSA-Payload", handshake()).header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
        return parse(HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    static boolean near(Color a, Color b) {
        return Math.abs(a.getRed() - b.getRed()) + Math.abs(a.getGreen() - b.getGreen()) + Math.abs(a.getBlue() - b.getBlue()) < 90;
    }

    static Res callMultipartPhoto(String token, long cardId, byte[] jpeg, String pin) throws Exception {
        String boundary = "----e2e" + System.nanoTime();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (pin != null) out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"pin\"\r\n\r\n" + pin + "\r\n").getBytes());
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"b.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").getBytes());
        out.write(jpeg);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes());
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + "/api/landlady/cards/" + cardId + "/photo"))
                .header("X-App-RSA-Payload", handshake()).header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
        return parse(HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    static Res gateway(String path, Object body, String secret) throws Exception {
        byte[] b = OM.writeValueAsBytes(body);
        long ts = System.currentTimeMillis();
        String canonical = ts + "\nPOST\n" + path + "\n" + HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + path)).header("Content-Type", "application/json")
                .header("X-Gateway-Id", "E2E-GATE").header("X-Gateway-Timestamp", String.valueOf(ts)).header("X-Gateway-Signature", sig)
                .POST(HttpRequest.BodyPublishers.ofByteArray(b)).build();
        return parse(HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /** Request của MÁY QUẸT: ký HMAC như thiết bị thật (GET/POST). */
    static HttpRequest terminalReq(String method, String path, Object body, String secret) throws Exception {
        String full = "/api/card-gateway/terminal" + path;
        byte[] b = body == null ? new byte[0] : OM.writeValueAsBytes(body);
        long ts = System.currentTimeMillis();
        String canonical = ts + "\n" + method + "\n" + full + "\n" + HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(API + full)).header("X-Gateway-Id", "MAY-QUET-01")
                .header("X-Gateway-Timestamp", String.valueOf(ts)).header("X-Gateway-Signature", sig);
        if (body == null) rb.GET();
        else rb.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(b));
        return rb.build();
    }

    /** Khóa HMAC của máy quẹt (đọc từ application.properties). */
    static String TSEC;
    /** Khóa HMAC của máy kiosk KIOSK-APP-01. */
    static String KSEC;

    /** Gọi API kiosk: ký HMAC bằng khóa riêng của máy kiosk (kèm handshake như app). */
    static Res kiosk(String method, String path, Object body) throws Exception {
        byte[] b = body == null ? new byte[0] : OM.writeValueAsBytes(body);
        long ts = System.currentTimeMillis();
        String canonical = ts + "\n" + method + "\n" + path + "\n" + HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(KSEC.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(API + path)).header("X-Gateway-Id", "KIOSK-APP-01")
                .header("X-Gateway-Timestamp", String.valueOf(ts))
                .header("X-Gateway-Signature", Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8))))
                .header("X-App-RSA-Payload", handshake());
        if (body == null) rb.GET();
        else rb.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(b));
        return send(rb.build());
    }

    /** Gọi API máy quẹt – nơi DUY NHẤT người thuê mở cổng / tủ / mượn-trả / thanh toán. */
    static Res term(String method, String path, Object body) throws Exception {
        return send(terminalReq(method, path, body, TSEC));
    }

    static Res send(HttpRequest req) throws Exception {
        return parse(HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    static String login(String email) throws Exception {
        Res r = call("POST", "/api/auth/login", null, Map.of("email", email, "password", "Test@123456"));
        if (r.status() != 200) throw new IllegalStateException("Login " + email + " lỗi: " + r.raw());
        return r.get("token").asText();
    }

    static byte[] photo(Color c) throws Exception {
        BufferedImage img = new BufferedImage(300, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(c); g.fillRect(0, 0, 300, 400);
        g.setColor(Color.WHITE); g.fillOval(90, 60, 120, 150); g.fillRect(60, 230, 180, 170);
        g.dispose();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", o);
        return o.toByteArray();
    }

    static Connection db;

    static String psql(String sql) throws Exception {
        try (Statement st = db.createStatement()) {
            if (!st.execute(sql)) return "";
            try (ResultSet rs = st.getResultSet()) {
                return rs.next() ? String.valueOf(rs.getString(1)) : "";
            }
        }
    }

    /** Biến môi trường, nếu không có thì đọc file .env ở thư mục gốc repo. */
    static String env(String key) throws Exception {
        String v = System.getenv(key);
        if (v != null && !v.isBlank()) return v;
        for (Path f : List.of(Path.of(".env"), Path.of("../.env"))) {
            if (!Files.exists(f)) continue;
            for (String line : Files.readAllLines(f)) {
                if (line.startsWith(key + "=")) return line.substring(key.length() + 1).trim();
            }
        }
        throw new IllegalStateException("Thiếu " + key + " – chạy: java tools/GenSecrets.java");
    }

    static String prop(String props, String key) {
        return props.lines().filter(l -> l.startsWith(key + "=")).findFirst().orElseThrow().split("=", 2)[1].trim();
    }

    static final String[] E2E_EMAILS = {"landlord@e2e.test", "tenant1@e2e.test", "tenant2@e2e.test", "tenant3@e2e.test"};

    /**
     * Ký số các tài khoản E2E bằng đúng khóa ký dữ liệu của server (thư mục keys/, cùng thư mục làm việc backend),
     * giống như server tự ký khi lưu qua JPA.
     */
    static void kyLaiNguoiDung() throws Exception {
        enc("x"); // nạp khóa AES (khóa bí mật ký dữ liệu được mã hóa bằng nó)
        new com.example.QLPT.security_ATBM.ChuKySo.KyDuLieu(new com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data(), "keys");
        for (String email : E2E_EMAILS) {
            try (var ps = db.prepareStatement("SELECT password,full_name,phone_number,identity_number,role,status FROM users WHERE email=?")) {
                ps.setString(1, enc(email));
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) continue;
                    var dec = (java.util.function.Function<String, String>) com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data::decrypt;
                    var u = com.example.QLPT.Enity.User.builder().email(email).password(rs.getString(1))
                            .fullName(dec.apply(rs.getString(2))).phoneNumber(dec.apply(rs.getString(3)))
                            .identityNumber(rs.getString(4) == null ? null : dec.apply(rs.getString(4)))
                            .role(com.example.QLPT.Enity.Enum.Enum.Role.valueOf(rs.getString(5)))
                            .status(com.example.QLPT.Enity.Enum.Enum.UserStatus.valueOf(rs.getString(6))).build();
                    try (var up = db.prepareStatement("UPDATE users SET chu_ky=? WHERE email=?")) {
                        up.setString(1, com.example.QLPT.security_ATBM.ChuKySo.KyDuLieu.ky(u));
                        up.setString(2, enc(email));
                        up.executeUpdate();
                    }
                }
            }
        }
    }

    /** Email mã hóa AES cố định đúng như server (khóa AES_256_KEY trong .env). */
    static String enc(String email) throws Exception {
        new com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data().setKey(env("AES_256_KEY"));
        return new com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Email().convertToDatabaseColumn(email);
    }

    static void maHoaEmail(Statement st) throws Exception {
        for (String e : E2E_EMAILS) st.executeUpdate("UPDATE users SET email='" + enc(e) + "' WHERE email='" + e + "'");
    }

    static void giaiMaEmail(Statement st) throws Exception {
        for (String e : E2E_EMAILS) st.executeUpdate("UPDATE users SET email='" + e + "' WHERE email='" + enc(e) + "'");
    }

    static final String SEED = """
WITH ll AS (
  INSERT INTO users(email,password,full_name,phone_number,role,status,created_at,updated_at)
  VALUES ('landlord@e2e.test','$2a$10$YeSoNDdaNBOG6uEtCF/42ef5ZdTtBS/zlRZZsOIT3fo3LE6WaLiRC','Chu Tro E2E','0900000000','LANDLORD','ACTIVE',now(),now()) RETURNING id),
p AS (INSERT INTO properties(name,address,billing_day,payment_deadline_day,created_at,updated_at,landlord_id)
  SELECT '[E2E-TEST] Khu tro','1 Test',5,10,now(),now(),id FROM ll RETURNING id)
INSERT INTO rooms(room_number,area,base_price,max_capacity,status,created_at,updated_at,property_id)
  SELECT 'E2E-10'||g, 20, 3000000, 2, 'RENTED', now(), now(), p.id FROM p, generate_series(1,3) g;
INSERT INTO users(email,password,full_name,phone_number,role,status,created_at,updated_at)
  SELECT 'tenant'||g||'@e2e.test','$2a$10$YeSoNDdaNBOG6uEtCF/42ef5ZdTtBS/zlRZZsOIT3fo3LE6WaLiRC','Nguoi Thue '||g,'09111111'||g,'TENANT','ACTIVE',now(),now() FROM generate_series(1,3) g;
INSERT INTO tenant_profiles(user_id,date_of_birth,created_at,updated_at)
  SELECT id, DATE '2000-01-01' + (id % 300)::int, now(), now() FROM users WHERE email LIKE 'tenant%@e2e.test';
INSERT INTO contracts(room_id,tenant_id,start_date,end_date,status,deposit_amount,deposit_status,created_at,updated_at)
  SELECT r.id, u.id, current_date - 30, current_date + 365, 'ACTIVE', 3000000, 'PAID', now(), now()
  FROM rooms r JOIN users u ON u.email = 'tenant'||right(r.room_number,1)||'@e2e.test'
  WHERE r.room_number LIKE 'E2E-10%';
            """;

    static final String CLEANUP = """
DELETE FROM item_loans        WHERE card_id IN (SELECT s.id FROM smart_cards s JOIN rooms r ON r.id=s.room_id WHERE r.room_number LIKE 'E2E-%')
                                 OR item_id IN (SELECT id FROM shared_items WHERE property_id IN (SELECT id FROM properties WHERE name = '[E2E-TEST] Khu tro'));
DELETE FROM shared_items      WHERE property_id IN (SELECT id FROM properties WHERE name = '[E2E-TEST] Khu tro');
DELETE FROM card_transactions WHERE card_id IN (SELECT s.id FROM smart_cards s JOIN rooms r ON r.id=s.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM card_access_logs  WHERE card_id IN (SELECT s.id FROM smart_cards s JOIN rooms r ON r.id=s.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM smart_card_keys   WHERE card_uid IN (SELECT s.card_uid FROM smart_cards s JOIN rooms r ON r.id=s.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM smart_cards       WHERE room_id IN (SELECT id FROM rooms WHERE room_number LIKE 'E2E-%');
DELETE FROM payments          WHERE invoice_id IN (SELECT i.id FROM invoices i JOIN contracts c ON c.id=i.contract_id JOIN rooms r ON r.id=c.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM invoice_details   WHERE invoice_id IN (SELECT i.id FROM invoices i JOIN contracts c ON c.id=i.contract_id JOIN rooms r ON r.id=c.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM invoices          WHERE contract_id IN (SELECT c.id FROM contracts c JOIN rooms r ON r.id=c.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM roommates         WHERE contract_id IN (SELECT c.id FROM contracts c JOIN rooms r ON r.id=c.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM contract_histories WHERE contract_id IN (SELECT c.id FROM contracts c JOIN rooms r ON r.id=c.room_id WHERE r.room_number LIKE 'E2E-%');
DELETE FROM contracts         WHERE room_id IN (SELECT id FROM rooms WHERE room_number LIKE 'E2E-%');
DELETE FROM room_services     WHERE room_id IN (SELECT id FROM rooms WHERE room_number LIKE 'E2E-%');
DELETE FROM utility_readings  WHERE room_id IN (SELECT id FROM rooms WHERE room_number LIKE 'E2E-%');
DELETE FROM room_status_histories WHERE room_id IN (SELECT id FROM rooms WHERE room_number LIKE 'E2E-%');
DELETE FROM tenant_histories  WHERE room_id IN (SELECT id FROM rooms WHERE room_number LIKE 'E2E-%');
DELETE FROM incidents         WHERE room_id IN (SELECT id FROM rooms WHERE room_number LIKE 'E2E-%');
DELETE FROM rooms             WHERE room_number LIKE 'E2E-%';
DELETE FROM parcel_lockers    WHERE property_id IN (SELECT id FROM properties WHERE name = '[E2E-TEST] Khu tro');
DELETE FROM properties        WHERE name = '[E2E-TEST] Khu tro';
DELETE FROM tenant_profiles   WHERE user_id IN (SELECT id FROM users WHERE email LIKE '%@e2e.test');
DELETE FROM notifications     WHERE user_id IN (SELECT id FROM users WHERE email LIKE '%@e2e.test');
DELETE FROM system_audit_logs WHERE user_id IN (SELECT id FROM users WHERE email LIKE '%@e2e.test');
DELETE FROM users             WHERE email LIKE '%@e2e.test';
            """;

    static long[] rooms;

    @BeforeAll
    static void setUpData() throws Exception {
        GW_SECRET = env("CARD_GATEWAY_SECRET");
        String props = Files.readString(Path.of("src/main/resources/application.properties"));
        db = DriverManager.getConnection(prop(props, "spring.datasource.url"), prop(props, "spring.datasource.username"),
                env("DB_PASSWORD"));
        try (Statement st = db.createStatement()) {
            giaiMaEmail(st);       // email server lưu dạng AES cố định -> đưa về dạng thô để CLEANUP/SEED khớp
            st.execute(CLEANUP);   // dọn lần chạy trước (nếu bị ngắt giữa chừng)
            st.execute(SEED);
            maHoaEmail(st);        // như server: login tìm theo email đã mã hóa
            kyLaiNguoiDung();      // dòng chèn bằng SQL chưa có chữ ký số => server coi là bị sửa, khóa đăng nhập
            List<Long> ids = new ArrayList<>();
            try (ResultSet rs = st.executeQuery("SELECT id FROM rooms WHERE room_number LIKE 'E2E-10%' ORDER BY room_number")) {
                while (rs.next()) ids.add(rs.getLong(1));
            }
            rooms = ids.stream().mapToLong(Long::longValue).toArray();
        }
    }

    @AfterAll
    static void cleanUpData() throws Exception {
        if (db == null) return;
        List<Long> cardIds = new ArrayList<>();
        try (Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT s.id FROM smart_cards s JOIN rooms r ON r.id = s.room_id WHERE r.room_number LIKE 'E2E-%'")) {
            while (rs.next()) cardIds.add(rs.getLong(1));
        }
        try (Statement st = db.createStatement()) { giaiMaEmail(st); }
        List<Long> userIds = new ArrayList<>();
        try (Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT id FROM users WHERE email LIKE '%@e2e.test'")) {
            while (rs.next()) userIds.add(rs.getLong(1));
        }
        try (Statement st = db.createStatement()) { st.execute(CLEANUP); }
        for (Long id : userIds) {   // ảnh chân dung test trong storage/users/{id}
            Path dir = Path.of("storage", "users", String.valueOf(id));
            if (Files.isDirectory(dir)) try (var files = Files.list(dir)) { for (Path f : files.toList()) Files.delete(f); }
            Files.deleteIfExists(dir);
        }
        for (Long id : cardIds) {   // ảnh thẻ test trong storage/cards/{id}
            Path dir = Path.of("storage", "cards", String.valueOf(id));
            if (Files.isDirectory(dir)) try (var files = Files.list(dir)) { for (Path f : files.toList()) Files.delete(f); }
            Files.deleteIfExists(dir);
        }
        db.close();
    }

    static String tenantOtp(String tenantToken, String requestId) throws Exception {
        Res r = call("GET", "/api/tenant/card/otp", tenantToken, null);
        for (JsonNode n : r.json()) if (n.path("requestId").asText().equals(requestId)) return n.path("code").asText();
        throw new IllegalStateException("Người thuê không thấy OTP: " + r.raw());
    }

    /** Người thuê nhận PIN ngẫu nhiên lúc cấp thẻ rồi tự đổi sang PIN của mình (dùng 2703 cho các bước sau). */
    static Res adoptPin(String tenantToken, Res issued) throws Exception {
        String initial = issued.get("initialPin").asText();
        return call("POST", "/api/tenant/card/pin/change", tenantToken, Map.of("oldPin", initial, "newPin", "2703"));
    }

    /** Lệnh tới ĐẦU ĐỌC CỦA CÂY QUẸT (bridge), ký HMAC như thiết bị. */
    static Res bridge(String path, Object body) throws Exception {
        byte[] b = OM.writeValueAsBytes(body);
        long ts = System.currentTimeMillis();
        String canonical = ts + "\nPOST\n" + path + "\n" + HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(GW_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        HttpRequest req = HttpRequest.newBuilder(URI.create(BRIDGE + path)).header("Content-Type", "application/json")
                .header("X-Gateway-Id", "E2E-NGUOI-DUNG").header("X-Gateway-Timestamp", String.valueOf(ts)).header("X-Gateway-Signature", sig)
                .POST(HttpRequest.BodyPublishers.ofByteArray(b)).build();
        return parse(HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /** Người dùng cắm THẺ CỨNG (đã có) vào khe đầu đọc của cây quẹt. */
    static Res insert(String ll, String uid) throws Exception {
        bridge("/bridge/reader/eject", Map.of());
        return bridge("/bridge/reader/insert", Map.of("slot", uid));
    }

    /** Lấy 1 thẻ TRẮNG mới (như mua thẻ mới) và cắm vào cây – trước khi chủ trọ cấp thẻ. */
    static Res blank() throws Exception {
        return bridge("/bridge/reader/new-card", Map.of());
    }

    // ============================ KỊCH BẢN ============================
    @Test
    void toanBoChucNangVaBaoMatThe() throws Exception {
        // Khóa không còn trong application.properties: đọc từ ../.env (java tools/GenSecrets.java)
        String priv = env("RSA_PRIVATE_KEY");
        TSEC = env("TERMINAL_SECRET"); // khóa riêng của cây
        KSEC = env("KIOSK_SECRET");
        RSAPrivateCrtKey pk = (RSAPrivateCrtKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(priv)));
        handshakeKey = KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(pk.getModulus(), pk.getPublicExponent()));

        String ll = login("landlord@e2e.test");
        String[] tenant = {login("tenant1@e2e.test"), login("tenant2@e2e.test"), login("tenant3@e2e.test")};

        // ---------------------------------------------------------------------------------
        sec("0. CỔNG VÀO HỆ THỐNG (handshake, phân quyền, HMAC)");
        check("Thiếu handshake RSA => 403", call("GET", "/api/landlady/cards", ll, null, false).status() == 403);
        check("Không có JWT => bị chặn", call("GET", "/api/landlady/cards", null, null).status() >= 401);
        check("Người thuê gọi API chủ trọ => 403", call("GET", "/api/landlady/cards", tenant[0], null).status() == 403);
        check("Gọi card-gateway không có HMAC => 401", call("POST", "/api/card-gateway/challenge", null, Map.of("cardUid", "X"), false).status() == 401);
        check("Gọi card-gateway sai secret HMAC => 401", gateway("/api/card-gateway/challenge", Map.of("cardUid", "X"), "sai-secret-sai-secret-sai-secret").status() == 401);
        HttpResponse<String> br = HTTP.send(HttpRequest.newBuilder(URI.create(BRIDGE + "/bridge/card/credit"))
                .POST(HttpRequest.BodyPublishers.ofString("{\"payloadHex\":\"0001\"}")).build(), HttpResponse.BodyHandlers.ofString());
        check("Gọi thẳng bridge không có HMAC (giả server) => 401", br.statusCode() == 401, br.statusCode());

        // ---------------------------------------------------------------------------------
        sec("1. CẤP NHIỀU THẺ (thẻ cứng: cắm thẻ TRẮNG vào cây rồi chủ trọ mới cấp được)");
        bridge("/bridge/reader/eject", Map.of());
        Res noCard = issue(ll, rooms[0], photo(Color.BLACK));
        check("Cây chưa có thẻ => không cấp được, báo cắm thẻ trắng", noCard.status() == 400
                && noCard.raw().contains("cắm 1 thẻ TRẮNG"), noCard.raw());
        check("Chủ trọ KHÔNG tự tạo thẻ / tự đặt thẻ vào đầu đọc được",
                call("POST", "/api/landlady/cards/reader/new-blank", ll, Map.of()).status() >= 400
                && call("POST", "/api/landlady/cards/reader/insert", ll, Map.of("slot", "X")).status() >= 400);
        Color[] colors = {new Color(30, 60, 120), new Color(120, 40, 40), new Color(30, 110, 60)};
        long[] cardId = new long[3];
        String[] uid = new String[3];
        String[] initialPins = new String[3];
        for (int i = 0; i < 3; i++) {
            check("Cắm thẻ trắng thứ " + (i + 1) + " vào cây", blank().status() == 200);
            Res r = issue(ll, rooms[i], photo(colors[i]));
            check("Cấp thẻ phòng " + (i + 1), r.status() == 200, r.raw());
            if (r.status() != 200) { summary(); return; }
            cardId[i] = r.get("card").path("id").asLong();
            uid[i] = r.get("card").path("cardUid").asText();
            initialPins[i] = r.get("initialPin").asText("");
            check("  server cấp PIN ngẫu nhiên 6 số cho thẻ", initialPins[i].matches("\\d{6}"), r.get("initialPin"));
            if (i == 0) {
                Res transport = call("POST", "/api/landlady/cards/" + cardId[i] + "/pin/verify", ll, Map.of("pin", "2703"));
                check("  PIN mặc định lúc sản xuất KHÔNG còn dùng được", transport.status() == 422, transport.raw());
                Res first = call("POST", "/api/landlady/cards/" + cardId[i] + "/pin/verify", ll, Map.of("pin", initialPins[i]));
                check("  PIN ngẫu nhiên dùng được", first.status() == 200, first.raw());
                check("  xem lại chi tiết thẻ KHÔNG thấy PIN (chỉ hiện 1 lần)",
                        !call("GET", "/api/landlady/cards/" + cardId[i], ll, null).raw().contains(initialPins[i]));
                check("  database không lưu PIN", !psql("select row_to_json(s)::text from smart_cards s where id=" + cardId[i]).contains(initialPins[i]));
            }
            Res own = adoptPin(tenant[i], r);
            check("  người thuê " + (i + 1) + " đổi PIN ngẫu nhiên -> PIN của mình", own.status() == 200, own.raw());
            check("  trạng thái ACTIVE, tên người thuê đúng", "ACTIVE".equals(r.get("card").path("status").asText())
                    && r.get("card").path("holderName").asText().equals("Nguoi Thue " + (i + 1)), r.get("card"));
        }
        check("3 thẻ có 3 PIN ngẫu nhiên khác nhau", new HashSet<>(List.of(initialPins)).size() == 3, Arrays.toString(initialPins));
        check("3 thẻ có 3 UID khác nhau", new HashSet<>(List.of(uid)).size() == 3, Arrays.toString(uid));
        Res slots = call("GET", "/api/landlady/cards/reader", ll, null);
        check("Đầu đọc giả lập có ≥ 3 thẻ ảo", slots.get("slots").asInt() >= 3, slots.raw());
        Res noPhoto = call("POST", "/api/landlady/cards/issue", ll, null);
        check("Cấp thẻ thiếu ảnh / sai định dạng => từ chối", noPhoto.status() >= 400);

        sec("1b. KHÓA RIÊNG TỪNG THẺ TRONG DATABASE");
        String inList = "'" + String.join("','", uid) + "'";
        check("smart_card_keys có đúng 3 dòng cho 3 thẻ", psql("select count(*) from smart_card_keys where card_uid in (" + inList + ")").equals("3"));
        check("3 public key server khác nhau", psql("select count(distinct server_public_modulus) from smart_card_keys where card_uid in (" + inList + ")").equals("3"));
        check("3 public key THẺ khác nhau", psql("select count(distinct public_key_modulus) from smart_cards where card_uid in (" + inList + ")").equals("3"));
        String storedPriv = psql("select server_private_key from smart_card_keys where card_uid='" + uid[0] + "'");
        boolean plain;
        try { KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(storedPriv))); plain = true; }
        catch (Exception e) { plain = false; }
        check("Private key server lưu MÃ HÓA (đọc DB không dùng được)", !plain && !storedPriv.startsWith("MII"), storedPriv.substring(0, Math.min(20, storedPriv.length())));
        check("Không còn cấu hình khóa MAC dùng chung", !Files.readString(Path.of("src/main/resources/application.properties")).contains("mac-admin-key"));

        // ---------------------------------------------------------------------------------
        sec("1c. ẢNH + THÔNG TIN ĐỘC LẬP TRÊN TỪNG THẺ");
        String[] chipPhotos = new String[3];
        for (int i = 0; i < 3; i++) {
            insert(ll, uid[i]);
            Res r = call("POST", "/api/landlady/cards/" + cardId[i] + "/read", ll, Map.of("pin", "2703", "includeImage", true));
            chipPhotos[i] = r.get("photoBase64").asText("");
            BufferedImage img = chipPhotos[i].isEmpty() ? null : ImageIO.read(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(chipPhotos[i])));
            check("Thẻ " + (i + 1) + ": ảnh trên chip giải mã được thành JPEG", img != null, r.raw());
            if (img != null) {
                check("  ảnh là của người thuê " + (i + 1) + " (đúng màu nền đã cấp)", near(new Color(img.getRGB(2, 2)), colors[i]),
                        new Color(img.getRGB(2, 2)) + " vs " + colors[i]);
            }
            check("  server đối chiếu: ảnh trên chip đúng ảnh đã cấp (SHA-256)", r.get("photoMatchesServer").asBoolean(false), r.json());
            check("  họ tên + phòng trên chip là của người thuê " + (i + 1), ("Nguoi Thue " + (i + 1)).equals(r.get("holderName").asText())
                    && ("E2E-10" + (i + 1)).equals(r.get("roomNumber").asText()) && r.get("matchesServer").asBoolean(), r.json());
        }
        check("3 ảnh trên 3 chip khác nhau", new HashSet<>(List.of(chipPhotos)).size() == 3);
        insert(ll, uid[0]);
        Res phNoPin = callMultipartPhoto(ll, cardId[0], photo(new Color(200, 180, 20)), null);
        check("Chủ trọ đổi ảnh KHÔNG có PIN người thuê => chặn", phNoPin.status() == 400, phNoPin.raw());
        Res phBad = callMultipartPhoto(ll, cardId[0], photo(new Color(200, 180, 20)), "0000");
        check("  sai PIN người thuê => chip từ chối", phBad.status() == 422, phBad.raw());
        Res newPhoto = callMultipartPhoto(ll, cardId[0], photo(new Color(200, 180, 20)), "2703");
        check("Đổi ảnh thẻ 1 (ghi chip bằng lệnh server ký)", newPhoto.status() == 200 && newPhoto.get("card").path("photoVersion").asInt() == 2, newPhoto.raw());
        BufferedImage p1 = ImageIO.read(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(
                call("POST", "/api/landlady/cards/" + cardId[0] + "/read", ll, Map.of("pin", "2703", "includeImage", true)).get("photoBase64").asText())));
        check("  thẻ 1 đọc ra ảnh MỚI", p1 != null && near(new Color(p1.getRGB(2, 2)), new Color(200, 180, 20)));
        insert(ll, uid[1]);
        String p2 = call("POST", "/api/landlady/cards/" + cardId[1] + "/read", ll, Map.of("pin", "2703", "includeImage", true)).get("photoBase64").asText();
        check("  thẻ 2 vẫn giữ nguyên ảnh cũ (không bị ảnh hưởng)", p2.equals(chipPhotos[1]));
        Res srvPhoto = call("GET", "/api/landlady/cards/" + cardId[0] + "/photo", ll, null);
        // Thiết kế hiện tại: chủ trọ không xem ảnh người thuê qua server – chỉ thấy khi đọc chip bằng PIN người thuê
        check("  chủ trọ KHÔNG tải ảnh qua server (chỉ đọc chip + PIN)", srvPhoto.status() == 404, srvPhoto.raw());
        Res tPhoto = call("GET", "/api/tenant/card/photo", tenant[1], null);
        check("Người thuê 2 xem ảnh thẻ của mình", tPhoto.status() == 200);
        Res tCard = call("GET", "/api/tenant/card", tenant[1], null);
        check("Người thuê 2 chỉ thấy thẻ của mình", uid[1].equals(tCard.get("card").path("cardUid").asText()), tCard.raw());
        insert(ll, uid[2]);   // các bước sau dùng thẻ 3

        // ---------------------------------------------------------------------------------
        sec("2. THÔNG TIN NGƯỜI THUÊ TRÊN CHIP (đọc cần PIN)");
        // Thẻ 3 đang nằm trong đầu đọc
        Res rd = call("POST", "/api/landlady/cards/" + cardId[2] + "/read", ll, Map.of("pin", "2703", "includeImage", true));
        check("Đọc chip bằng PIN đúng", rd.status() == 200, rd.raw());
        check("  họ tên trên chip = server", "Nguoi Thue 3".equals(rd.get("holderName").asText()), rd.get("holderName"));
        check("  có ngày sinh, ngày ĐK, hạn SD, số phòng", !rd.get("dateOfBirth").isNull() && !rd.get("issuedDate").isNull()
                && !rd.get("expiryDate").isNull() && "E2E-103".equals(rd.get("roomNumber").asText()), rd.json());
        check("  có ảnh trên chip", rd.get("photoBase64").asText("").length() > 100);
        check("  dữ liệu chip khớp server (matchesServer)", rd.get("matchesServer").asBoolean());
        Res rdWrong = call("POST", "/api/landlady/cards/" + cardId[2] + "/read", ll, Map.of("pin", "0000"));
        check("Đọc chip sai PIN => từ chối, báo còn 4 lần", rdWrong.status() == 422 && rdWrong.get("pinTriesRemaining").asInt() == 4, rdWrong.raw());
        check("PIN đúng sau đó => reset bộ đếm", call("POST", "/api/landlady/cards/" + cardId[2] + "/pin/verify", ll, Map.of("pin", "2703")).get("pinTriesRemaining").asInt() == 5);
        Res other = call("POST", "/api/landlady/cards/" + cardId[0] + "/read", ll, Map.of("pin", "2703"));
        check("Thao tác thẻ 1 khi đầu đọc đang cắm thẻ 3 => 409 sai thẻ", other.status() == 409, other.raw());
        Res updNo = call("PUT", "/api/landlady/cards/" + cardId[2] + "/info", ll, Map.of("holderName", "Hacker"));
        check("Chủ trọ sửa thông tin KHÔNG có PIN người thuê => chặn", updNo.status() == 400, updNo.raw());
        Res updBad = call("PUT", "/api/landlady/cards/" + cardId[2] + "/info", ll, Map.of("holderName", "Hacker", "pin", "0000"));
        check("  sai PIN người thuê => chip từ chối, tên không đổi", updBad.status() == 422
                && "Nguoi Thue 3".equals(call("GET", "/api/landlady/cards/" + cardId[2], ll, null).get("card").path("holderName").asText()), updBad.raw());
        Res upd = call("PUT", "/api/landlady/cards/" + cardId[2] + "/info", ll, Map.of("holderName", "Nguyen Van Ba", "pin", "2703"));
        check("Sửa họ tên khi người thuê nhập PIN (ghi chip bằng lệnh server ký)", upd.status() == 200, upd.raw());
        Res rd2 = call("POST", "/api/landlady/cards/" + cardId[2] + "/read", ll, Map.of("pin", "2703"));
        check("  đọc lại thấy tên mới + infoVersion tăng", "Nguyen Van Ba".equals(rd2.get("holderName").asText())
                && upd.get("card").path("infoVersion").asInt() == 2, rd2.get("holderName"));

        // ---------------------------------------------------------------------------------
        sec("3. MÁY QUẸT: MỞ CỔNG / TỦ BƯU KIỆN / MƯỢN - TRẢ (chỉ người thuê, PIN + RSA)");
        String llBase = "/api/landlady/cards/" + cardId[2];
        check("Chủ trọ KHÔNG còn API quẹt thẻ (mở cổng/tủ)", call("POST", llBase + "/swipe", ll,
                Map.of("action", "GATE_OPEN", "pin", "2703")).status() >= 400);
        check("Chủ trọ KHÔNG còn API thanh toán / xem số dư / mở khóa PIN",
                call("POST", llBase + "/debit", ll, Map.of("amount", 1, "pin", "2703")).status() >= 400
                && call("POST", llBase + "/balance", ll, Map.of("pin", "2703")).status() >= 400
                && call("POST", llBase + "/pin/unblock", ll, null).status() >= 400);
        Res gate = term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "GATE_OPEN", "note", "E2E GATE_OPEN"));
        check("GATE_OPEN với PIN đúng => mở", gate.status() == 200 && gate.get("granted").asBoolean(), gate.raw());
        check("Mượn đồ gõ tay qua /access không còn (phải chọn từ danh mục)",
                term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "ITEM_BORROW", "note", "gõ tay")).status() == 400);
        Res dm = term("POST", "/items", Map.of("cardUid", uid[2]));
        check("Danh mục vật dụng của khu trọ", dm.status() == 200 && dm.get("items").size() > 0, dm.raw());
        if (dm.status() == 200 && dm.get("items").size() > 0) {
            long itemId = dm.get("items").get(0).path("itemId").asLong();
            Res muon = term("POST", "/items/borrow", Map.of("cardUid", uid[2], "pin", "2703", "itemId", itemId));
            check("Chọn vật dụng + PIN đúng => mượn, lưu lịch sử", muon.status() == 200 && muon.get("granted").asBoolean(), muon.raw());
            Res dm2 = term("POST", "/items", Map.of("cardUid", uid[2]));
            check("  đồ đang mượn hiện trong danh sách trả", dm2.status() == 200 && dm2.get("borrowed").size() > 0, dm2.raw());
            if (dm2.status() == 200 && dm2.get("borrowed").size() > 0) {
                long loanId = dm2.get("borrowed").get(0).path("loanId").asLong();
                Res tra = term("POST", "/items/return", Map.of("cardUid", uid[2], "pin", "2703", "loanId", loanId));
                check("  chọn đồ đang mượn + PIN => trả", tra.status() == 200 && tra.get("granted").asBoolean(), tra.raw());
            }
        }
        check("Vào/ra cổng tách riêng không còn ở máy quẹt (gộp thành Mở cổng)",
                term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "DOOR_IN")).status() == 400);
        Res lkNo = term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "LOCKER_OPEN"));
        check("Mở tủ khi chưa được giao tủ => từ chối", lkNo.status() == 400 && lkNo.raw().contains("chưa được chủ trọ giao tủ"), lkNo.raw());
        long propId = Long.parseLong(psql("select id from properties where name='[E2E-TEST] Khu tro'"));
        long t3 = Long.parseLong(psql("select id from users where email='" + enc("tenant3@e2e.test") + "'"));
        Res lkOpt = call("GET", "/api/landlady/lockers/options", ll, null);
        check("Chủ trọ thấy khu trọ + người thuê để giao tủ", lkOpt.status() == 200 && lkOpt.raw().contains("Nguoi Thue 3"), lkOpt.raw());
        Res lk1 = call("POST", "/api/landlady/lockers", ll, Map.of("propertyId", propId, "lockerNumber", "E07", "tenantId", t3));
        check("Chủ trọ đăng ký tủ E07 + giao cho người thuê 3", lk1.status() == 200, lk1.raw());
        Res lk2 = call("POST", "/api/landlady/lockers", ll, Map.of("propertyId", propId, "lockerNumber", "E08"));
        check("Đăng ký thêm tủ trống E08", lk2.status() == 200, lk2.raw());
        check("  trùng số tủ trong cùng khu => từ chối",
                call("POST", "/api/landlady/lockers", ll, Map.of("propertyId", propId, "lockerNumber", "e07")).status() == 400);
        check("  người thuê không gọi được API tủ của chủ trọ", call("GET", "/api/landlady/lockers", tenant[2], null).status() == 403);
        Res lkOpen = term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "LOCKER_OPEN"));
        check("Người thuê 3 quẹt thẻ + PIN, bấm mở tủ => mở ĐÚNG tủ E07", lkOpen.status() == 200 && lkOpen.get("granted").asBoolean()
                && "E07".equals(lkOpen.get("lockerNumber").asText()), lkOpen.raw());
        Res lkMap = term("GET", "/lockers", null);
        check("Sơ đồ tủ cho màn giả lập (không lộ tên người thuê)", lkMap.status() == 200 && lkMap.raw().contains("E07")
                && lkMap.raw().contains("E08") && !lkMap.raw().contains("Nguoi Thue"), lkMap.raw());
        Res t3Set = call("GET", "/api/tenant/card/settings", tenant[2], null);
        check("App người thuê 3 thấy tủ được giao", t3Set.status() == 200 && t3Set.raw().contains("E07"), t3Set.raw());
        Res sw = term("POST", "/access", Map.of("cardUid", uid[2], "pin", "1111", "action", "GATE_OPEN"));
        check("Quẹt sai PIN => không mở", sw.status() >= 400 || !sw.get("granted").asBoolean(true), sw.raw());
        check("Quẹt không nhập PIN => từ chối", term("POST", "/access", Map.of("cardUid", uid[2], "action", "GATE_OPEN")).status() == 400);
        call("POST", "/api/landlady/cards/" + cardId[2] + "/pin/verify", ll, Map.of("pin", "2703"));
        Res logs = call("GET", "/api/landlady/cards/" + cardId[2] + "/logs?size=50", ll, null);
        long granted = 0;
        for (JsonNode l : logs.get("items")) if (l.path("granted").asBoolean()) granted++;
        check("Nhật ký ghi đủ 4 lần mở (cổng, mượn, trả, tủ E07)", granted == 4 && logs.raw().contains("GATE_OPEN")
                && logs.raw().contains("Tủ E07"), logs.raw());

        sec("3b. GIẢ MẠO THẺ khi quẹt (gọi cổng như đầu đọc ngoài)");
        Res ch = gateway("/api/card-gateway/challenge", Map.of("cardUid", uid[2], "action", "DOOR_IN", "pinVerified", true, "deviceId", "E2E"), GW_SECRET);
        check("Đầu đọc ngoài xin challenge (HMAC đúng)", ch.status() == 200, ch.raw());
        String fakeSig = HexFormat.of().formatHex(new byte[128]);
        Res fake = gateway("/api/card-gateway/verify", Map.of("challengeId", ch.get("challengeId").asText(), "signatureHex", fakeSig), GW_SECRET);
        check("Chữ ký RSA giả => không mở cửa", !fake.get("granted").asBoolean(true), fake.raw());
        Res again = gateway("/api/card-gateway/verify", Map.of("challengeId", ch.get("challengeId").asText(), "signatureHex", fakeSig), GW_SECRET);
        check("Dùng lại challenge cũ => từ chối (challenge dùng 1 lần)", !again.get("granted").asBoolean(true), again.raw());
        Res noPin = gateway("/api/card-gateway/challenge", Map.of("cardUid", uid[2], "action", "DOOR_IN"), GW_SECRET);
        check("Xin challenge không qua bước PIN => từ chối", noPin.status() == 400, noPin.raw());

        // ---------------------------------------------------------------------------------
        sec("4. NẠP TIỀN (OTP về điện thoại người thuê + lệnh server ký RSA)");
        String base = "/api/landlady/cards/" + cardId[2];
        Res noOtp = call("POST", base + "/credit", ll, Map.of("pin", "2703", "amount", 5000));
        check("Nạp không có OTP => chặn", noOtp.status() == 400, noOtp.raw());
        Res o1 = call("POST", base + "/wallet/otp", ll, Map.of("type", "CREDIT", "amount", 5000));
        check("Gửi OTP nạp 5.000", o1.status() == 200, o1.raw());
        String req1 = o1.get("requestId").asText();
        String code1 = tenantOtp(tenant[2], req1);
        check("Người thuê 3 thấy mã OTP trong app", code1.matches("\\d{6}"));
        check("Người thuê 1 KHÔNG thấy mã của thẻ 3", call("GET", "/api/tenant/card/otp", tenant[0], null).json().size() == 0);
        String wrong = code1.equals("000000") ? "111111" : "000000";
        Res cw = call("POST", base + "/credit", ll, Map.of("pin", "2703", "amount", 5000, "requestId", req1, "otp", wrong));
        check("Sai OTP => chặn", cw.status() == 400, cw.raw());
        // Thiết kế hiện tại: nạp tiền chỉ cần OTP của người thuê (chủ trọ không biết PIN thẻ) – không còn bước PIN.
        Res cAmt = call("POST", base + "/credit", ll, Map.of("amount", 9000, "requestId", req1, "otp", code1));
        check("Đổi số tiền (9.000) với mã của 5.000 => chặn", cAmt.status() == 400, cAmt.raw());
        Res c1 = call("POST", base + "/credit", ll, Map.of("amount", 5000, "requestId", req1, "otp", code1, "description", "E2E nap"));
        check("Nạp 5.000 với đúng OTP (không cần PIN thẻ)", c1.status() == 200 && c1.get("balance").asInt() == 5000, c1.raw());
        check("  biên lai do chip ký hợp lệ (macValid)", c1.get("macValid").asBoolean());
        Res cReuse = call("POST", base + "/credit", ll, Map.of("pin", "2703", "amount", 5000, "requestId", req1, "otp", code1));
        check("Dùng lại OTP đã dùng => chặn", cReuse.status() == 400, cReuse.raw());
        Res llDebit = call("POST", base + "/wallet/otp", ll, Map.of("type", "DEBIT", "amount", 1000));
        check("Chủ trọ xin mã THANH TOÁN => chặn (chủ trọ chỉ được nạp)", llDebit.status() == 400, llDebit.raw());
        Res oBig = call("POST", base + "/wallet/otp", ll, Map.of("type", "CREDIT", "amount", 30001));
        check("Số tiền > 30.000 => chặn ngay khi xin OTP", oBig.status() == 400, oBig.raw());
        Thread.sleep(15500); // chống spam: 15 giây mới gửi lại mã cho cùng thẻ
        Res o2 = call("POST", base + "/wallet/otp", ll, Map.of("type", "CREDIT", "amount", 26000));
        String c2 = tenantOtp(tenant[2], o2.get("requestId").asText());
        Res over = call("POST", base + "/credit", ll, Map.of("pin", "2703", "amount", 26000, "requestId", o2.get("requestId").asText(), "otp", c2));
        check("Nạp làm số dư vượt 30.000 => CHIP từ chối", over.status() == 422, over.raw());
        String chipTx = psql("select count(*)||'/'||coalesce(max(chip_tx_counter),0) from card_transactions where card_id=" + cardId[2]);
        check("DB lưu giao dịch + bộ đếm chip txCounter=1", chipTx.equals("1/1"), chipTx);

        // ---------------------------------------------------------------------------------
        sec("5. THANH TOÁN Ở MÁY QUẸT (OTP tùy người thuê + nhập lại PIN + lệnh server ký RSA)");
        Thread.sleep(15500);
        check("Mặc định thanh toán CẦN OTP", call("GET", "/api/tenant/card/settings", tenant[2], null).get("paymentOtpRequired").asBoolean());
        Res d1 = term("POST", "/wallet/otp", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 1200));
        check("  máy quẹt nhận yêu cầu cần OTP", d1.status() == 200 && d1.get("otpRequired").asBoolean(), d1.raw());
        String dReq = d1.get("requestId").asText(), dCode = tenantOtp(tenant[2], dReq);
        Res dNoOtp = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 1200, "requestId", dReq, "pin", "2703"));
        check("Bật OTP mà không nhập OTP => chặn", dNoOtp.status() == 400, dNoOtp.raw());
        Res dNoPin = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 1200, "requestId", dReq, "otp", dCode));
        check("Thanh toán thiếu PIN => chặn", dNoPin.status() == 400, dNoPin.raw());
        Res dWrong = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 1200, "requestId", dReq, "otp", dCode, "pin", "9999"));
        check("Sai PIN => chip từ chối", dWrong.status() == 422, dWrong.raw());
        Res dOk = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 1200, "requestId", dReq, "otp", dCode, "pin", "2703"));
        check("Nhập lại PIN đúng với CÙNG OTP => trừ 1.200, còn 3.800", dOk.status() == 200 && dOk.get("balance").asInt() == 3800, dOk.raw());
        check("  biên lai chip ký hợp lệ", dOk.get("macValid").asBoolean());
        Thread.sleep(15500);
        Res d2 = term("POST", "/wallet/otp", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 9000));
        String d2c = tenantOtp(tenant[2], d2.get("requestId").asText());
        Res dPoor = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 9000, "requestId", d2.get("requestId").asText(), "otp", d2c, "pin", "2703"));
        check("Thanh toán 9.000 khi chỉ còn 3.800 => chip từ chối", dPoor.status() == 422, dPoor.raw());
        Thread.sleep(15500);
        Res d3 = term("POST", "/wallet/otp", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 500));
        Res cancel = call("DELETE", "/api/tenant/card/otp/" + d3.get("requestId").asText(), tenant[2], null);
        check("Người thuê bấm \"Không phải tôi\" => hủy", cancel.status() == 200, cancel.raw());
        Res dCancelled = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 500, "requestId", d3.get("requestId").asText(), "otp", "123456", "pin", "2703"));
        check("  giao dịch đã hủy không thực hiện được", dCancelled.status() == 400, dCancelled.raw());
        // ---- người thuê TẮT OTP thanh toán trong app => chỉ cần nhập lại PIN ----
        Res off = call("PUT", "/api/tenant/card/settings", tenant[2], Map.of("paymentOtpRequired", false));
        check("Người thuê tắt OTP thanh toán trong app", off.status() == 200 && !off.get("paymentOtpRequired").asBoolean(true), off.raw());
        Res d4 = term("POST", "/wallet/otp", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 300));
        check("  máy quẹt báo KHÔNG cần OTP", d4.status() == 200 && !d4.get("otpRequired").asBoolean(true), d4.raw());
        check("  không có mã nào gửi về app", !call("GET", "/api/tenant/card/otp", tenant[2], null).raw().contains(d4.get("requestId").asText()));
        Res d4Bad = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 300, "requestId", d4.get("requestId").asText(), "pin", "9999"));
        check("  tắt OTP vẫn phải đúng PIN (chip kiểm)", d4Bad.status() == 422, d4Bad.raw());
        Res d4Ok = term("POST", "/wallet/execute", Map.of("cardUid", uid[2], "type", "DEBIT", "amount", 300, "requestId", d4.get("requestId").asText(), "pin", "2703"));
        check("  chỉ nhập lại PIN => trừ 300, còn 3.500", d4Ok.status() == 200 && d4Ok.get("balance").asInt() == 3500 && d4Ok.get("macValid").asBoolean(), d4Ok.raw());
        Thread.sleep(15500); // chống spam OTP 15 giây/thẻ
        // Máy quẹt không nạp tiền; nạp ở phía chủ trọ luôn cần OTP dù người thuê tắt OTP thanh toán
        Res cNoOtp2 = term("POST", "/wallet/otp", Map.of("cardUid", uid[2], "type", "CREDIT", "amount", 100));
        check("  máy quẹt KHÔNG nạp tiền", cNoOtp2.status() == 400, cNoOtp2.raw());
        Res llOtp = call("POST", base + "/wallet/otp", ll, Map.of("type", "CREDIT", "amount", 100));
        check("  tắt OTP thanh toán nhưng chủ trọ NẠP vẫn cần OTP", llOtp.status() == 200 && !llOtp.get("requestId").asText("").isEmpty(), llOtp.raw());
        if (llOtp.status() == 200) call("DELETE", "/api/tenant/card/otp/" + llOtp.get("requestId").asText(), tenant[2], null);
        Res on = call("PUT", "/api/tenant/card/settings", tenant[2], Map.of("paymentOtpRequired", true));
        check("Người thuê bật lại OTP thanh toán", on.status() == 200 && on.get("paymentOtpRequired").asBoolean(), on.raw());
        Res txs = call("GET", "/api/tenant/card/transactions", tenant[2], null);
        check("Người thuê xem được lịch sử giao dịch (3 giao dịch hợp lệ)", txs.get("items").size() == 3, txs.raw());

        // ---------------------------------------------------------------------------------
        sec("6. PIN: ĐỔI PIN, KHÓA SAU 5 LẦN SAI, MỞ KHÓA");
        Res cpWrong = call("POST", "/api/tenant/card/pin/change", tenant[2], Map.of("oldPin", "0000", "newPin", "135790"));
        check("Đổi PIN với PIN cũ sai => từ chối", cpWrong.status() == 422, cpWrong.raw());
        Res cpBad = call("POST", "/api/tenant/card/pin/change", tenant[2], Map.of("oldPin", "2703", "newPin", "12ab"));
        check("PIN mới không phải số => từ chối", cpBad.status() == 400, cpBad.raw());
        Res cp = call("POST", "/api/tenant/card/pin/change", tenant[2], Map.of("oldPin", "2703", "newPin", "135790"));
        check("Người thuê đổi PIN 2703 -> 135790", cp.status() == 200, cp.raw());
        check("  PIN cũ không còn dùng được", call("POST", base + "/pin/verify", ll, Map.of("pin", "2703")).status() == 422);
        check("  PIN mới dùng được", call("POST", base + "/pin/verify", ll, Map.of("pin", "135790")).status() == 200);
        Res cpOther = call("POST", "/api/tenant/card/pin/change", tenant[0], Map.of("oldPin", "2703", "newPin", "111111"));
        check("Người thuê 1 không đổi được PIN khi thẻ 3 đang cắm (sai thẻ) => 409", cpOther.status() == 409, cpOther.raw());
        int last = -1;
        for (int i = 0; i < 5; i++) last = call("POST", base + "/pin/verify", ll, Map.of("pin", "000000")).get("pinTriesRemaining").asInt();
        check("Sai 5 lần => khóa (còn 0 lần)", last == 0, last);
        Res locked = call("POST", base + "/pin/verify", ll, Map.of("pin", "135790"));
        check("Khóa rồi thì PIN đúng cũng bị từ chối", locked.status() == 422 && "6983".equals(locked.get("sw").asText()), locked.raw());
        Res lockedSwipe = term("POST", "/access", Map.of("cardUid", uid[2], "pin", "135790", "action", "GATE_OPEN"));
        check("Thẻ khóa PIN => không mở cổng", lockedSwipe.status() >= 400 || !lockedSwipe.get("granted").asBoolean(true), lockedSwipe.raw());
        check("Chủ trọ KHÔNG tự mở khóa PIN được (phải có mã từ app người thuê)",
                call("POST", base + "/pin/unblock", ll, null).status() >= 400
                && call("POST", base + "/pin/verify", ll, Map.of("pin", "135790")).status() == 422);
        check("Không còn API đặt lại PIN 1 bước (bắt buộc mã từ app người thuê)", call("POST", base + "/pin/reset", ll, null).status() >= 400);
        Res rq = call("POST", base + "/pin/reset/request", ll, null);
        check("Chủ trọ bấm đặt lại PIN => server gửi mã về app người thuê", rq.status() == 200, rq.raw());
        String rqId = rq.get("requestId").asText();
        String rqCode = tenantOtp(tenant[2], rqId);
        check("  người thuê 3 thấy mã đặt lại PIN trong app", rqCode.matches("\\d{6}"));
        check("  người thuê khác KHÔNG thấy mã", !call("GET", "/api/tenant/card/otp", tenant[0], null).raw().contains(rqId));
        Res rqBad = call("POST", base + "/pin/reset/confirm", ll, Map.of("requestId", rqId, "code", rqCode.equals("000000") ? "111111" : "000000"));
        check("  nhập sai mã => từ chối", rqBad.status() == 400, rqBad.raw());
        Res rst = call("POST", base + "/pin/reset/confirm", ll, Map.of("requestId", rqId, "code", rqCode));
        String resetPin = rst.get("newPin").asText("");
        check("  đúng mã => server sinh PIN ngẫu nhiên MỚI ghi xuống chip", rst.status() == 200 && resetPin.matches("\\d{6}"), rst.raw());
        check("  mã đã dùng không dùng lại được", call("POST", base + "/pin/reset/confirm", ll, Map.of("requestId", rqId, "code", rqCode)).status() == 400);
        check("  PIN cũ 135790 hết tác dụng", call("POST", base + "/pin/verify", ll, Map.of("pin", "135790")).status() == 422);
        check("  PIN mới dùng được", call("POST", base + "/pin/verify", ll, Map.of("pin", resetPin)).status() == 200);
        check("  người thuê đổi lại PIN của mình", call("POST", "/api/tenant/card/pin/change", tenant[2],
                Map.of("oldPin", resetPin, "newPin", "2703")).status() == 200);

        // ---------------------------------------------------------------------------------
        sec("7. TRẠNG THÁI THẺ & HỢP ĐỒNG");
        // Thiết kế hiện tại: khóa / mở khóa là quyền của chủ trọ, không cần PIN người thuê
        Res stOk = call("PUT", base + "/status", ll, Map.of("status", "LOCKED"));
        check("Chủ trọ khóa thẻ (không cần PIN người thuê)", stOk.status() == 200 && "LOCKED".equals(stOk.get("status").asText()), stOk.raw());
        check("  DB ghi LOCKED", "LOCKED".equals(psql("select status from smart_cards where id=" + cardId[2])));
        Res lSw = term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "GATE_OPEN"));
        check("Thẻ LOCKED => không mở cổng", lSw.status() >= 400 || !lSw.get("granted").asBoolean(true), lSw.raw());
        Res lOtp = call("POST", base + "/wallet/otp", ll, Map.of("type", "CREDIT", "amount", 100));
        check("Thẻ LOCKED => không gửi được OTP ví", lOtp.status() == 400, lOtp.raw());
        check("Mở lại ACTIVE (người thuê nhập PIN)", call("PUT", base + "/status", ll, Map.of("status", "ACTIVE", "pin", "2703")).status() == 200);
        check("  mở cổng được", term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "GATE_OPEN")).get("granted").asBoolean());
        psql("update contracts set status='TERMINATED' where room_id=" + rooms[2]);
        Res tSw = term("POST", "/access", Map.of("cardUid", uid[2], "pin", "2703", "action", "GATE_OPEN"));
        check("Hợp đồng đã kết thúc => không mở cổng", tSw.status() >= 400 || !tSw.get("granted").asBoolean(true), tSw.raw());
        psql("update contracts set status='ACTIVE' where room_id=" + rooms[2]);

        // ---------------------------------------------------------------------------------
        sec("8. NHIỀU THẺ ĐỘC LẬP (chuyển thẻ trong đầu đọc)");
        check("Cắm thẻ 1", insert(ll, uid[0]).status() == 200);
        Res s1 = term("POST", "/access", Map.of("cardUid", uid[0], "pin", "2703", "action", "GATE_OPEN"));
        check("Thẻ 1 mở cổng (khóa riêng thẻ 1)", s1.get("granted").asBoolean(), s1.raw());
        Res lk1b = term("POST", "/access", Map.of("cardUid", uid[0], "pin", "2703", "action", "LOCKER_OPEN"));
        check("Người thuê 1 không mở được tủ E07 của người thuê 3", lk1b.status() == 400, lk1b.raw());
        Res b1 = term("POST", "/login", Map.of("cardUid", uid[0], "pin", "2703"));
        check("Số dư thẻ 1 = 0 (độc lập với thẻ 3 = 3.500)", b1.get("balance").asInt() == 0, b1.raw());
        Res r1 = call("POST", "/api/landlady/cards/" + cardId[0] + "/read", ll, Map.of("pin", "2703"));
        check("Thẻ 1 chứa đúng thông tin người thuê 1", "Nguoi Thue 1".equals(r1.get("holderName").asText()), r1.get("holderName"));
        check("Cắm thẻ 2", insert(ll, uid[1]).status() == 200);
        Res o4 = call("POST", "/api/landlady/cards/" + cardId[1] + "/wallet/otp", ll, Map.of("type", "CREDIT", "amount", 2000));
        Res cr2 = call("POST", "/api/landlady/cards/" + cardId[1] + "/credit", ll, Map.of("pin", "2703", "amount", 2000,
                "requestId", o4.get("requestId").asText(), "otp", tenantOtp(tenant[1], o4.get("requestId").asText())));
        check("Thẻ 2 nạp 2.000, biên lai hợp lệ", cr2.get("balance").asInt() == 2000 && cr2.get("macValid").asBoolean(), cr2.raw());

        // ---------------------------------------------------------------------------------
        sec("9. TRẠM KIOSK (đầu đọc ở cổng)");
        Res kNoSig = call("GET", "/api/kiosk/scan", null, null);
        check("Kiosk không ký HMAC => 401", kNoSig.status() == 401, kNoSig.raw());
        Res scan = kiosk("GET", "/api/kiosk/scan", null);
        check("Kiosk nhận ra thẻ 2 đang cắm", uid[1].equals(scan.get("cardUid").asText()) && scan.get("usable").asBoolean(), scan.raw());
        Res kr = kiosk("POST", "/api/kiosk/read-chip", Map.of("cardUid", uid[1], "pin", "2703"));
        check("Kiosk đọc chip bằng PIN (tên, ảnh, số dư)", kr.status() == 200 && kr.get("balance").asInt() == 2000
                && kr.get("imageBase64").asText("").length() > 100, kr.raw());
        Res krw = kiosk("POST", "/api/kiosk/read-chip", Map.of("cardUid", uid[1], "pin", "0000"));
        check("Kiosk đọc chip sai PIN => từ chối", krw.status() >= 400, krw.raw());
        call("POST", "/api/landlady/cards/" + cardId[1] + "/pin/verify", ll, Map.of("pin", "2703"));
        Res kaNo = kiosk("POST", "/api/kiosk/access", Map.of("cardUid", uid[1], "pin", "2703", "action", "LOCKER_OPEN"));
        check("Kiosk: người thuê 2 chưa được giao tủ => không mở tủ", kaNo.status() == 400, kaNo.raw());
        Res ka = kiosk("POST", "/api/kiosk/access", Map.of("cardUid", uid[1], "pin", "2703", "action", "GATE_OPEN"));
        check("Kiosk mở cổng bằng PIN", ka.get("granted").asBoolean(), ka.raw());
        Res kSpoof = kiosk("POST", "/api/kiosk/access", Map.of("cardUid", uid[0], "pin", "2703", "action", "DOOR_IN"));
        check("Kiosk khai UID thẻ 1 nhưng đầu đọc cắm thẻ 2 => không mở", kSpoof.status() >= 400 || !kSpoof.get("granted").asBoolean(true), kSpoof.raw());
        Thread.sleep(15500);
        Res ko = kiosk("POST", "/api/kiosk/wallet/otp", Map.of("cardUid", uid[1], "type", "DEBIT", "amount", 700));
        String kc = tenantOtp(tenant[1], ko.get("requestId").asText());
        Res ke = kiosk("POST", "/api/kiosk/wallet/execute", Map.of("cardUid", uid[1], "type", "DEBIT", "amount", 700,
                "requestId", ko.get("requestId").asText(), "otp", kc, "pin", "2703"));
        check("Kiosk thanh toán 700 (OTP + PIN) => còn 1.300", ke.get("balance").asInt() == 1300 && ke.get("macValid").asBoolean(), ke.raw());

        // ---------------------------------------------------------------------------------
        sec("10. THU HỒI & CẤP LẠI");
        check("Cắm thẻ 1", insert(ll, uid[0]).status() == 200);
        Res rev = call("PUT", "/api/landlady/cards/" + cardId[0] + "/status", ll, Map.of("status", "REVOKED"));
        check("Thu hồi thẻ 1", "REVOKED".equals(rev.get("status").asText()), rev.raw());
        check("Thẻ thu hồi không kích hoạt lại được", call("PUT", "/api/landlady/cards/" + cardId[0] + "/status", ll, Map.of("status", "ACTIVE")).status() == 400);
        Res rSw = term("POST", "/access", Map.of("cardUid", uid[0], "pin", "2703", "action", "GATE_OPEN"));
        check("Thẻ thu hồi không mở cổng", rSw.status() >= 400 || !rSw.get("granted").asBoolean(true), rSw.raw());
        Res re = issue(ll, rooms[0], photo(Color.GRAY));
        check("Cấp lại CHÍNH thẻ 1 cho phòng 1", re.status() == 200 && uid[0].equals(re.get("card").path("cardUid").asText()), re.raw());
        check("  cấp lại => PIN ngẫu nhiên mới", adoptPin(tenant[0], re).status() == 200);
        check("  dùng lại đúng khóa cũ, không sinh khóa mới", psql("select count(*) from smart_card_keys where card_uid='" + uid[0] + "'").equals("1"));
        Res s1b = term("POST", "/access", Map.of("cardUid", uid[0], "pin", "2703", "action", "GATE_OPEN"));
        check("  thẻ cấp lại mở cổng được", s1b.get("granted").asBoolean(), s1b.raw());
        Res reOwned = issue(ll, rooms[2], photo(Color.ORANGE));
        check("Cấp thẻ khi cây đang cắm thẻ ĐÃ CÓ CHỦ => từ chối, bảo cắm thẻ trắng", reOwned.status() == 400
                && reOwned.raw().contains("thẻ TRẮNG"), reOwned.raw());
        blank();
        Res re3 = issue(ll, rooms[2], photo(Color.ORANGE));
        check("Phòng 3 đổi thẻ: cắm thẻ trắng mới vào cây => cấp được", re3.status() == 200
                && !List.of(uid).contains(re3.get("card").path("cardUid").asText()), re3.raw());
        check("  thẻ mới phòng 3 có PIN ngẫu nhiên riêng", adoptPin(tenant[2], re3).status() == 200);
        check("  thẻ cũ của phòng 3 tự bị thu hồi", "REVOKED".equals(psql("select status from smart_cards where id=" + cardId[2])));

        // ---------------------------------------------------------------------------------
        sec("11. HỒ SƠ NGƯỜI THUÊ <-> THẺ (cấp 1 chạm, sửa người dùng => chờ người thuê nhập PIN để ghi chip)");
        long t1 = Long.parseLong(psql("select id from users where email='" + enc("tenant1@e2e.test") + "'"));
        Res cand = call("GET", "/api/landlady/cards/issue/candidates", ll, null);
        JsonNode c1n = null;
        for (JsonNode n : cand.json()) if (n.path("roomId").asLong() == rooms[0]) c1n = n;
        check("Danh sách cấp thẻ có phòng 1 + báo thiếu ảnh chân dung", c1n != null && c1n.path("missing").toString().contains("Ảnh chân dung"), cand.raw());
        blank();
        Res noPortrait = call("POST", "/api/landlady/cards/issue/auto", ll, Map.of("roomId", rooms[1]));
        check("Cấp 1 chạm khi người thuê chưa có ảnh => từ chối, báo rõ", noPortrait.status() == 400
                && noPortrait.raw().contains("chưa có ảnh chân dung"), noPortrait.raw());
        String portrait = Base64.getEncoder().encodeToString(photo(new Color(200, 120, 40)));
        check("Cắm thẻ 1", insert(ll, uid[0]).status() == 200);
        Res updUser = call("PUT", "/api/landlady/users/" + t1, ll, Map.of("fullName", "Nguoi Thue Moi", "phoneNumber", "0911111111",
                "identityCard", "012345678901", "role", "TENANT", "status", "ACTIVE", "dateOfBirth", "1998-07-15", "photoBase64", portrait));
        check("Sửa người dùng (tên, ngày sinh, ảnh) => thẻ chờ ghi, cần PIN người thuê", updUser.status() == 200
                && updUser.get("cardSyncMessage").asText("").contains("cần người thuê nhập PIN")
                && "t".equals(psql("select chip_sync_pending from smart_cards where id=" + cardId[0])), updUser.raw());
        check("  ghi xuống thẻ KHÔNG có PIN => chặn", call("POST", "/api/landlady/cards/" + cardId[0] + "/sync", ll, Map.of()).status() == 400);
        Res syn = call("POST", "/api/landlady/cards/" + cardId[0] + "/sync", ll, Map.of("pin", "2703"));
        check("  người thuê nhập PIN => ghi hồ sơ mới xuống chip", syn.status() == 200 && !syn.get("card").path("chipSyncPending").asBoolean(true), syn.raw());
        check("  ảnh không bị trả ngược về trong API", !updUser.json().has("photoBase64") && updUser.get("hasPhoto").asBoolean(), updUser.raw());
        Res rNew = call("POST", "/api/landlady/cards/" + cardId[0] + "/read", ll, Map.of("pin", "2703", "includeImage", true));
        check("  chip có tên mới + ngày sinh mới", "Nguoi Thue Moi".equals(rNew.get("holderName").asText())
                && "15/07/1998".equals(rNew.get("dateOfBirth").asText()), rNew.raw());
        check("  ảnh + thông tin trên chip khớp server", rNew.get("matchesServer").asBoolean() && rNew.get("photoMatchesServer").asBoolean(), rNew.raw());
        check("Server trả ảnh chân dung người thuê cho chủ trọ", call("GET", "/api/landlady/cards/tenant-photo/" + t1, ll, null).status() == 200);
        blank();
        Res auto = call("POST", "/api/landlady/cards/issue/auto", ll, Map.of("roomId", rooms[0]));
        check("Cấp thẻ 1 CHẠM cho phòng 1 (không nhập gì, không gửi ảnh)", auto.status() == 200, auto.raw());
        long autoId = auto.get("card").path("id").asLong();
        String autoUid = auto.get("card").path("cardUid").asText();
        String autoInitialPin = auto.get("initialPin").asText();
        check("  thẻ 1 chạm cũng có PIN ngẫu nhiên, người thuê đổi sang PIN của mình", adoptPin(tenant[0], auto).status() == 200);
        check("  thẻ mới mang đúng tên trong hồ sơ", "Nguoi Thue Moi".equals(auto.get("card").path("holderName").asText()), auto.raw());
        check("  thẻ cũ của phòng 1 tự bị thu hồi", "REVOKED".equals(psql("select status from smart_cards where id=" + cardId[0])));

        // ---------------------------------------------------------------------------------
        sec("12. MÁY QUẸT THẺ (thiết bị trung gian, ký HMAC)");
        String sec = TSEC;
        check("Máy quẹt không ký HMAC => 401", call("POST", "/api/card-gateway/terminal/login", null, Map.of("cardUid", autoUid, "pin", "2703"), false).status() == 401);
        check("Máy quẹt sai khóa bí mật => 401", send(terminalReq("GET", "/cards", null, "sai-khoa-sai-khoa-sai-khoa-sai")).status() == 401);
        HttpRequest once = terminalReq("GET", "/cards", null, sec);
        Res list = send(once);
        check("Liệt kê thẻ trong khay đầu đọc", list.status() == 200 && list.raw().contains(autoUid), list.raw());
        check("Gửi lại đúng request cũ (replay) => 401", send(once).status() == 401);
        Res ins = send(terminalReq("POST", "/insert", Map.of("cardUid", autoUid), sec));
        check("Cho thẻ vào máy => nhận ra chủ thẻ", ins.status() == 200 && "Nguoi Thue Moi".equals(ins.get("holderName").asText())
                && ins.get("pinTriesRemaining").asInt() == 5, ins.raw());
        Res rdr1 = send(terminalReq("GET", "/reader", null, sec));
        check("Máy quẹt dò đầu đọc => thấy thẻ vừa cắm", rdr1.status() == 200 && rdr1.get("cardPresent").asBoolean()
                && autoUid.equals(rdr1.get("cardUid").asText()), rdr1.raw());
        // Trước khi nhập PIN, máy quẹt chỉ thấy dữ liệu của thẻ – họ tên nằm mã hóa trong chip
        check("  chưa nhập PIN => KHÔNG lộ họ tên chủ thẻ", rdr1.get("holderName").isMissingNode(), rdr1.raw());
        long seq1 = rdr1.get("insertSeq").asLong();
        Res ej = send(terminalReq("POST", "/eject", new HashMap<>(), sec));
        Res rdr2 = send(terminalReq("GET", "/reader", null, sec));
        check("Rút thẻ => đầu đọc trống, lượt cắm đổi", ej.status() == 200 && !rdr2.get("cardPresent").asBoolean(true)
                && rdr2.get("insertSeq").asLong() != seq1, rdr2.raw());
        check("  không có thẻ => chip không nhận lệnh", send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "2703"), sec)).status() >= 400);
        check("  máy quẹt KHÔNG tự lấy thẻ khi khe trống", send(terminalReq("POST", "/insert", Map.of("cardUid", autoUid), sec)).status() == 400);
        insert(ll, autoUid);
        check("  khai UID khác thẻ đang trong khe => từ chối",
                send(terminalReq("POST", "/insert", Map.of("cardUid", uid[1]), sec)).status() == 400);
        Res rdr3 = send(terminalReq("GET", "/reader", null, sec));
        check("Cắm lại đúng thẻ cũ => lượt cắm MỚI (máy mở phiên mới)", rdr3.get("cardPresent").asBoolean()
                && rdr3.get("insertSeq").asLong() > rdr2.get("insertSeq").asLong(), rdr3.raw());
        Res bad = send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "0000"), sec));
        check("Nhập sai PIN => chip từ chối, còn 4 lần", bad.status() == 422 && bad.get("pinTriesRemaining").asInt() == 4, bad.raw());
        Res lg = send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "2703"), sec));
        check("Nhập đúng PIN => đọc thông tin giải mã từ chip", lg.status() == 200
                && lg.get("chipInfo").asText().startsWith("Nguoi Thue Moi|15/07/1998|"), lg.raw());
        check("  có ảnh từ chip + số dư 0", !lg.get("imageBase64").asText("").isEmpty() && lg.get("balance").asInt() == 0);
        Res aGate = send(terminalReq("POST", "/access", Map.of("cardUid", autoUid, "pin", "2703", "action", "GATE_OPEN", "note", "E2E GATE_OPEN"), sec));
        check("Máy quẹt: GATE_OPEN (PIN + chip ký RSA)", aGate.status() == 200 && aGate.get("granted").asBoolean(), aGate.raw());
        // Mượn / trả đồ không còn đi qua /access (có luồng riêng chọn đồ trong danh sách shared_items)
        for (String act : List.of("ITEM_BORROW", "ITEM_RETURN")) {
            Res a = send(terminalReq("POST", "/access", Map.of("cardUid", autoUid, "pin", "2703", "action", act), sec));
            check("  " + act + " qua /access => từ chối", a.status() == 400, a.raw());
        }
        // device_id = mã cây đã ký request (X-Gateway-Id, khóa riêng từng cây) – terminalReq ký là MAY-QUET-01
        String nk = psql("select count(*) filter (where action='GATE_OPEN' and granted)||'/'||count(*) filter (where action like 'ITEM%' and granted)"
                + " from card_access_logs where card_id=" + autoId + " and device_id='MAY-QUET-01'");
        check("  nhật ký ghi đúng mã máy quẹt MAY-QUET-01 (1 lần mở cổng, 0 mượn/trả)", nk.equals("1/0"), nk);
        Res aBadPin = send(terminalReq("POST", "/access", Map.of("cardUid", autoUid, "pin", "1111", "action", "GATE_OPEN"), sec));
        check("Sai PIN khi mở cổng => không mở", aBadPin.status() >= 400 || !aBadPin.get("granted").asBoolean(true), aBadPin.raw());
        Res aBadAct = send(terminalReq("POST", "/access", Map.of("cardUid", autoUid, "pin", "2703", "action", "HACK"), sec));
        check("Chức năng lạ => từ chối", aBadAct.status() == 400, aBadAct.raw());
        // Máy quẹt không nạp tiền – chỉ chủ trọ nạp (OTP của người thuê, không cần PIN)
        Res mTerm = send(terminalReq("POST", "/wallet/otp", Map.of("cardUid", autoUid, "type", "CREDIT", "amount", 3000), sec));
        check("Máy quẹt KHÔNG nạp tiền", mTerm.status() == 400, mTerm.raw());
        String autoBase = "/api/landlady/cards/" + autoId;
        Res mo = call("POST", autoBase + "/wallet/otp", ll, Map.of("type", "CREDIT", "amount", 3000));
        check("Chủ trọ nạp tiền: server gửi OTP về app người thuê", mo.status() == 200, mo.raw());
        String mReq = mo.get("requestId").asText(), mCode = tenantOtp(tenant[0], mReq);
        Res mBadOtp = call("POST", autoBase + "/credit", ll, Map.of("amount", 3000, "requestId", mReq,
                "otp", mCode.equals("000000") ? "111111" : "000000"));
        check("  SAI OTP => server chặn", mBadOtp.status() == 400, mBadOtp.raw());
        Res mOk = call("POST", autoBase + "/credit", ll, Map.of("amount", 3000, "requestId", mReq, "otp", mCode));
        check("  đúng OTP => chip nạp 3.000, biên lai hợp lệ", mOk.status() == 200 && mOk.get("balance").asInt() == 3000
                && mOk.get("macValid").asBoolean(), mOk.raw());
        Thread.sleep(15500);
        Res po = send(terminalReq("POST", "/wallet/otp", Map.of("cardUid", autoUid, "type", "DEBIT", "amount", 1200), sec));
        Res pOk = send(terminalReq("POST", "/wallet/execute", Map.of("cardUid", autoUid, "type", "DEBIT", "amount", 1200,
                "requestId", po.get("requestId").asText(), "otp", tenantOtp(tenant[0], po.get("requestId").asText()), "pin", "2703"), sec));
        check("Thanh toán 1.200 tại máy quẹt => còn 1.800", pOk.status() == 200 && pOk.get("balance").asInt() == 1800, pOk.raw());
        Res cpTerm = send(terminalReq("POST", "/pin/change", Map.of("cardUid", autoUid, "oldPin", "2703", "newPin", "1357"), sec));
        check("Đổi PIN tại máy quẹt", cpTerm.status() == 200, cpTerm.raw());
        check("  PIN cũ không còn dùng được", send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "2703"), sec)).status() == 422);
        check("  PIN mới dùng được", send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "1357"), sec)).status() == 200);

        // ---- Quên PIN: tự đặt lại nhiều lớp tại máy quẹt (PIN ban đầu + CCCD + ngày sinh) ----
        Map<String, Object> forgot = new HashMap<>(Map.of("cardUid", autoUid, "initialPin", autoInitialPin,
                "identityNumber", "012345678901", "dateOfBirth", "1998-07-15", "newPin", "864209"));
        Map<String, Object> wrongId = new HashMap<>(forgot);
        wrongId.put("identityNumber", "999999999999");
        Res fBad = send(terminalReq("POST", "/pin/forgot", wrongId, sec));
        check("Quên PIN: sai CCCD => từ chối (còn 4 lần)", fBad.status() == 400 && fBad.raw().contains("còn 4"), fBad.raw());
        Map<String, Object> wrongPin = new HashMap<>(forgot);
        wrongPin.put("initialPin", autoInitialPin.equals("000000") ? "111111" : "000000");
        check("  sai PIN ban đầu => từ chối", send(terminalReq("POST", "/pin/forgot", wrongPin, sec)).status() == 400);
        Map<String, Object> wrongDob = new HashMap<>(forgot);
        wrongDob.put("dateOfBirth", "1998-07-16");
        check("  sai ngày sinh => từ chối", send(terminalReq("POST", "/pin/forgot", wrongDob, sec)).status() == 400);
        check("  PIN 1357 vẫn còn nguyên", send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "1357"), sec)).status() == 200);
        Res fOk = send(terminalReq("POST", "/pin/forgot", forgot, sec));
        check("  đúng cả 3 lớp => chip đặt PIN mới", fOk.status() == 200, fOk.raw());
        check("  PIN cũ 1357 hết tác dụng", send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "1357"), sec)).status() == 422);
        check("  PIN mới 864209 dùng được", send(terminalReq("POST", "/login", Map.of("cardUid", autoUid, "pin", "864209"), sec)).status() == 200);
        for (int i = 0; i < 5; i++) send(terminalReq("POST", "/pin/forgot", wrongId, sec));
        Res fLocked = send(terminalReq("POST", "/pin/forgot", forgot, sec));
        check("  sai 5 lần => khóa tự đặt lại, đúng thông tin cũng bị từ chối", fLocked.status() == 400 && fLocked.raw().contains("chủ trọ"), fLocked.raw());
        Res aRq = call("POST", "/api/landlady/cards/" + autoId + "/pin/reset/request", ll, null);
        Res aRs = call("POST", "/api/landlady/cards/" + autoId + "/pin/reset/confirm", ll,
                Map.of("requestId", aRq.get("requestId").asText(), "code", tenantOtp(tenant[0], aRq.get("requestId").asText())));
        String aPin = aRs.get("newPin").asText("");
        check("  nhờ chủ trọ (mã gửi về app) => PIN ngẫu nhiên mới", aRs.status() == 200 && aPin.matches("\\d{6}"), aRs.raw());
        Map<String, Object> fAgain = new HashMap<>(forgot);
        fAgain.put("initialPin", aPin);
        fAgain.put("newPin", "1357");
        check("  sau khi chủ trọ đặt lại, tự đặt lại dùng được lại (PIN ban đầu = PIN mới cấp)",
                send(terminalReq("POST", "/pin/forgot", fAgain, sec)).status() == 200);
        check("App người thuê (JWT) không gọi được API máy quẹt", call("POST", "/api/card-gateway/terminal/login", tenant[0],
                Map.of("cardUid", autoUid, "pin", "1357")).status() == 401);

        summary();
    }

    static void summary() {
        System.out.println("\n==================== TỔNG: " + pass + " PASS, " + fail + " FAIL ====================");
        failures.forEach(f -> System.out.println("  FAIL: " + f));
        assertEquals(0, fail, "Có kiểm thử thất bại: " + String.join(" | ", failures));
    }
}
