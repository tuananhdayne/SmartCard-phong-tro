package com.example.QLPT.TheThongMinh.MayQuet;

import com.example.QLPT.Enity.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Biên lai trả offline chỉ gạch nợ hóa đơn của chính người giữ thẻ (invoiceId không nằm trong chữ ký chip). */
class OfflinePayOwnershipTest {

    private static User tenant(long id) {
        User u = new User();
        u.setId(id);
        return u;
    }

    private static Invoice invoiceOf(User t) {
        Contract c = new Contract();
        c.setTenant(t);
        Invoice inv = new Invoice();
        inv.setContract(c);
        return inv;
    }

    private static SmartCard cardOf(User t) {
        SmartCard c = new SmartCard();
        c.setTenant(t);
        return c;
    }

    @Test
    void onlyCardHoldersOwnInvoice() {
        User a = tenant(1), b = tenant(2);
        assertTrue(MayQuetService.hoaDonCuaChuThe(invoiceOf(a), cardOf(a)));
        assertFalse(MayQuetService.hoaDonCuaChuThe(invoiceOf(b), cardOf(a)));
        assertFalse(MayQuetService.hoaDonCuaChuThe(new Invoice(), cardOf(a)));   // hóa đơn không có hợp đồng
        assertFalse(MayQuetService.hoaDonCuaChuThe(invoiceOf(a), new SmartCard())); // thẻ chưa gán
    }

    @Test
    void oldCardOfFormerTenantDoesNotSeeNewTenantsContract() {
        User oldT = tenant(1), newT = tenant(2);
        Contract current = new Contract();
        current.setTenant(newT);
        assertFalse(MayQuetService.laNguoiThue(current, cardOf(oldT)));
        assertTrue(MayQuetService.laNguoiThue(current, cardOf(newT)));
        assertFalse(MayQuetService.laNguoiThue(null, cardOf(newT)));
    }
}
