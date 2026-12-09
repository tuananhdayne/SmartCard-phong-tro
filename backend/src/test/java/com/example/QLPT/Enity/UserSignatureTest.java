package com.example.QLPT.Enity;

import com.example.QLPT.Enity.Enum.Enum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Email có chữ hoa: DB lưu chữ thường => nội dung ký phải giống hệt bản chữ thường, nếu không tài khoản bị khóa. */
class UserSignatureTest {

    private static User user(String email) {
        return User.builder().email(email).password("h").fullName("A").role(Enum.Role.TENANT)
                .status(Enum.UserStatus.ACTIVE).build();
    }

    @Test
    void signedContentIgnoresEmailCaseAndSpaces() {
        assertEquals(user("anh@gmail.com").noiDungKy(), user("  Anh@Gmail.COM ").noiDungKy());
    }
}
