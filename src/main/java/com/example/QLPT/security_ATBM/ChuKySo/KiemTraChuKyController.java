package com.example.QLPT.security_ATBM.ChuKySo;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Chủ trọ kiểm tra toàn bộ chữ ký số: dòng nào bị sửa ngoài server. */
@RestController
@RequestMapping("/api/landlady/kiem-tra-du-lieu")
@RequiredArgsConstructor
public class KiemTraChuKyController {

    private final KiemTraChuKy kiemTra;

    @GetMapping
    public ResponseEntity<Map<String, Object>> kiemTra() {
        List<Map<String, Object>> sai = kiemTra.quet();
        return ResponseEntity.ok(Map.of("hopLe", sai.isEmpty(), "soDongBiSua", sai.size(), "dongBiSua", sai));
    }
}
