package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Enity.Enum.Enum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Test đơn vị dịch vụ OTP (không cần DB / Spring context). */
class CardOtpServiceTest {

    private static final Enum.CardTransactionType CREDIT = Enum.CardTransactionType.CREDIT;
    private static final Enum.CardTransactionType DEBIT = Enum.CardTransactionType.DEBIT;

    private FcmNotificationService fcm;
    private CardOtpService svc;

    @BeforeEach
    void setUp() {
        fcm = mock(FcmNotificationService.class);
        svc = new CardOtpService(fcm);
    }

    private CardOtpService.OtpRequest create(long cardId, long tenantId, Enum.CardTransactionType type, int amount) {
        return svc.create(cardId, tenantId, "UID" + cardId, "P10" + cardId, "token-" + tenantId, type, amount, "test");
    }

    @Test
    void createSendsSixDigitCodeByPush() {
        CardOtpService.OtpRequest r = create(1, 10, CREDIT, 500);
        assertTrue(r.code().matches("\\d{6}"));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(fcm, timeout(2000)).sendPushNotification(eq("token-10"), anyString(), body.capture());
        assertTrue(body.getValue().contains(r.code()));
        assertTrue(body.getValue().contains("500"));
    }

    @Test
    void noPushWhenTenantHasNoToken() {
        svc.create(1L, 10L, "UID1", "P1", null, CREDIT, 500, "test");
        svc.create(2L, 11L, "UID2", "P2", "  ", CREDIT, 500, "test");
        verify(fcm, after(300).never()).sendPushNotification(any(), any(), any());
    }

