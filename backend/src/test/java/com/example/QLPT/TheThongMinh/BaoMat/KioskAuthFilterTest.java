package com.example.QLPT.TheThongMinh.BaoMat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** /api/kiosk/** không còn public: phải ký HMAC bằng khóa RIÊNG của máy kiosk. */
class KioskAuthFilterTest {

    private static final String GATEWAY = "gateway-secret-0123456789abcdef";
    private static final String KIOSK = "kiosk-secret-0123456789abcdef!!";
    private CardGatewaySigner signer;
    private CardGatewayAuthFilter filter;

    @BeforeEach
    void setUp() {
        signer = new CardGatewaySigner(GATEWAY, "KIOSK-APP-01=" + KIOSK);
        filter = new CardGatewayAuthFilter(signer);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest req(String path, String body) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", path);
        r.setRequestURI(path);
        r.setContent(body.getBytes(StandardCharsets.UTF_8));
        return r;
    }

    /** Chữ ký kiosk đúng định dạng thiết bị: HMAC(ts \n METHOD \n path \n SHA256_HEX(body)) bằng khóa máy. */
    private static String kioskSig(long ts, String path, String body) throws Exception {
        CardGatewaySigner kioskOnly = new CardGatewaySigner(KIOSK, "");
        return kioskOnly.sign(ts, "POST", path, body.getBytes(StandardCharsets.UTF_8));
    }

    private MockHttpServletResponse run(MockHttpServletRequest r, MockFilterChain chain) throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(r, res, chain);
        return res;
    }

    @Test
    void kioskWithoutSignatureRejected() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse res = run(req("/api/kiosk/read-chip", "{}"), chain);
        assertEquals(401, res.getStatus());
        assertNull(chain.getRequest(), "không được đi tiếp vào controller");
    }

    @Test
    void kioskWithServerGatewayKeyRejected() throws Exception {
        String path = "/api/kiosk/read-chip", body = "{\"pin\":\"2703\"}";
        long ts = System.currentTimeMillis();
        MockHttpServletRequest r = req(path, body);
        r.addHeader(CardGatewaySigner.H_ID, "KIOSK-APP-01");
        r.addHeader(CardGatewaySigner.H_TS, String.valueOf(ts));
        r.addHeader(CardGatewaySigner.H_SIG, signer.sign(ts, "POST", path, body.getBytes(StandardCharsets.UTF_8)));
        assertEquals(401, run(r, new MockFilterChain()).getStatus());
    }

    @Test
    void kioskWithOwnKeyAcceptedAsKioskRole() throws Exception {
        String path = "/api/kiosk/read-chip", body = "{\"pin\":\"2703\"}";
        long ts = System.currentTimeMillis();
        MockHttpServletRequest r = req(path, body);
        r.addHeader(CardGatewaySigner.H_ID, "KIOSK-APP-01");
        r.addHeader(CardGatewaySigner.H_TS, String.valueOf(ts));
        r.addHeader(CardGatewaySigner.H_SIG, kioskSig(ts, path, body));
        MockFilterChain chain = new MockFilterChain();
        assertEquals(200, run(r, chain).getStatus());
        assertNotNull(chain.getRequest());
        assertTrue(SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_KIOSK")));
    }

    @Test
    void otherPathsNotFiltered() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        assertEquals(200, run(req("/api/landlady/users", "{}"), chain).getStatus());
        assertNotNull(chain.getRequest());
    }
}
