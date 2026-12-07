package com.example.QLPT.Security;

import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    @Autowired
    private UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Không tìm thấy User có email: " + email));
        // Chữ ký số của tài khoản sai = bị sửa thẳng trong DB (đổi mật khẩu băm / vai trò…) => không cho đăng nhập
        if (user.isBiSua()) {
            throw new org.springframework.security.authentication.LockedException(
                    "Tài khoản bị sửa trái phép trong cơ sở dữ liệu (sai chữ ký số) – đã khóa");
        }
        return new CustomUserDetails(user);
    }
}
