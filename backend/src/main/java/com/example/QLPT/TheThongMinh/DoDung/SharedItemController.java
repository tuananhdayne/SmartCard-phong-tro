package com.example.QLPT.TheThongMinh.DoDung;

import com.example.QLPT.Config.ApiErrors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.function.Supplier;

/** Chủ trọ quản lý vật dụng cho mượn (/api/landlady/** = chỉ LANDLORD). */
@RestController
@RequestMapping("/api/landlady/shared-items")
@RequiredArgsConstructor
public class SharedItemController {

    private final SharedItemService service;

    @GetMapping
    public ResponseEntity<?> list() {
        return run(service::list);
    }

    /** body: {propertyId, name, quantity} */
    @PostMapping
    public ResponseEntity<?> create(@jakarta.validation.Valid @RequestBody Map<String, Object> b) {
        return run(() -> service.create(lng(b.get("propertyId")), str(b.get("name")), num(b.get("quantity"))));
    }

    /** body: {name?, quantity?} */
    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Long id, @jakarta.validation.Valid @RequestBody Map<String, Object> b) {
        return run(() -> service.update(id, str(b.get("name")), num(b.get("quantity"))));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        return run(() -> {
            service.delete(id);
            return Map.of("ok", true);
        });
    }

    private static ResponseEntity<?> run(Supplier<Object> s) {
        try {
            return ResponseEntity.ok(s.get());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static Integer num(Object o) {
        if (o == null) return null;
        try {
            return o instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Số lượng không hợp lệ");
        }
    }

    private static Long lng(Object o) {
        Integer n = num(o);
        return n == null ? null : n.longValue();
    }
}
