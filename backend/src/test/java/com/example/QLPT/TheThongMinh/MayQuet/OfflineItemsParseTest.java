package com.example.QLPT.TheThongMinh.MayQuet;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Body đồng bộ offline sai kiểu => IllegalArgumentException (400), không phải ClassCastException (500). */
class OfflineItemsParseTest {

    @Test
    void wrongShapesRejectedCleanly() {
        assertThrows(IllegalArgumentException.class, () -> MayQuetController.offlineItems("abc"));
        assertThrows(IllegalArgumentException.class, () -> MayQuetController.offlineItems(List.of(1, 2)));
        assertThrows(IllegalArgumentException.class,
                () -> MayQuetController.offlineItems(Collections.nCopies(501, Map.of())));
    }

    @Test
    void validListAndMissingAccepted() {
        assertTrue(MayQuetController.offlineItems(null).isEmpty());
        assertEquals(1, MayQuetController.offlineItems(List.of(Map.of("type", "GATE"))).size());
    }
}
