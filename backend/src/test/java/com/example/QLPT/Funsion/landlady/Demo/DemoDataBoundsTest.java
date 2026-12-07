package com.example.QLPT.Funsion.landlady.Demo;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Endpoint demo không được bị dùng để làm đầy RAM hoặc gây 500 do tràn số. */
class DemoDataBoundsTest {

    private final DemoDataService svc = new DemoDataService(null, null, null, null, null, null, null);

    @Test
    void imageCacheBoundedWhenSweepingWidth() {
        for (int w = 200; w <= 2400; w += 37) svc.image(1, w);
        Map<?, ?> cache = (Map<?, ?>) ReflectionTestUtils.getField(svc, "imageCache");
        assertTrue(cache.size() <= 12, "cache = " + cache.size());
    }

    @Test
    void hugePageDoesNotOverflow() {
        assertDoesNotThrow(() -> svc.feed(1 << 30, 50, 5000));
    }
}
