package com.example.QLPT.Config;

import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Cài mới: DB chưa có CHỦ TRỌ nào thì tạo 1 tài khoản từ LANDLORD_EMAIL / LANDLORD_PASSWORD trong .env.
 *
 * Đăng ký qua app luôn ra TENANT, còn chèn tay bằng SQL thì dòng không có chữ ký số => bị khóa đăng nhập.
 * Tạo qua JPA ở đây nên được mã hóa AES + ký số như mọi dòng hợp lệ. Đã có chủ trọ => không làm gì.
 */
@Component
@Order(3) // sau KiemTraChuKy (2): dữ liệu cũ đã được ký xong
@RequiredArgsConstructor
public class TaoChuTroMacDinh implements ApplicationRunner {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    @Value("${app.bootstrap.landlord-email:}")
    private String email;
    @Value("${app.bootstrap.landlord-password:}")
    private String password;
    @Value("${app.bootstrap.landlord-name:Chủ Trọ}")
    private String name;

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Enum.Role.LANDLORD)) return;
        if (email.isBlank() || password.length() < 6) {
            System.out.println("[CHỦ TRỌ] Chưa có tài khoản chủ trọ nào. Đặt LANDLORD_EMAIL / LANDLORD_PASSWORD (>= 6 ký tự)"
                    + " trong .env (java tools/GenSecrets.java tự sinh) rồi khởi động lại.");
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        users.save(User.builder()
                .email(email.trim().toLowerCase())
                .password(encoder.encode(password))
                .fullName(name)
                .role(Enum.Role.LANDLORD)
                .status(Enum.UserStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build());
        System.out.println("[CHỦ TRỌ] Đã tạo tài khoản chủ trọ " + email + " (mật khẩu: LANDLORD_PASSWORD trong .env)");
    }
}
