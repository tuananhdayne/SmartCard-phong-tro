package com.example.QLPT.TheThongMinh.KetNoiThe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** PIN rác bị chặn ở server trước khi gọi bridge (kiosk, chủ trọ, cây quẹt dùng chung CardBridgeClient). */
class CardBridgeClientPinTest {

    @Test
    void validPinsAccepted() {
        assertEquals("2703", CardBridgeClient.requirePin("2703", "PIN"));
        assertEquals("12345678", CardBridgeClient.requirePin(" 12345678 ", "PIN"));
    }

    @Test
    void invalidPinsRejected() {
        for (String bad : new String[]{null, "", "   ", "123", "123456789", "12ab", "１２３４", "12 34"}) {
            assertThrows(IllegalArgumentException.class, () -> CardBridgeClient.requirePin(bad, "PIN"), "phải chặn: " + bad);
        }
    }
}
