package com.example.QLPT.Config;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KyHoaDonTest {
    @Test
    void sortsAcrossYearBoundary() {
        List<String> ky = new ArrayList<>(List.of("11-2025", "01-2026", "12-2025", "02-2026", "bad"));
        ky.sort(KyHoaDon.moiNhatTruoc(s -> s));
        assertEquals(List.of("02-2026", "01-2026", "12-2025", "11-2025", "bad"), ky);
        assertTrue(KyHoaDon.khoa("01-2026") > KyHoaDon.khoa("12-2025"));
        assertEquals(Integer.MIN_VALUE, KyHoaDon.khoa(null));
    }
}
