package main;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kiểm thử xác thực HMAC trên CardBridgeServer (B01-B07) và validate input của bridge (B08-B13).
 */
class BridgeHmacTest {

    private static boolean started;

    @BeforeAll
    static void startBridge() throws IOException {
        if (!started) {
            CardBridgeServer.start(new CardService());
            started = true;
        }
    }

    @Test
    void b07_bridgeListensOnLoopbackByDefault() throws Exception {
        String old = System.getProperty("bridge.host");
        System.clearProperty("bridge.host");
        try {
            assertTrue(CardBridgeServer.bindAddress().getAddress().isLoopbackAddress());
        } finally {
            if (old != null) System.setProperty("bridge.host", old);
        }
    }

    @Test
    void b01_missingSignatureHeadersReturns401() throws Exception {
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        int status = sendPost("/bridge/status", body, null);
        assertEquals(401, status);
    }

    @Test
    void b02_expiredTimestampReturns401() throws Exception {
        String path = "/bridge/status";
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis() - 61_000L;
        String sig = CardService.sign(CardService.GATEWAY_SECRET, ts, "POST", path, body);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Gateway-Timestamp", String.valueOf(ts));
        headers.put("X-Gateway-Signature", sig);

        assertEquals(401, sendPost(path, body, headers));
    }

    @Test
    void b03_tamperedBodyReturns401() throws Exception {
        String path = "/bridge/status";
        byte[] bodyA = "{\"action\":\"A\"}".getBytes(StandardCharsets.UTF_8);
        byte[] bodyB = "{\"action\":\"B\"}".getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis();
        String sig = CardService.sign(CardService.GATEWAY_SECRET, ts, "POST", path, bodyA);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Gateway-Timestamp", String.valueOf(ts));
        headers.put("X-Gateway-Signature", sig);

        assertEquals(401, sendPost(path, bodyB, headers));
    }

    @Test
    void b04_validSignedRequestReturns200() throws Exception {
        String path = "/bridge/status";
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis();
        String sig = CardService.sign(CardService.GATEWAY_SECRET, ts, "POST", path, body);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Gateway-Timestamp", String.valueOf(ts));
        headers.put("X-Gateway-Signature", sig);

        assertEquals(200, sendPost(path, body, headers));
    }

    @Test
    void b05_replayedRequestRejectedWith401() throws Exception {
        String path = "/bridge/status";
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis();
        String sig = CardService.sign(CardService.GATEWAY_SECRET, ts, "POST", path, body);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Gateway-Timestamp", String.valueOf(ts));
        headers.put("X-Gateway-Signature", sig);

        assertEquals(200, sendPost(path, body, headers));
        assertEquals(401, sendPost(path, body, headers));
    }

    @Test
    void b06_kioskCallingDisallowedPathReturns403() throws Exception {
        String path = "/bridge/card/credit";
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis();
        String sig = CardService.sign(CardService.KIOSK_SECRET, ts, "POST", path, body);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Gateway-Id", CardService.KIOSK_ID);
        headers.put("X-Gateway-Timestamp", String.valueOf(ts));
        headers.put("X-Gateway-Signature", sig);

        assertEquals(403, sendPost(path, body, headers));
    }

    /** Gửi request ký đúng bằng khóa server<->đầu đọc, trả HTTP status. */
    private static int signedPost(String path, String json) throws Exception {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Gateway-Timestamp", String.valueOf(ts));
        headers.put("X-Gateway-Signature", CardService.sign(CardService.GATEWAY_SECRET, ts, "POST", path, body));
        return sendPost(path, body, headers);
    }

    @Test
    void b08_pinWithLettersRejected400() throws Exception {
        assertEquals(400, signedPost("/bridge/card/pin/verify", "{\"pin\":\"12ab\"}"));
    }

    @Test
    void b09_pinWrongLengthRejected400() throws Exception {
        assertEquals(400, signedPost("/bridge/card/pin/verify", "{\"pin\":\"123\"}"));
        assertEquals(400, signedPost("/bridge/card/pin/verify", "{\"pin\":\"123456789\"}"));
        assertEquals(400, signedPost("/bridge/card/pin/verify", "{}"));
    }

    @Test
    void b10_unknownAdminActionRejected400() throws Exception {
        assertEquals(400, signedPost("/bridge/card/pin/admin", "{\"action\":\"FOO\",\"adminPayloadHex\":\"00\"}"));
    }

    @Test
    void b11_invalidHexRejected() {
        assertThrows(IllegalArgumentException.class, () -> CardService.hexToBytes("abc"));
        assertThrows(IllegalArgumentException.class, () -> CardService.hexToBytes("zz"));
        assertEquals(2, CardService.hexToBytes("0aFF").length);
    }

    @Test
    void b12_oversizedBodyRejected413() throws Exception {
        StringBuilder big = new StringBuilder("{\"imageHex\":\"");
        while (big.length() <= CardBridgeServer.MAX_BODY_BYTES) big.append("00");
        big.append("\"}");
        assertEquals(413, signedPost("/bridge/card/image", big.toString()));
    }

    @Test
    void b13_payPinInvalidAmountRejected400() throws Exception {
        assertEquals(400, signedPost("/bridge/card/pay-pin", "{\"pin\":\"2703\",\"amount\":\"0\"}"));
        assertEquals(400, signedPost("/bridge/card/pay-pin", "{\"pin\":\"2703\",\"amount\":\"30001\"}"));
        assertEquals(400, signedPost("/bridge/card/pay-pin", "{\"pin\":\"2703\",\"amount\":\"abc\"}"));
    }

    private static int sendPost(String path, byte[] body, Map<String, String> headers) throws Exception {
        URL url = new URL("http://localhost:" + CardBridgeServer.PORT + path);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        try (OutputStream os = conn.getOutputStream()) {
            if (body != null && body.length > 0) {
                os.write(body);
            }
        }
        return conn.getResponseCode();
    }
}
