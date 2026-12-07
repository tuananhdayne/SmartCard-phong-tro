package com.example.QLPT.TheThongMinh.MayQuet;

import com.example.QLPT.Config.ApiErrors;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.function.Supplier;

/**
 * API cho MÁY QUẸT THẺ. Nằm dưới /api/card-gateway/** => bắt buộc chữ ký HMAC của thiết bị
 * (CardGatewayAuthFilter), app điện thoại / trình duyệt không gọi được.
 */
@RestController
@RequestMapping("/api/card-gateway/terminal")
@RequiredArgsConstructor
public class MayQuetController {

    private final MayQuetService service;
    private final com.example.QLPT.TheThongMinh.MaCua.DoorCodeService doorCode;

    @GetMapping("/cards")
    public ResponseEntity<?> cards() {
        return run(service::cardsInReader);
    }

    /** Trạng thái đầu đọc: máy quẹt dò để biết vừa cắm / rút thẻ. */
    @GetMapping("/reader")
    public ResponseEntity<?> reader() {
        return run(service::reader);
    }

    @GetMapping("/lockers")
    public ResponseEntity<?> lockers() {
        return run(service::lockerLayout);
    }

    @PostMapping("/eject")
    public ResponseEntity<?> eject() {
        return run(service::eject);
    }

    @PostMapping("/insert")
    public ResponseEntity<?> insert(@jakarta.validation.Valid @RequestBody(required = false) MayQuetDTO.InsertRequest req) {
        return run(() -> service.insert(req == null ? null : req.getCardUid()));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@jakarta.validation.Valid @RequestBody MayQuetDTO.PinRequest req) {
        return run(() -> service.login(req));
    }

    @PostMapping("/access")
    public ResponseEntity<?> access(@jakarta.validation.Valid @RequestBody MayQuetDTO.AccessRequest req, Authentication auth) {
        return run(() -> service.access(req, terminal(auth)));
    }

    @PostMapping("/wallet/otp")
    public ResponseEntity<?> walletOtp(@jakarta.validation.Valid @RequestBody MayQuetDTO.WalletOtpRequest req, Authentication auth) {
        return run(() -> service.walletOtp(req, terminal(auth)));
    }

    @PostMapping("/wallet/execute")
    public ResponseEntity<?> walletExecute(@jakarta.validation.Valid @RequestBody MayQuetDTO.WalletExecuteRequest req, Authentication auth) {
        return run(() -> service.walletExecute(req, terminal(auth)));
    }

    // ---------- Hóa đơn điện nước (đã chốt) ----------
    @PostMapping("/invoices")
    public ResponseEntity<?> invoices(@jakarta.validation.Valid @RequestBody MayQuetDTO.InsertRequest req) {
        return run(() -> service.invoices(req == null ? null : req.getCardUid()));
    }

    @PostMapping("/invoices/otp")
    public ResponseEntity<?> invoiceOtp(@jakarta.validation.Valid @RequestBody MayQuetDTO.InvoicePayRequest req, Authentication auth) {
        return run(() -> service.invoiceOtp(req, terminal(auth)));
    }

    @PostMapping("/invoices/pay")
    public ResponseEntity<?> invoicePay(@jakarta.validation.Valid @RequestBody MayQuetDTO.InvoicePayRequest req, Authentication auth) {
        return run(() -> service.invoicePay(req, terminal(auth)));
    }

    // ---------- Mượn / trả vật dụng chung ----------
    @PostMapping("/items")
    public ResponseEntity<?> items(@jakarta.validation.Valid @RequestBody MayQuetDTO.InsertRequest req) {
        return run(() -> service.items(req == null ? null : req.getCardUid()));
    }

    @PostMapping("/items/borrow")
    public ResponseEntity<?> borrow(@jakarta.validation.Valid @RequestBody MayQuetDTO.ItemRequest req, Authentication auth) {
        return run(() -> service.borrow(req, terminal(auth)));
    }

    @PostMapping("/items/return")
    public ResponseEntity<?> giveBack(@jakarta.validation.Valid @RequestBody MayQuetDTO.ItemRequest req, Authentication auth) {
        return run(() -> service.giveBack(req, terminal(auth)));
    }

    // ---------- Mã cửa offline ----------
    /** Bản băm mã cửa + thẻ bị khóa/thu hồi: máy quẹt lưu lại để mở cổng khi mất kết nối server. */
    @PostMapping("/door-code")
    public ResponseEntity<?> doorCodeSync() {
        return run(doorCode::forTerminal);
    }

    /** "items" phải là mảng object, tối đa 500 bản ghi – sai kiểu => 400 thay vì ClassCastException (500). */
    @SuppressWarnings("unchecked")
    static java.util.List<Map<String, Object>> offlineItems(Object raw) {
        if (raw == null) return java.util.List.of();
        if (!(raw instanceof java.util.List<?> list)) throw new IllegalArgumentException("items phải là mảng");
        if (list.size() > 500) throw new IllegalArgumentException("Tối đa 500 bản ghi offline mỗi lần đồng bộ");
        for (Object o : list) {
            if (!(o instanceof Map)) throw new IllegalArgumentException("Mỗi bản ghi offline phải là object");
        }
        return (java.util.List<Map<String, Object>>) list;
    }

    /** Có mạng lại: máy quẹt gửi các lượt mở cổng lúc OFFLINE. */
    @PostMapping("/offline/sync")
    public ResponseEntity<?> offlineSync(@jakarta.validation.Valid @RequestBody Map<String, Object> body, Authentication auth) {
        return run(() -> service.syncOffline(offlineItems(body.get("items")), terminal(auth)));
    }

    @PostMapping("/pin/change")
    public ResponseEntity<?> changePin(@jakarta.validation.Valid @RequestBody MayQuetDTO.ChangePinRequest req) {
        return run(() -> service.changePin(req));
    }

    @PostMapping("/pin/forgot")
    public ResponseEntity<?> forgotPin(@jakarta.validation.Valid @RequestBody MayQuetDTO.ForgotPinRequest req) {
        return run(() -> service.forgotPin(req));
    }

    private static String terminal(Authentication auth) {
        String id = auth == null ? null : auth.getName();
        return id == null || id.isBlank() ? "MAY-QUET" : id.length() > 40 ? id.substring(0, 40) : id;
    }

    private static ResponseEntity<?> run(Supplier<?> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (CardBridgeException e) {
            throw e; // CardBridgeExceptionHandler: message + sw + pinTriesRemaining
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }
}
