package com.example.QLPT.TheThongMinh.MaCua;

import com.example.QLPT.Config.ApiErrors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Chủ trọ đặt / đổi MÃ CỬA dùng khi máy quẹt mất kết nối server (/api/landlady/** = chỉ LANDLORD). */
@RestController
@RequestMapping("/api/landlady/door-code")
@RequiredArgsConstructor
public class DoorCodeController {

    private final DoorCodeService service;

    @GetMapping
    public ResponseEntity<?> status() {
        return ResponseEntity.ok(service.status());
    }

    @PutMapping
    public ResponseEntity<?> change(@jakarta.validation.Valid @RequestBody Map<String, String> body) {
        try {
            return ResponseEntity.ok(service.change(body == null ? null : body.get("code")));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }
}
