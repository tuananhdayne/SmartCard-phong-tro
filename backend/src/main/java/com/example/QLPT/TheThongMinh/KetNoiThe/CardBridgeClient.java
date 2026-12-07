package com.example.QLPT.TheThongMinh.KetNoiThe;

import com.example.QLPT.TheThongMinh.BaoMat.CardGatewaySigner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server -> Card Bridge (dự án Java Card, package bridge). Mọi request đều ký HMAC.
 * Bridge chỉ là "ống dẫn APDU": khóa MAC admin & việc verify RSA đều nằm ở server.
 */
@Component
@RequiredArgsConstructor
public class CardBridgeClient {

    private static final Logger LOG = LoggerFactory.getLogger(CardBridgeClient.class);

    // 1 HttpClient dùng chung (connection pool) – không tạo mới mỗi request
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    private final ObjectMapper mapper;
    private final CardGatewaySigner signer;

    @Value("${app.card.bridge-url}")
    private String bridgeUrl;

    @Value("${app.card.gateway-id:SERVER}")
    private String serverId;

    // ============================ ĐẦU ĐỌC ============================
    public JsonNode status() { return get("/bridge/status"); }
    public JsonNode publicKey() { return get("/bridge/card/public-key"); }
    public JsonNode ejectCard() { return post("/bridge/reader/eject", Map.of()); }
    public JsonNode resetReader() { return post("/bridge/reader/reset", Map.of()); }

    public JsonNode slots() { return post("/bridge/reader/slots", Map.of()); }

    // ============================ KÊNH BẢO MẬT ============================
    /** Nonce 16 byte dùng 1 lần do chip sinh – server ký kèm để chống phát lại. */
    public JsonNode challenge(String uid) {
        return post("/bridge/card/challenge", body(uid, "op", "challenge"));
    }

    /** state (BLANK | PERSONALIZED), pinTriesRemaining, txCounter. */
    public JsonNode cardStatus(String uid) {
        return post("/bridge/card/status", body(uid, "op", "status"));
    }

    /** Nạp public key server RIÊNG của thẻ vào chip (chip chỉ nhận khi còn trắng). */
    public JsonNode setServerKey(String uid, String modulusHex, String exponentHex) {
        Map<String, Object> b = body(uid, "modulusHex", modulusHex);
        b.put("exponentHex", exponentHex);
        return post("/bridge/card/server-key", b);
    }

    // ============================ THẺ ============================
    /**
     * PIN thẻ phải gồm 4-8 chữ số. Kiểm ở đây (mọi đường xuống chip đều qua class này: kiosk, chủ trọ, cây quẹt)
     * để input rác bị chặn ngay ở server với lỗi rõ ràng, không đi tới bridge/chip.
     */
    public static String requirePin(String pin, String field) {
        if (pin == null || !pin.trim().matches("[0-9]{4,8}")) {
            throw new IllegalArgumentException(field + " phải gồm 4-8 chữ số");
        }
        return pin.trim();
    }

    public JsonNode verifyPin(String uid, String pin) {
        return post("/bridge/card/pin/verify", body(uid, "pin", requirePin(pin, "PIN")));
    }

    public JsonNode changePin(String uid, String oldPin, String newPin) {
        Map<String, Object> b = body(uid, "oldPin", requirePin(oldPin, "PIN cũ"));
        b.put("newPin", requirePin(newPin, "PIN mới"));
        return post("/bridge/card/pin/change", b);
    }

    public JsonNode adminPin(String uid, boolean reset, String adminPayloadHex) {
        Map<String, Object> b = body(uid, "action", reset ? "RESET" : "UNBLOCK");
        b.put("adminPayloadHex", adminPayloadHex);
        return post("/bridge/card/pin/admin", b);
    }

    /** Ghi vùng dữ liệu offline vào chip (payload = dữ liệu || chữ ký server). */
    public JsonNode setOffline(String uid, String adminPayloadHex) {
        return post("/bridge/card/offline/set", body(uid, "adminPayloadHex", adminPayloadHex));
    }

    /** Ghi trạng thái KHÓA vào chip (lệnh quản trị có chữ ký server). */
    public JsonNode lockCard(String uid, String adminPayloadHex) {
        Map<String, Object> b = body(uid, "action", "LOCK");
        b.put("adminPayloadHex", adminPayloadHex);
        return post("/bridge/card/pin/admin", b);
    }

