package main;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CardBridgeServer {

    public static final int PORT = 8088;

    public static void main(String[] args) throws IOException {
        start(new CardService());
    }

    /**
     * Mặc định chỉ nghe localhost (server Spring Boot, cây quẹt, thẻ cứng đều chạy cùng máy).
     * Cần cho máy khác gọi vào (vd. cây quẹt trên máy Windows khác): chạy với -Dbridge.host=0.0.0.0
     */
    static InetSocketAddress bindAddress() throws IOException {
        String host = System.getProperty("bridge.host", "").trim();
        return host.isEmpty()
                ? new InetSocketAddress(InetAddress.getLoopbackAddress(), PORT)
                : new InetSocketAddress(InetAddress.getByName(host), PORT);
    }

    public static void start(CardService svc) throws IOException {
        HttpServer server = HttpServer.create(bindAddress(), 0);

        // Đầu đọc
        server.createContext("/bridge/status",          ex -> handle(ex, body -> svc.status()));
        server.createContext("/bridge/card/public-key", ex -> handle(ex, body -> svc.publicKey()));
        server.createContext("/bridge/reader/new-card", ex -> handle(ex, body -> svc.createAndInsertNewCard()));
        server.createContext("/bridge/reader/insert",   ex -> handle(ex, body -> svc.insertSlot(getStr(body, "slot"))));
        // Thẻ cứng (the_1_<UID>.bat…) cắm vào khe đầu đọc của cây
        server.createContext("/bridge/reader/insert-file", ex -> handle(ex, body -> svc.insertFile(getStr(body, "file"))));
        server.createContext("/bridge/reader/eject",    ex -> handle(ex, body -> svc.ejectCard()));
        server.createContext("/bridge/reader/reset",    ex -> handle(ex, body -> svc.resetReader()));
        server.createContext("/bridge/reader/slots",    ex -> handle(ex, body -> svc.listSlots()));

        // Kênh bảo mật: nonce chống phát lại, trạng thái thẻ, cá nhân hóa (nạp public key server riêng của thẻ)
        server.createContext("/bridge/card/challenge",  ex -> handle(ex, body -> svc.challenge(getStr(body, "expectedCardUid"))));
        server.createContext("/bridge/card/status",     ex -> handle(ex, body -> svc.cardStatus(getStr(body, "expectedCardUid"))));
        server.createContext("/bridge/card/server-key", ex -> handle(ex, body ->
                svc.setServerKey(getStr(body, "expectedCardUid"), getStr(body, "modulusHex"), getStr(body, "exponentHex"))));

        // Thẻ & PIN
        server.createContext("/bridge/card/pin/verify", ex -> handle(ex, body ->
                svc.verifyPin(getStr(body, "expectedCardUid"), getStr(body, "pin"))));
        server.createContext("/bridge/card/pin/change", ex -> handle(ex, body ->
                svc.changePin(getStr(body, "expectedCardUid"), getStr(body, "oldPin"), getStr(body, "newPin"))));
        server.createContext("/bridge/card/pin/admin",  ex -> handle(ex, body ->
                svc.adminPin(getStr(body, "expectedCardUid"), getStr(body, "action"), getStr(body, "adminPayloadHex"))));

        // Dữ liệu AES & Ký RSA
        server.createContext("/bridge/card/info",  ex -> handle(ex, body ->
                svc.writeInfo(getStr(body, "expectedCardUid"), getStr(body, "adminPayloadHex"), getStr(body, "infoText"))));
        server.createContext("/bridge/card/image", ex -> handle(ex, body ->
                svc.writeImage(getStr(body, "expectedCardUid"), getStr(body, "adminPayloadHex"), getStr(body, "imageHex"))));
        server.createContext("/bridge/card/read",  ex -> handle(ex, body ->
                svc.readAll(getStr(body, "expectedCardUid"), getStr(body, "pin"), getBool(body, "includeImage"))));
        server.createContext("/bridge/card/sign",  ex -> handle(ex, body ->
                svc.signChallenge(getStr(body, "expectedCardUid"), getStr(body, "challengeHex"))));

        // Ví điện tử MAC
        server.createContext("/bridge/card/credit",  ex -> handle(ex, body ->
                svc.credit(getStr(body, "expectedCardUid"), getStr(body, "pin"), getStr(body, "payloadHex"))));
        server.createContext("/bridge/card/debit",   ex -> handle(ex, body ->
                svc.debit(getStr(body, "expectedCardUid"), getStr(body, "pin"), getStr(body, "payloadHex"))));
        server.createContext("/bridge/card/balance", ex -> handle(ex, body ->
                svc.balance(getStr(body, "expectedCardUid"), getStr(body, "pin"))));

        // Vùng dữ liệu offline + trả bằng PIN (máy quẹt mất kết nối server)
        server.createContext("/bridge/card/offline/set", ex -> handle(ex, body ->
                svc.setOffline(getStr(body, "expectedCardUid"), getStr(body, "adminPayloadHex"))));
        server.createContext("/bridge/card/offline/get", ex -> handle(ex, body ->
                svc.getOffline(getStr(body, "expectedCardUid"), getStr(body, "pin"))));
        server.createContext("/bridge/card/pay-pin", ex -> handle(ex, body ->
                svc.payPin(getStr(body, "expectedCardUid"), getStr(body, "pin"), Integer.parseInt(getStr(body, "amount").trim()))));

        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("🚀 Virtual Smart Card Bridge (/bridge/**) dang chay tai http://localhost:" + PORT);
    }

    @FunctionalInterface
    interface BridgeAction {
        CardService.BridgeResult run(String body) throws Exception;
    }

    private static void handle(HttpExchange ex, BridgeAction action) throws IOException {
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        byte[] rawBody = readBytes(ex.getRequestBody());
        if (rawBody == null) {
            send(ex, 413, "{\"message\":\"Request quá lớn (tối đa " + MAX_BODY_BYTES / 1024 + "KB)\"}");
            return;
        }

        String idHeader = ex.getRequestHeaders().getFirst("X-Gateway-Id");
        String tsHeader = ex.getRequestHeaders().getFirst("X-Gateway-Timestamp");
        String sigHeader = ex.getRequestHeaders().getFirst("X-Gateway-Signature");
        String path = ex.getRequestURI().getPath();
        boolean laCay = CardService.KIOSK_ID.equals(idHeader);
        if (laCay && !KIOSK_PATHS.contains(path)) {
            // Cây chỉ được các lệnh chip TỰ KIỂM; cấp thẻ, lệnh quản trị, nạp/trừ có chữ ký server… chỉ server gọi
            send(ex, 403, "{\"message\":\"Cây quẹt không được dùng lệnh này của đầu đọc\"}");
            return;
        }
        if (!verifyHmac(laCay ? CardService.KIOSK_SECRET : CardService.GATEWAY_SECRET,
                tsHeader, sigHeader, ex.getRequestMethod(), path, rawBody)) {
            send(ex, 401, "{\"message\":\"Sai chữ ký HMAC gateway\"}");
            return;
        }

        CardService.BridgeResult res;
        try {
            String bodyStr = new String(rawBody, StandardCharsets.UTF_8);
            res = action.run(bodyStr);
        } catch (IllegalArgumentException e) { // input sai định dạng (PIN, hex, số tiền, action…) => 400, không phải lỗi bridge
            res = new CardService.BridgeResult(400, "{\"message\":\"" + String.valueOf(e.getMessage()).replace("\\", "/").replace("\"", "'") + "\"}");
        } catch (Throwable e) { // Bắt cả Error để luôn trả lời, không để server chờ tới timeout
            res = new CardService.BridgeResult(500, "{\"message\":\"Lỗi bridge: " + String.valueOf(e.getMessage()).replace("\\", "/").replace("\"", "'") + "\"}");
        }
        send(ex, res.httpStatus, res.jsonBody);
    }

    /**
     * Lệnh cây quẹt được gọi thẳng (dùng khi mất server): chip tự kiểm PIN / cờ ủy quyền, không lệnh nào ghi được
     * dữ liệu cần chữ ký server (cấp thẻ, nạp tiền, khóa/mở khóa, ghi cờ ủy quyền…).
     */
    private static final java.util.Set<String> KIOSK_PATHS = new java.util.HashSet<>(java.util.Arrays.asList(
            "/bridge/status", "/bridge/reader/eject", "/bridge/card/pin/verify", "/bridge/card/read",
            "/bridge/card/pin/change", "/bridge/card/offline/get", "/bridge/card/pay-pin"));

    private static final long MAX_SKEW_MS = 60_000L;
    /** Chữ ký đã dùng (chống phát lại trong cửa sổ ±60s), giống CardGatewaySigner phía server. */
    private static final Map<String, Long> USED_SIGNATURES = new ConcurrentHashMap<>();

    private static boolean verifyHmac(String secret, String tsHeader, String sigHeader, String method, String path, byte[] body) {
        if (tsHeader == null || sigHeader == null) return false;
        try {
            long ts = Long.parseLong(tsHeader);
            long now = System.currentTimeMillis();
            if (Math.abs(now - ts) > MAX_SKEW_MS) return false;
            String expected = CardService.sign(secret, ts, method, path, body);
            if (!MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    sigHeader.getBytes(StandardCharsets.UTF_8))) {
                return false;
            }
            // Request hợp lệ chỉ được dùng 1 lần; giữ chữ ký 2×cửa sổ là đủ vì quá hạn thì đã bị chặn bởi timestamp
            USED_SIGNATURES.entrySet().removeIf(e -> now - e.getValue() > 2 * MAX_SKEW_MS);
            return USED_SIGNATURES.putIfAbsent(sigHeader, now) == null;
        } catch (Exception e) {
            return false;
        }
    }

    private static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    /** Ảnh thẻ tối đa 3KB => ~6KB hex; 64KB dư sức mà vẫn chặn request khổng lồ làm tràn RAM (đọc trước khi kiểm HMAC). */
    static final int MAX_BODY_BYTES = 64 * 1024;

    /** @return body, hoặc null nếu vượt MAX_BODY_BYTES. */
    private static byte[] readBytes(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int len;
        while ((len = is.read(buf)) != -1) {
            if (baos.size() + len > MAX_BODY_BYTES) return null;
            baos.write(buf, 0, len);
        }
        return baos.toByteArray();
    }

    /**
     * Lấy giá trị chuỗi theo key trong JSON phẳng. Duyệt tay (không dùng regex đệ quy:
     * regex cũ bị StackOverflowError với chuỗi dài như ảnh hex ~6KB => bridge treo).
     */
    static String getStr(String json, String key) {
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        while (i >= 0) {
            int j = i + needle.length();
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
            if (j < json.length() && json.charAt(j) == ':') {
                j++;
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                if (j >= json.length() || json.charAt(j) != '"') return "";
                StringBuilder sb = new StringBuilder();
                for (int k = j + 1; k < json.length(); k++) {
                    char c = json.charAt(k);
                    if (c == '"') return sb.toString();
                    if (c == '\\' && k + 1 < json.length()) {
                        char n = json.charAt(++k);
                        switch (n) {
                            case 'n': sb.append('\n'); break;
                            case 't': sb.append('\t'); break;
                            case 'r': sb.append('\r'); break;
                            case 'u':
                                if (k + 4 < json.length()) {
                                    sb.append((char) Integer.parseInt(json.substring(k + 1, k + 5), 16));
                                    k += 4;
                                }
                                break;
                            default: sb.append(n);
                        }
                    } else {
                        sb.append(c);
                    }
                }
                return "";
            }
            i = json.indexOf(needle, i + 1);
        }
        return "";
    }

    private static boolean getBool(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)").matcher(json);
        return m.find() && Boolean.parseBoolean(m.group(1));
    }
}