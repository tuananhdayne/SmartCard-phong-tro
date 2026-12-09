package com.example.QLPT.Security;

import com.example.QLPT.Enity.User;
import com.example.QLPT.Enity.Enum.Enum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Trạng thái tài khoản phải có tác dụng: BLOCKED = khóa, INACTIVE = vô hiệu; ACTIVE / chưa đặt = dùng bình thường. */
class UserStatusLoginTest {

    private static CustomUserDetails of(Enum.UserStatus st) {
        User u = new User();
        u.setEmail("a@b.c");
        u.setRole(Enum.Role.TENANT);
        u.setStatus(st);
        return new CustomUserDetails(u);
    }

    @Test
    void statusControlsLogin() {
        assertTrue(of(Enum.UserStatus.ACTIVE).isAccountNonLocked());
        assertTrue(of(Enum.UserStatus.ACTIVE).isEnabled());
        assertTrue(of(null).isAccountNonLocked() && of(null).isEnabled()); // dữ liệu cũ chưa có trạng thái
        assertFalse(of(Enum.UserStatus.BLOCKED).isAccountNonLocked());
        assertFalse(of(Enum.UserStatus.INACTIVE).isEnabled());
    }
}
