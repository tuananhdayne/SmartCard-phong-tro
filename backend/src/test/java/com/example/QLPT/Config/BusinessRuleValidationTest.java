package com.example.QLPT.Config;

import com.example.QLPT.Funsion.landlady.AddBoardingHouse.LandlordManageDTOs;
import com.example.QLPT.Funsion.landlady.ServiceRoom.ServiceRoomDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** Logic ngày tháng, chỉ số công tơ và trần tiền. */
class BusinessRuleValidationTest {

    private final Validator v = Validation.buildDefaultValidatorFactory().getValidator();

    private static ServiceRoomDTO.RecordUtilityRequest reading(int oldE, int newE, Boolean reset) {
        ServiceRoomDTO.RecordUtilityRequest r = new ServiceRoomDTO.RecordUtilityRequest();
        r.setBillingCycle("12-2026");
        r.setOldElectricity(oldE);
        r.setNewElectricity(newE);
        r.setOldWater(10);
        r.setNewWater(12);
        r.setIsMeterReset(reset);
        return r;
    }

    @Test
    void readingLowerThanPreviousRejectedUnlessMeterReset() {
        assertTrue(v.validate(reading(100, 150, null)).isEmpty());
        assertFalse(v.validate(reading(150, 100, null)).isEmpty(), "hóa đơn âm");
        assertTrue(v.validate(reading(150, 20, true)).isEmpty(), "đã thay công tơ");
    }

    @Test
    void dueDateBeforeReadingDateRejected() {
        ServiceRoomDTO.RecordUtilityRequest r = reading(1, 2, null);
        r.setReadingDate(LocalDate.of(2026, 12, 5));
        r.setDueDate(LocalDate.of(2026, 12, 1));
        assertFalse(v.validate(r).isEmpty());
        r.setDueDate(LocalDate.of(2026, 12, 10));
        assertTrue(v.validate(r).isEmpty());
    }

    @Test
    void contractEndMustBeAfterStart() {
        LandlordManageDTOs.AssignTenantDTO a = new LandlordManageDTOs.AssignTenantDTO();
        a.setRoomId(1L);
        a.setTenantEmail("t@x.vn");
        a.setStartDate(LocalDate.of(2026, 12, 1));
        a.setEndDate(LocalDate.of(2026, 11, 1));
        assertFalse(v.validate(a).isEmpty());
        a.setEndDate(LocalDate.of(2027, 12, 1));
        assertTrue(v.validate(a).isEmpty(), v.validate(a).toString());
    }

    @Test
    void roomPriceCeiling() {
        LandlordManageDTOs.CreateRoomDTO r = new LandlordManageDTOs.CreateRoomDTO();
        r.setPropertyId(1L);
        r.setRoomNumber("101");
        r.setBasePrice(new BigDecimal("1000000001"));
        assertFalse(v.validate(r).isEmpty());
        r.setBasePrice(new BigDecimal("3500000"));
        assertTrue(v.validate(r).isEmpty(), v.validate(r).toString());
    }
}
