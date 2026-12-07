package com.example.QLPT.TheThongMinh.BaoMat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chữ ký HMAC-SHA256 cho kênh Server <-> Card Bridge (dùng 2 chiều, chung 1 secret).
 *   chuỗi ký = timestamp \n METHOD \n path \n SHA256_HEX(body)
 * PHẢI khớp 100% với bridge.security.HmacAuth bên dự án Java Card.
 */
@Component
public class CardGatewaySigner {

    public static final String H_ID = "X-Gateway-Id";
    public static final String H_TS = "X-Gateway-Timestamp";
    public static final String H_SIG = "X-Gateway-Signature";
    private static final long MAX_SKEW_MS = 60_000;

    private final byte[] secret;
    /** Khóa riêng từng cây quẹt (chỉ dùng cho /api/card-gateway/terminal/**). */
    private final Map<String, byte[]> terminalSecrets = new ConcurrentHashMap<>();
    private final Map<String, Long> usedSignatures = new ConcurrentHashMap<>();

    public CardGatewaySigner(@Value("${app.card.gateway-secret}") String secret,
                             @Value("${app.card.terminal-secrets:}") String terminals) {
        if (secret == null || secret.length() < 24) {
            throw new IllegalStateException("app.card.gateway-secret phải dài tối thiểu 24 ký tự");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        for (String p : terminals.split(",")) {
            int i = p.indexOf('=');
            if (i <= 0) continue;
            String id = p.substring(0, i).trim(), s = p.substring(i + 1).trim();
            if (s.length() < 24) throw new IllegalStateException("Khóa cây " + id + " phải dài tối thiểu 24 ký tự");
            if (s.equals(secret)) throw new IllegalStateException("Khóa cây " + id + " KHÔNG được trùng khóa server<->đầu đọc");
            terminalSecrets.put(id, s.getBytes(StandardCharsets.UTF_8));
        }
    }

    public String sign(long timestamp, String method, String path, byte[] body) {
        return sign(secret, timestamp, method, path, body);
    }

    private static String sign(byte[] secret, long timestamp, String method, String path, byte[] body) {
        try {
            String canonical = timestamp + "\n" + method.toUpperCase() + "\n" + path + "\n" + sha256Hex(body);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Lỗi ký HMAC gateway", e);
        }
    }

    /** @return null nếu hợp lệ, ngược lại là lý do từ chối. */
    public String verify(String tsHeader, String sigHeader, String method, String path, byte[] body) {
        return verify(secret, tsHeader, sigHeader, method, path, body);
    }

    /** Cây quẹt: kiểm bằng khóa RIÊNG của đúng cây ghi trong X-Gateway-Id. */
    public String verifyTerminal(String terminalId, String tsHeader, String sigHeader, String method, String path, byte[] body) {
        byte[] k = terminalId == null ? null : terminalSecrets.get(terminalId);
        if (k == null) return "Cây quẹt chưa được đăng ký";
        return verify(k, tsHeader, sigHeader, method, path, body);
    }

    private String verify(byte[] secret, String tsHeader, String sigHeader, String method, String path, byte[] body) {
        if (tsHeader == null || sigHeader == null) return "Thiếu chữ ký gateway";
        long ts;
        try {
            ts = Long.parseLong(tsHeader);
        } catch (NumberFormatException e) {
            return "Timestamp không hợp lệ";
        }
        long now = System.currentTimeMillis();
        if (Math.abs(now - ts) > MAX_SKEW_MS) return "Request quá hạn";
        String expected = sign(secret, ts, method, path, body);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sigHeader.getBytes(StandardCharsets.UTF_8))) {
            return "Sai chữ ký HMAC";
        }
        usedSignatures.entrySet().removeIf(e -> now - e.getValue() > 2 * MAX_SKEW_MS);
        if (usedSignatures.putIfAbsent(sigHeader, now) != null) return "Request bị phát lại (replay)";
        return null;
    }

    private static String sha256Hex(byte[] body) throws Exception {
        return HexFormat.of().withUpperCase().formatHex(
                MessageDigest.getInstance("SHA-256").digest(body == null ? new byte[0] : body));
    }
}
