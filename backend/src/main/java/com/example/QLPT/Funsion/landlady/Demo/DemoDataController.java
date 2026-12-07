package com.example.QLPT.Funsion.landlady.Demo;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/** API demo/test hiệu năng – chỉ chủ trọ (nằm dưới /api/landlord/**). Xem DemoDataService. */
@RestController
@RequestMapping("/api/landlord/demo")
@RequiredArgsConstructor
public class DemoDataController {

    private final DemoDataService demoDataService;

    /** Sinh dữ liệu demo. Mặc định: 20 khu x 50 phòng = 1000 phòng, ~700 người thuê, 12 tháng hóa đơn. */
    @PostMapping("/seed")
    public ResponseEntity<Map<String, Object>> seed(
            @RequestParam(defaultValue = "20") int properties,
            @RequestParam(defaultValue = "50") int roomsPerProperty,
            @RequestParam(defaultValue = "12") int months,
            @RequestParam(defaultValue = "60") int logsPerCard) {
        return ResponseEntity.ok(demoDataService.seed(properties, roomsPerProperty, months, logsPerCard));
    }

    @DeleteMapping("/seed")
    public ResponseEntity<Map<String, Object>> wipe() {
        return ResponseEntity.ok(demoDataService.wipe());
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        return ResponseEntity.ok(demoDataService.stats());
    }

    /** Danh sách ảo: size <= 0 => trả TẤT CẢ [total] phần tử trong 1 lần (chế độ "không tối ưu"). */
    @GetMapping("/feed")
    public ResponseEntity<Map<String, Object>> feed(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "5000") int total) {
        return ResponseEntity.ok(demoDataService.feed(page, size, total));
    }

    @GetMapping("/img/{id}")
    public ResponseEntity<byte[]> image(@PathVariable int id, @RequestParam(defaultValue = "1600") int w) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePrivate())
                .body(demoDataService.image(id, w));
    }
}