    public JsonNode writeInfo(String uid, String adminPayloadHex, String infoText) {
        Map<String, Object> b = body(uid, "adminPayloadHex", adminPayloadHex);
        b.put("infoText", infoText);
        return post("/bridge/card/info", b);
    }

    public JsonNode writeImage(String uid, String adminPayloadHex, byte[] jpeg) {
        Map<String, Object> b = body(uid, "adminPayloadHex", adminPayloadHex);
        b.put("imageHex", HexFormat.of().withUpperCase().formatHex(jpeg));
        return post("/bridge/card/image", b);
    }

    public JsonNode readAll(String uid, String pin, boolean includeImage) {
        Map<String, Object> b = body(uid, "pin", requirePin(pin, "PIN"));
        b.put("includeImage", includeImage);
        return post("/bridge/card/read", b);
    }

    public JsonNode sign(String uid, String challengeHex) {
        return post("/bridge/card/sign", body(uid, "challengeHex", challengeHex));
    }

    /** Nạp tiền: không cần PIN (pin có thể null) – chip chỉ cộng tiền khi lệnh có chữ ký server + nonce. */
    public JsonNode credit(String uid, String pin, String payloadHex) {
        Map<String, Object> b = body(uid, "pin", pin);
        b.put("payloadHex", payloadHex);
        return post("/bridge/card/credit", b);
    }

    public JsonNode debit(String uid, String pin, String payloadHex) {
        Map<String, Object> b = body(uid, "pin", requirePin(pin, "PIN"));
        b.put("payloadHex", payloadHex);
        return post("/bridge/card/debit", b);
    }

    public JsonNode balance(String uid, String pin) {
        return post("/bridge/card/balance", body(uid, "pin", requirePin(pin, "PIN")));
    }

    // ============================ HTTP ============================
    private static Map<String, Object> body(String expectedUid, String k, Object v) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (expectedUid != null) m.put("expectedCardUid", expectedUid);
        m.put(k, v);
        return m;
    }

    private JsonNode get(String path) {
        return send("GET", path, new byte[0]);
    }

    private JsonNode post(String path, Map<String, Object> payload) {
        try {
            return send("POST", path, mapper.writeValueAsBytes(payload));
        } catch (CardBridgeException e) {
            throw e;
        } catch (Exception e) {
            throw new CardBridgeException(500, "Lỗi tạo request bridge: " + e.getMessage());
        }
    }

    private JsonNode send(String method, String path, byte[] body) {
        long ts = System.currentTimeMillis();
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(bridgeUrl + path))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header(CardGatewaySigner.H_ID, serverId)
                .header(CardGatewaySigner.H_TS, String.valueOf(ts))
                .header(CardGatewaySigner.H_SIG, signer.sign(ts, method, path, body));
        rb = "GET".equals(method) ? rb.GET() : rb.POST(HttpRequest.BodyPublishers.ofByteArray(body));

        HttpResponse<byte[]> res;
        try {
            res = HTTP.send(rb.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (ConnectException e) {
            throw new CardBridgeException(503, "Không kết nối được Card Bridge (" + bridgeUrl + "). Hãy chạy gradlew :applet:runBridge");
        } catch (HttpTimeoutException e) {
            throw new CardBridgeException(504, "Card Bridge phản hồi quá lâu");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CardBridgeException(503, "Bị gián đoạn khi gọi Card Bridge");
        } catch (Exception e) {
            throw new CardBridgeException(503, "Lỗi gọi Card Bridge: " + e.getMessage());
        }

        JsonNode json;
        try {
            json = mapper.readTree(res.body());
        } catch (Exception e) {
            throw new CardBridgeException(502, "Card Bridge trả dữ liệu không hợp lệ");
        }
        if (res.statusCode() >= 400) {
            String msg = json.path("message").asText("Lỗi thẻ");
            LOG.warn("[CardBridge] {} {} -> {} {}", method, path, res.statusCode(), msg);
            int status = switch (res.statusCode()) {
                case 400 -> 400;
                case 401 -> 502; // Server & bridge lệch secret
                case 409 -> 409; // Sai thẻ trong đầu đọc
                case 422 -> 422; // Thẻ trả SW lỗi (sai PIN, khóa...)
                default -> 502;
            };
            Integer tries = json.has("pinTriesRemaining") ? json.get("pinTriesRemaining").asInt() : null;
            throw new CardBridgeException(status, msg, json.path("sw").asText(null), tries);
        }
        return json;
    }
}
