package com.example.QLPT.TheThongMinh.BaoMat;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Bộ lọc cho /api/card-gateway/** (Card Bridge / thiết bị cổng gọi lên).
 * Không dùng JWT người dùng mà xác thực bằng HMAC + timestamp + chống replay.
 * Hợp lệ => gán quyền ROLE_CARD_GATEWAY. KHÔNG đăng ký @Component để tránh Spring tự gắn filter 2 lần.
 */
public class CardGatewayAuthFilter extends OncePerRequestFilter {

    public static final String PREFIX = "/api/card-gateway/";
    /** Máy kiosk (màn quẹt thẻ ở cổng) – trước đây public, nay phải ký HMAC bằng khóa riêng của máy. */
    public static final String KIOSK_PREFIX = "/api/kiosk/";
    private static final int MAX_BODY = 16 * 1024;

    private final CardGatewaySigner signer;

    public CardGatewayAuthFilter(CardGatewaySigner signer) {
        this.signer = signer;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !uri.startsWith(PREFIX) && !uri.startsWith(KIOSK_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) {
            reject(response, "Body quá lớn");
            return;
        }
        // Cây quẹt / kiosk chỉ vào được nhóm của mình bằng khóa RIÊNG của máy; nhóm còn lại chỉ khóa server<->đầu đọc
        boolean kiosk = request.getRequestURI().startsWith(KIOSK_PREFIX);
        String reason = kiosk || request.getRequestURI().startsWith(PREFIX + "terminal/")
                ? signer.verifyTerminal(request.getHeader(CardGatewaySigner.H_ID), request.getHeader(CardGatewaySigner.H_TS),
                        request.getHeader(CardGatewaySigner.H_SIG), request.getMethod(), request.getRequestURI(), body)
                : signer.verify(request.getHeader(CardGatewaySigner.H_TS), request.getHeader(CardGatewaySigner.H_SIG),
                        request.getMethod(), request.getRequestURI(), body);
        if (reason != null) {
            reject(response, reason);
            return;
        }
        String gatewayId = request.getHeader(CardGatewaySigner.H_ID);
        var auth = new UsernamePasswordAuthenticationToken(gatewayId == null ? "card-gateway" : gatewayId, null,
                List.of(new SimpleGrantedAuthority(kiosk ? "ROLE_KIOSK" : "ROLE_CARD_GATEWAY")));
        SecurityContextHolder.getContext().setAuthentication(auth);
        chain.doFilter(new CachedBodyRequest(request, body), response);
    }

    private static void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"message\": \"" + message + "\"}");
    }

    /** Body đã đọc để tính HMAC => bọc lại để Controller vẫn đọc được. */
    private static class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public boolean isFinished() { return in.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { }
                @Override public int read() { return in.read(); }
                @Override public int read(byte[] b, int off, int len) { return in.read(b, off, len); }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }
    }
}
