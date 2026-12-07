package com.example.QLPT.TheThongMinh.NguoiThue;

import com.example.QLPT.Config.ApiErrors;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/** API thẻ cho NGƯỜI THUÊ: /api/tenant/card/** (đã nằm trong TENANT_ENDPOINTS). */
@RestController
@RequestMapping("/api/tenant/card")
@RequiredArgsConstructor
public class MyCardController {

    private final MyCardService service;

    @GetMapping
    public ResponseEntity<?> myCard() {
        try {
            var card = service.myCard();
            return card == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(card);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @GetMapping("/photo")
    public ResponseEntity<byte[]> photo(@RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        try {
            var data = service.photo();
            if (data.bytes() == null) return ResponseEntity.noContent().build();
            String etag = "\"v" + data.version() + "\"";
            CacheControl cache = CacheControl.maxAge(90, TimeUnit.DAYS).cachePrivate();
            if (etag.equals(ifNoneMatch)) return ResponseEntity.status(304).eTag(etag).cacheControl(cache).build();
            return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).eTag(etag).cacheControl(cache).body(data.bytes());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/logs")
    public ResponseEntity<?> logs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        try {
            return ResponseEntity.ok(service.logs(page, size));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @GetMapping("/transactions")
    public ResponseEntity<?> transactions(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        try {
            return ResponseEntity.ok(service.transactions(page, size));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @GetMapping("/settings")
    public ResponseEntity<?> settings() {
        try {
            return ResponseEntity.ok(service.settings());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @PutMapping("/settings")
    public ResponseEntity<?> updateSettings(@jakarta.validation.Valid @RequestBody MyCardDTO.SettingsRequest req) {
        try {
            return ResponseEntity.ok(service.updateSettings(req));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @PostMapping("/pin/forgot")
    public ResponseEntity<?> forgotPin(@jakarta.validation.Valid @RequestBody MyCardDTO.ForgotPinRequest req) {
        try {
            service.forgotPin(req);
            return ResponseEntity.ok(Map.of("message", "Đã đặt lại PIN thẻ"));
        } catch (CardBridgeException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @GetMapping("/otp")
    public ResponseEntity<?> otps() {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.pendingOtps());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @DeleteMapping("/otp/{requestId}")
    public ResponseEntity<?> cancelOtp(@PathVariable String requestId) {
        try {
            service.cancelOtp(requestId);
            return ResponseEntity.ok(Map.of("message", "Đã hủy yêu cầu giao dịch"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    @PostMapping("/pin/change")
    public ResponseEntity<?> changePin(@jakarta.validation.Valid @RequestBody MyCardDTO.ChangePinRequest req) {
        try {
            return ResponseEntity.ok(service.changePin(req));
        } catch (CardBridgeException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }
}
