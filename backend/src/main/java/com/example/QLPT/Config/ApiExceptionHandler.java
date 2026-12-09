package com.example.QLPT.Config;

import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<String> validation(MethodArgumentNotValidException error) {
        return ResponseEntity.badRequest().body(error.getBindingResult().getFieldErrors().stream()
                .map(ApiExceptionHandler::loiChoNguoiDung)
                .distinct().collect(Collectors.joining("; ")));
    }

    /**
     * Thông báo tự viết (tiếng Việt, VD "Giá tối đa 1 tỷ") => hiện nguyên câu, không kèm tên field kỹ thuật.
     * Thông báo mặc định của Bean Validation (tiếng Anh, không nói ô nào) => giữ "field: message".
     */
    static String loiChoNguoiDung(org.springframework.validation.FieldError field) {
        String template = null;
        try {
            template = field.unwrap(jakarta.validation.ConstraintViolation.class).getMessageTemplate();
        } catch (IllegalArgumentException ignored) {
            // không phải lỗi từ Bean Validation (VD lỗi chuyển kiểu)
        }
        boolean macDinh = template == null || template.startsWith("{jakarta.validation") || template.startsWith("{org.hibernate");
        return macDinh ? field.getField() + ": " + field.getDefaultMessage() : field.getDefaultMessage();
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<String> database(DataAccessException error) {
        return ResponseEntity.status(409).body(ApiErrors.message(error));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> invalidArgument(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(error.getMessage());
    }

    /**
     * Service ném `new RuntimeException("thông báo tiếng Việt")` cho lỗi nghiệp vụ (không tìm thấy phòng, không có quyền…).
     * Endpoint không tự catch => trước đây ra 500 + trang lỗi chung. Chỉ bắt ĐÚNG lớp RuntimeException:
     * lớp con (AccessDeniedException, NPE, ResponseStatusException…) ném lại để Spring xử lý như cũ (403, 500…).
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<String> business(RuntimeException error) {
        if (error.getClass() != RuntimeException.class) throw error;
        return ResponseEntity.badRequest().body(ApiErrors.message(error));
    }
}
