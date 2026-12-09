package com.example.QLPT.Funsion.Login.Login;

import jakarta.validation.Valid;
import com.example.QLPT.Repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/auth") // Prefix API
public class LoginController {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(LoginController.class);

    @Autowired
    private LoginService loginService;

    @Autowired
    private UserRepository userRepository;

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginDTO loginDTO) {
        try {
            // Gọi service xử lý đăng nhập
            LoginResponse response = loginService.authenticateUser(loginDTO);

            // Trả về HTTP 200 OK kèm theo thông tin Token
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            // Client luôn nhận cùng 1 câu (không lộ tài khoản có tồn tại / bị khóa – Spring kiểm khóa TRƯỚC mật khẩu).
            // Server ghi lý do thật để chẩn đoán: bị khóa (BLOCKED), sai chữ ký số dòng user, lỗi hệ thống…
            if (e instanceof org.springframework.security.authentication.BadCredentialsException) {
                LOG.info("Đăng nhập thất bại: sai email hoặc mật khẩu");
            } else {
                LOG.warn("Đăng nhập thất bại: {} – {}", e.getClass().getSimpleName(), e.getMessage());
            }
            return ResponseEntity.badRequest().body("Sai email hoặc mật khẩu! Vui lòng thử lại.");
        }
    }

    // THÊM MỚI: API xóa FCM Token khi người dùng ấn Đăng Xuất trên App
    @PostMapping("/logout-fcm")
    public ResponseEntity<?> logoutFcm(Principal principal) {
        if (principal != null) {
            userRepository.findByEmail(principal.getName()).ifPresent(user -> {
                user.setFcmToken(null); // Gỡ Token khỏi thiết bị
                userRepository.save(user);
            });
        }
        return ResponseEntity.ok("Đã gỡ FCM Token an toàn!");
    }
}