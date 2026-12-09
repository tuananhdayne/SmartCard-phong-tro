package com.example.QLPT.Config;

import com.example.QLPT.Funsion.landlady.AddBoardingHouse.LandlordManageDTOs;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Lỗi validate trả cho app: câu tiếng Việt tự viết không kèm tên field; câu mặc định vẫn kèm field. */
class ApiExceptionHandlerTest {

    private String body(Object dto) throws Exception {
        BeanPropertyBindingResult br = new BeanPropertyBindingResult(dto, "dto");
        new SpringValidatorAdapter(Validation.buildDefaultValidatorFactory().getValidator()).validate(dto, br);
        MethodParameter mp = new MethodParameter(Object.class.getMethod("toString"), -1);
        return new ApiExceptionHandler().validation(new MethodArgumentNotValidException(mp, br)).getBody();
    }

    @Test
    void customMessageShownWithoutFieldName() throws Exception {
        LandlordManageDTOs.CreateRoomDTO r = new LandlordManageDTOs.CreateRoomDTO();
        r.setPropertyId(1L);
        r.setRoomNumber("101");
        r.setBasePrice(new BigDecimal("2000000000"));
        assertEquals("Giá tối đa 1 tỷ", body(r));
    }

    @Test
    void defaultMessageKeepsFieldName() throws Exception {
        LandlordManageDTOs.CreateRoomDTO r = new LandlordManageDTOs.CreateRoomDTO();
        r.setPropertyId(1L);
        r.setRoomNumber("101");
        r.setBasePrice(new BigDecimal("-5"));
        assertTrue(body(r).startsWith("basePrice: "), body(r));
    }

    @Test
    void plainRuntimeExceptionBecomes400WithMessage() {
        var res = new ApiExceptionHandler().business(new RuntimeException("Không tìm thấy phòng!"));
        org.junit.jupiter.api.Assertions.assertEquals(400, res.getStatusCode().value());
        org.junit.jupiter.api.Assertions.assertEquals("Không tìm thấy phòng!", res.getBody());
    }

    @Test
    void subclassesAreRethrownForSpringToHandle() {
        var h = new ApiExceptionHandler();
        var denied = new org.springframework.security.access.AccessDeniedException("x");
        org.junit.jupiter.api.Assertions.assertSame(denied,
                org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> h.business(denied)));
        var npe = new NullPointerException();
        org.junit.jupiter.api.Assertions.assertSame(npe,
                org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> h.business(npe)));
    }
}