    @Test
    void correctCodeLocksAndCompleteRemoves() {
        CardOtpService.OtpRequest r = create(1, 10, DEBIT, 200);
        CardOtpService.OtpRequest locked = svc.lock(r.id(), 1L, DEBIT, 200, r.code());
        assertEquals(CardOtpService.State.IN_USE, locked.state());
        // Đang xử lý thì không lock lần 2 (chống bấm đúp)
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, DEBIT, 200, r.code()));
        svc.complete(locked);
        // Dùng 1 lần
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> svc.lock(r.id(), 1L, DEBIT, 200, r.code()));
        assertTrue(e.getMessage().contains("không tồn tại"));
    }

    @Test
    void releaseAllowsRetryWithSameCode() {
        CardOtpService.OtpRequest r = create(1, 10, DEBIT, 200);
        svc.release(svc.lock(r.id(), 1L, DEBIT, 200, r.code())); // VD: sai PIN thẻ
        assertDoesNotThrow(() -> svc.lock(r.id(), 1L, DEBIT, 200, r.code()));
    }

    @Test
    void wrongCodeCountsDownThenCancels() {
        CardOtpService.OtpRequest r = create(1, 10, CREDIT, 100);
        String wrong = r.code().equals("000000") ? "111111" : "000000";
        for (int left = CardOtpService.MAX_ATTEMPTS - 1; left >= 1; left--) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> svc.lock(r.id(), 1L, CREDIT, 100, wrong));
            assertTrue(e.getMessage().contains("còn " + left + " lần"), e.getMessage());
        }
        IllegalArgumentException last = assertThrows(IllegalArgumentException.class,
                () -> svc.lock(r.id(), 1L, CREDIT, 100, wrong));
        assertTrue(last.getMessage().contains("bị hủy"));
        // Sau khi hủy, kể cả đúng mã cũng không dùng được
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, CREDIT, 100, r.code()));
    }

    @Test
    void codeIsBoundToCardTypeAndAmount() {
        CardOtpService.OtpRequest r = create(1, 10, CREDIT, 100);
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, CREDIT, 999, r.code()));
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, DEBIT, 100, r.code()));
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 2L, CREDIT, 100, r.code()));
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, CREDIT, null, r.code()));
        assertDoesNotThrow(() -> svc.lock(r.id(), 1L, CREDIT, 100, r.code()));
    }

    @Test
    void nullOrBlankCodeRejected() {
        CardOtpService.OtpRequest r = create(1, 10, CREDIT, 100);
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, CREDIT, 100, null));
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, CREDIT, 100, ""));
        assertThrows(IllegalArgumentException.class, () -> svc.lock(null, 1L, CREDIT, 100, r.code()));
        // Khoảng trắng thừa khi gõ mã vẫn được chấp nhận
        assertDoesNotThrow(() -> svc.lock(r.id(), 1L, CREDIT, 100, " " + r.code() + " "));
    }

    @Test
    void resendCooldownPerCard() {
        create(1, 10, CREDIT, 100);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> create(1, 10, CREDIT, 100));
        assertTrue(e.getMessage().contains("đợi"));
        assertDoesNotThrow(() -> create(2, 11, CREDIT, 100)); // thẻ khác không bị ảnh hưởng
    }

    @Test
    void invalidAmountAndType() {
        assertThrows(IllegalArgumentException.class, () -> create(1, 10, CREDIT, 0));
        assertThrows(IllegalArgumentException.class, () -> create(1, 10, CREDIT, 30_001));
        assertThrows(IllegalArgumentException.class, () -> svc.create(1L, 10L, "U", "P", null, null, 10, "x"));
        assertThrows(IllegalArgumentException.class, () -> CardOtpService.parseType("refund"));
        assertEquals(DEBIT, CardOtpService.parseType(" debit "));
        assertThrows(IllegalArgumentException.class, () -> CardOtpService.validateAmount(null));
        assertEquals(0, svc.pendingCount());
    }

    @Test
    void terminalAuthorizeIsIdempotentAndBoundToCard() {
        CardOtpService.OtpRequest r = create(1, 10, CREDIT, 300);
        assertThrows(IllegalArgumentException.class, () -> svc.authorize(r.id(), "OTHER", r.code(), "N1", (t, a) -> "P" + a));
        CardOtpService.OtpRequest a1 = svc.authorize(r.id(), "uid1", r.code(), "N1", (t, a) -> "PAYLOAD-" + a + "-" + System.nanoTime());
        assertEquals(CardOtpService.State.AUTHORIZED, a1.state());
        String payload = a1.payloadHex();
        assertTrue(payload.startsWith("PAYLOAD-300"));
        // Gọi lại (VD vừa nhập sai PIN tại máy) => cùng payload, không sinh payload mới
        assertEquals(payload, svc.authorize(r.id(), "UID1", r.code(), "N1", (t, a) -> "NEW").payloadHex());
        // Không dùng được cho luồng app chủ trọ nữa
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, CREDIT, 300, r.code()));
    }

    @Test
    void terminalResignForNewNonceIsBounded() {
        CardOtpService.OtpRequest r = create(1, 10, CREDIT, 300);
        svc.authorize(r.id(), "UID1", r.code(), "N0", (t, a) -> "P0");
        for (int i = 1; i <= CardOtpService.MAX_RESIGNS; i++) {
            String n = "N" + i;
            assertEquals("P" + i, svc.authorize(r.id(), "UID1", r.code(), n, (t, a) -> "P" + n.substring(1)).payloadHex());
        }
        // Thêm 1 nonce mới nữa => từ chối (1 OTP không được thành vô số lệnh nạp)
        assertThrows(IllegalArgumentException.class,
                () -> svc.authorize(r.id(), "UID1", r.code(), "NX", (t, a) -> "PX"));
        // Gọi lại với nonce hiện tại vẫn trả payload cũ
        String last = "N" + CardOtpService.MAX_RESIGNS;
        assertEquals("P" + CardOtpService.MAX_RESIGNS, svc.authorize(r.id(), "UID1", r.code(), last, (t, a) -> "NEW").payloadHex());
    }

    @Test
    void receiptRequiresAuthorizeAndIsSingleUse() {
        CardOtpService.OtpRequest r = create(1, 10, CREDIT, 300);
        assertThrows(IllegalArgumentException.class, () -> svc.takeAuthorized(r.id()));
        svc.authorize(r.id(), "UID1", r.code(), "N1", (t, a) -> "P");
        CardOtpService.OtpRequest t = svc.takeAuthorized(r.id());
        assertThrows(IllegalArgumentException.class, () -> svc.takeAuthorized(r.id())); // đang ghi
        svc.release(t); // release KHÔNG được đưa về PENDING trong pha biên lai
        assertThrows(IllegalArgumentException.class, () -> svc.lock(r.id(), 1L, CREDIT, 300, r.code()));
        svc.restoreAuthorized(t); // ghi DB lỗi => gửi lại biên lai được
        CardOtpService.OtpRequest t2 = svc.takeAuthorized(r.id());
        svc.complete(t2);
        assertThrows(IllegalArgumentException.class, () -> svc.takeAuthorized(r.id()));
    }

    @Test
    void tenantSeesOnlyOwnPendingCodesAndCanCancel() {
        CardOtpService.OtpRequest mine = create(1, 10, DEBIT, 50);
        CardOtpService.OtpRequest other = create(2, 20, CREDIT, 70);
        List<CardOtpService.OtpView> views = svc.activeForTenant(10L);
        assertEquals(1, views.size());
        assertEquals(mine.code(), views.get(0).code());
        assertEquals("DEBIT", views.get(0).type());
        assertTrue(views.get(0).secondsLeft() > 280 && views.get(0).secondsLeft() <= 300);

        assertThrows(IllegalArgumentException.class, () -> svc.cancelByTenant(other.id(), 10L));
        svc.cancelByTenant(mine.id(), 10L);
        assertTrue(svc.activeForTenant(10L).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> svc.lock(mine.id(), 1L, DEBIT, 50, mine.code()));

        // Đã authorize tại máy đầu cuối => không còn hiện mã
        svc.authorize(other.id(), "UID2", other.code(), "N1", (t, a) -> "P");
        assertTrue(svc.activeForTenant(20L).isEmpty());
    }

    @Test
    void cannotCancelWhileProcessing() {
        CardOtpService.OtpRequest r = create(1, 10, DEBIT, 50);
        svc.lock(r.id(), 1L, DEBIT, 50, r.code());
        assertThrows(IllegalArgumentException.class, () -> svc.cancelByTenant(r.id(), 10L));
    }

    @Test
    void codesAreRandom() {
        java.util.Set<String> codes = new java.util.HashSet<>();
        for (long i = 0; i < 50; i++) codes.add(create(100 + i, 10, CREDIT, 1).code());
        assertTrue(codes.size() > 40, "OTP phải ngẫu nhiên");
    }
}
