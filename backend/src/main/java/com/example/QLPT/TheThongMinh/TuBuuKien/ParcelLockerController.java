package com.example.QLPT.TheThongMinh.TuBuuKien;

import com.example.QLPT.Config.ApiErrors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.function.Supplier;

/** Chủ trọ quản lý tủ bưu kiện: đăng ký tủ, giao tủ cho người thuê, thu hồi, xóa. */
@RestController
@RequestMapping("/api/landlady/lockers")
@RequiredArgsConstructor
public class ParcelLockerController {

    private final ParcelLockerService service;

    @GetMapping
    public ResponseEntity<?> list() {
        return run(service::listForLandlord);
    }

    @GetMapping("/options")
    public ResponseEntity<?> options() {
        return run(service::options);
    }

    @PostMapping
    public ResponseEntity<?> create(@jakarta.validation.Valid @RequestBody ParcelLockerDTO.CreateRequest req) {
        return run(() -> service.create(req));
    }

    @PutMapping("/{id}/tenant")
    public ResponseEntity<?> assign(@PathVariable Long id, @jakarta.validation.Valid @RequestBody(required = false) ParcelLockerDTO.AssignRequest req) {
        return run(() -> service.assign(id, req == null ? null : req.getTenantId()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        return run(() -> {
            service.delete(id);
            return Map.of("message", "Đã xóa tủ");
        });
    }

    private static ResponseEntity<?> run(Supplier<?> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }
}
