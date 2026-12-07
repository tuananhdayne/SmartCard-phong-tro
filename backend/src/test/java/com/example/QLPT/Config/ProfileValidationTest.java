package com.example.QLPT.Config;

import com.example.QLPT.Funsion.Login.UpdateInfor.UpdateInforDTO;
import com.example.QLPT.Funsion.landlady.Manage_User.Manage_User_DTO;
import com.example.QLPT.TheThongMinh.ChuTro.SmartCardDTO;
import com.example.QLPT.TheThongMinh.MayQuet.MayQuetDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** SĐT / CCCD / họ tên / ngày sinh / PIN / URL ảnh được kiểm giống nhau ở mọi API hồ sơ. */
class ProfileValidationTest {

    private final Validator v = Validation.buildDefaultValidatorFactory().getValidator();

    private Manage_User_DTO tenant() {
        Manage_User_DTO d = new Manage_User_DTO();
        d.setFullName("Nguyễn Văn A");
        d.setEmail("a@x.vn");
        d.setPhoneNumber("0912345678");
        d.setIdentityCard("012345678901");
        d.setStatus("ACTIVE");
        d.setDateOfBirth(LocalDate.of(2000, 1, 1));
        return d;
    }

    @Test
    void validTenantPasses() {
        assertTrue(v.validate(tenant()).isEmpty());
    }

    @Test
    void badPhoneCccdNameStatusRejected() {
        Manage_User_DTO d = tenant(); d.setPhoneNumber("12345");
        assertFalse(v.validate(d).isEmpty());
        d = tenant(); d.setIdentityCard("12ab");
        assertFalse(v.validate(d).isEmpty());
        d = tenant(); d.setFullName("<script>");
        assertFalse(v.validate(d).isEmpty());
        d = tenant(); d.setStatus("ADMIN");
        assertFalse(v.validate(d).isEmpty());
    }

    @Test
    void profileUpdateRejectsJavascriptAvatarAndFutureBirthday() {
        UpdateInforDTO u = new UpdateInforDTO();
        u.setAvatarUrl("javascript:alert(1)");
        assertFalse(v.validate(u).isEmpty());
        u.setAvatarUrl("/uploads/a.jpg");
        assertTrue(v.validate(u).isEmpty());
        u.setDateOfBirth(LocalDate.now().plusDays(1));
        assertFalse(v.validate(u).isEmpty());
    }

    @Test
    void forgotPinNeedsDigitsPinAndValidCccd() {
        MayQuetDTO.ForgotPinRequest f = new MayQuetDTO.ForgotPinRequest(null, "2703", "012345678901", LocalDate.of(2000, 1, 1), "1234");
        assertTrue(v.validate(f).isEmpty());
        f.setNewPin("12ab");
        assertFalse(v.validate(f).isEmpty());
        f.setNewPin("1234"); f.setIdentityNumber("999");
        assertFalse(v.validate(f).isEmpty());
    }

    @Test
    void cardUpdateInfoRejectsPastExpiryAndBadPin() {
        SmartCardDTO.UpdateInfoRequest r = new SmartCardDTO.UpdateInfoRequest("Nguyễn Văn A", LocalDate.of(2000, 1, 1),
                LocalDate.now().plusYears(1), "2703");
        assertTrue(v.validate(r).isEmpty());
        r.setExpiryDate(LocalDate.now().minusDays(1));
        assertFalse(v.validate(r).isEmpty());
        r.setExpiryDate(null); r.setPin("abc");
        assertFalse(v.validate(r).isEmpty());
    }
}
