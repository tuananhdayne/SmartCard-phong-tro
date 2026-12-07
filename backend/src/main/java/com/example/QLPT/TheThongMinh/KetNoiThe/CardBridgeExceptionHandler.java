package com.example.QLPT.TheThongMinh.KetNoiThe;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/** Trả lỗi thẻ về app dạng JSON: {message, sw, pinTriesRemaining} để UI hiển thị số lần thử còn lại. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CardBridgeExceptionHandler {

    @ExceptionHandler(CardBridgeException.class)
    public ResponseEntity<Map<String, Object>> handle(CardBridgeException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", e.getMessage());
        if (e.getSw() != null) body.put("sw", e.getSw());
        if (e.getPinTriesRemaining() != null) body.put("pinTriesRemaining", e.getPinTriesRemaining());
        return ResponseEntity.status(e.getHttpStatus()).body(body);
    }
}
