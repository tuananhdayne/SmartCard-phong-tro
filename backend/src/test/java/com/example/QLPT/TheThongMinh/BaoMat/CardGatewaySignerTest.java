package com.example.QLPT.TheThongMinh.BaoMat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test cho CardGatewaySigner (C01-C11).
 */
class CardGatewaySignerTest {

    private static final String GW_SECRET = "gateway-secret-at-least-24-chars";
    private static final String TERMINAL_SECRET = "terminal-secret-at-least-24-char";

    private CardGatewaySigner signer;

    @BeforeEach
    void setUp() {
        signer = new CardGatewaySigner(GW_SECRET, "MAY-01=" + TERMINAL_SECRET);
    }

    @Test
    void c01_secretShorterThan24Throws() {
        assertThrows(IllegalStateException.class,
                () -> new CardGatewaySigner("12345678901234567890123", ""));
    }

    @Test
    void c02_terminalSecretSameAsGatewayThrows() {
        assertThrows(IllegalStateException.class,
                () -> new CardGatewaySigner(GW_SECRET, "MAY-01=" + GW_SECRET));
    }

    @Test
    void c03_signThenVerifyReturnsNull() {
        long ts = System.currentTimeMillis();
        byte[] body = "{\"cardUid\":\"AABBCCDD\"}".getBytes(StandardCharsets.UTF_8);
        String sig = signer.sign(ts, "POST", "/api/card-gateway/tap", body);

        assertNull(signer.verify(String.valueOf(ts), sig, "POST", "/api/card-gateway/tap", body));
    }

    @Test
    void c04_replayVerifyRejected() {
        long ts = System.currentTimeMillis();
        byte[] body = "{\"cardUid\":\"AABBCCDD\"}".getBytes(StandardCharsets.UTF_8);
        String sig = signer.sign(ts, "POST", "/api/card-gateway/tap", body);

        assertNull(signer.verify(String.valueOf(ts), sig, "POST", "/api/card-gateway/tap", body));
        String reason = signer.verify(String.valueOf(ts), sig, "POST", "/api/card-gateway/tap", body);
        assertNotNull(reason);
        assertTrue(reason.contains("phát lại"), () -> "Lý do thực tế: " + reason);
    }

    @Test
    void c05_timestampSkewBeyond60sRejected() {
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        String path = "/api/card-gateway/tap";

        long tsPlus = System.currentTimeMillis() + 61_000L;
        String sigPlus = signer.sign(tsPlus, "POST", path, body);
        String reasonPlus = signer.verify(String.valueOf(tsPlus), sigPlus, "POST", path, body);
        assertNotNull(reasonPlus);
        assertTrue(reasonPlus.contains("quá hạn"), () -> "Lý do thực tế (+61s): " + reasonPlus);

        long tsMinus = System.currentTimeMillis() - 61_000L;
        String sigMinus = signer.sign(tsMinus, "POST", path, body);
        String reasonMinus = signer.verify(String.valueOf(tsMinus), sigMinus, "POST", path, body);
        assertNotNull(reasonMinus);
        assertTrue(reasonMinus.contains("quá hạn"), () -> "Lý do thực tế (-61s): " + reasonMinus);
    }

    @Test
    void c06_nonNumericTimestampRejected() {
        String reason = signer.verify("abc", "dummySig", "POST", "/api/card-gateway/tap", new byte[0]);
        assertEquals("Timestamp không hợp lệ", reason);
    }

    @Test
    void c07_tamperedMethodPathOrBodyRejected() {
        long ts = System.currentTimeMillis();
        String tsStr = String.valueOf(ts);
        String path = "/api/card-gateway/tap";
        byte[] body = "{\"amount\":100}".getBytes(StandardCharsets.UTF_8);
        String sig = signer.sign(ts, "POST", path, body);

        assertEquals("Sai chữ ký HMAC", signer.verify(tsStr, sig, "GET", path, body));
        assertEquals("Sai chữ ký HMAC", signer.verify(tsStr, sig, "POST", "/api/card-gateway/other", body));

        byte[] tamperedBody = body.clone();
        tamperedBody[0] ^= 0x01;
        assertEquals("Sai chữ ký HMAC", signer.verify(tsStr, sig, "POST", path, tamperedBody));
    }

    @Test
    void c08_methodCanonicalizedToUpperCase() {
        long ts = System.currentTimeMillis();
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        String sig = signer.sign(ts, "post", "/api/card-gateway/tap", body);

        assertNull(signer.verify(String.valueOf(ts), sig, "POST", "/api/card-gateway/tap", body));
    }

    @Test
    void c09_unknownTerminalRejected() {
        long ts = System.currentTimeMillis();
        String reason = signer.verifyTerminal("MAY-99", String.valueOf(ts), "dummySig",
                "POST", "/api/card-gateway/terminal/pay", new byte[0]);
        assertEquals("Cây quẹt chưa được đăng ký", reason);
    }

    @Test
    void c10_gatewaySignatureRejectedByVerifyTerminal() {
        long ts = System.currentTimeMillis();
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        String path = "/api/card-gateway/terminal/pay";
        String gwSig = signer.sign(ts, "POST", path, body);

        String reason = signer.verifyTerminal("MAY-01", String.valueOf(ts), gwSig, "POST", path, body);
        assertEquals("Sai chữ ký HMAC", reason);
    }

    @Test
    void c11_nullAndEmptyBodyInterchangeable() {
        long ts1 = System.currentTimeMillis();
        String path = "/api/card-gateway/tap";
        String sigNull = signer.sign(ts1, "POST", path, null);
        assertNull(signer.verify(String.valueOf(ts1), sigNull, "POST", path, new byte[0]));

        long ts2 = ts1 + 1;
        String sigEmpty = signer.sign(ts2, "POST", path, new byte[0]);
        assertNull(signer.verify(String.valueOf(ts2), sigEmpty, "POST", path, null));
    }
}
