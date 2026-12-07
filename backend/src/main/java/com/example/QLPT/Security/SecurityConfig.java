package com.example.QLPT.Security;

import com.example.QLPT.Security.jwt.JwtAuthFilter;
import com.example.QLPT.security_ATBM.Anti_Request.AntiRequest;
import com.example.QLPT.TheThongMinh.BaoMat.CardGatewayAuthFilter;
import com.example.QLPT.TheThongMinh.BaoMat.CardGatewaySigner;
import com.example.QLPT.security_ATBM.shake_hands_ClientServer.HandshakeFilter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private CustomUserDetailsService userDetailsService;

    @Autowired
    private JwtAuthFilter jwtAuthFilter;

    @Autowired
    private HandshakeFilter handshakeFilter;

    @Autowired
    private AntiRequest antiRequest;

    @Autowired
    private CardGatewaySigner cardGatewaySigner;

    // Mã hóa mật khẩu
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    // CẤU HÌNH LÕI - SỬ DỤNG CLASS ENDPOINTS
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // 1. KÍCH HOẠT CORS CHO PHÉP FLUTTER WEB GỌI API
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                .csrf(AbstractHttpConfigurer::disable) // Tắt CSRF vì dùng JWT
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Sử dụng class EndpointConstants riêng biệt
                        .requestMatchers(EndpointConstants.PUBLIC_ENDPOINTS).permitAll()

                        // Spring Security mặc định tự động thêm chữ "ROLE_" khi dùng hasRole
                        .requestMatchers(EndpointConstants.ADMIN_ENDPOINTS).hasRole("ADMIN")
                        .requestMatchers(EndpointConstants.LANDLORD_ENDPOINTS).hasRole("LANDLORD")
                        .requestMatchers(EndpointConstants.TENANT_ENDPOINTS).hasRole("TENANT")
                        .requestMatchers(EndpointConstants.CARD_GATEWAY_ENDPOINTS).hasRole("CARD_GATEWAY")
                        .requestMatchers(EndpointConstants.KIOSK_ENDPOINTS).hasRole("KIOSK")

                        // Các request khác bắt buộc phải có token đăng nhập
                        .anyRequest().authenticated()
                );

        http.authenticationProvider(authenticationProvider());

        // BỘ LỌC CHẶN THEO THỨ TỰ: AntiRequest (Chống spam) -> Handshake (Bắt tay chống rác) -> JWT (Kiểm tra Token)
        http.addFilterBefore(antiRequest, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(new CardGatewayAuthFilter(cardGatewaySigner), UsernamePasswordAuthenticationFilter.class); // HMAC cho Card Bridge
        http.addFilterBefore(handshakeFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // 2. CẤU HÌNH CHI TIẾT CORS (MỞ CỬA CHO WEB)
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Cho phép tất cả các cổng (localhost của Flutter Web nhảy cổng liên tục)
        configuration.setAllowedOriginPatterns(List.of("*"));

        // Cho phép tất cả các phương thức gọi API
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));

        // Cho phép gửi mọi header và kèm theo token/credentials
        configuration.setAllowedHeaders(List.of("*"));
        // Flutter Web đọc được ETag để gửi lại If-None-Match (xem HttpCacheConfig)
        configuration.setExposedHeaders(List.of("ETag"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration); // Áp dụng cho mọi API
        return source;
    }
}