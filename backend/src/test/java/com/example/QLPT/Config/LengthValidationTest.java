package com.example.QLPT.Config;

import com.example.QLPT.Funsion.User.total.UserDTO;
import com.example.QLPT.Funsion.landlady.AddBoardingHouse.LandlordManageDTOs;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardGatewayDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Chuỗi nhập đều có giới hạn độ dài; FCM token chỉ ký tự hợp lệ. */
class LengthValidationTest {

    private final Validator v = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void propertyRulesTooLongRejected() {
        LandlordManageDTOs.CreatePropertyDTO d = new LandlordManageDTOs.CreatePropertyDTO();
        d.setName("Nhà A");
        d.setAddress("1 Đường B");
        d.setRules("x".repeat(5000));
        assertTrue(v.validate(d).isEmpty());
        d.setRules("x".repeat(5001));
        assertFalse(v.validate(d).isEmpty());
    }

    @Test
    void walletReceiptDescriptionAndSignatureBounded() {
        CardGatewayDTO.WalletReceiptRequest r = CardGatewayDTO.WalletReceiptRequest.builder()
                .requestId("r").balance(1).receiptSignatureHex("AB").description("x".repeat(256)).build();
        assertFalse(v.validate(r).isEmpty());
        r.setDescription("ok");
        r.setReceiptSignatureHex("A".repeat(1025));
        assertFalse(v.validate(r).isEmpty());
    }

    @Test
    void fcmTokenRejectsMarkup() {
        UserDTO.FcmTokenRequest f = new UserDTO.FcmTokenRequest();
        f.setFcmToken("<script>alert(1)</script>");
        assertFalse(v.validate(f).isEmpty());
        f.setFcmToken("abc-DEF_123:xyz");
        assertTrue(v.validate(f).isEmpty());
    }
}
