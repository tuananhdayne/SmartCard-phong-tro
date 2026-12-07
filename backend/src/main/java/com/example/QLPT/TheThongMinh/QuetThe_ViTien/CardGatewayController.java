package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.example.QLPT.Config.ApiErrors;
import com.example.QLPT.TheThongMinh.Kiosk.KioskService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * API cho Card Bridge / đầu đọc ở cổng, tủ đồ. Xác thực bằng HMAC (CardGatewayAuthFilter),
 * KHÔNG dùng JWT người dùng.
 */
@RestController
@RequestMapping("/api/card-gateway")
@RequiredArgsConstructor
public class CardGatewayController {

    private final CardGatewayService service;
    private final CardWalletService wallet;
    private final KioskService kioskService;

    /** Đầu đọc Java Card báo vừa có thẻ chạm vào đầu đọc */
    @PostMapping("/tap")
    public ResponseEntity<?> tap(@jakarta.validation.Valid @RequestBody Map<String, String> req) {
        return run(() -> kioskService.recordTap(req == null ? null : req.get("cardUid")));
    }

    @PostMapping("/challenge")
    public ResponseEntity<?> challenge(@jakarta.validation.Valid @RequestBody CardGatewayDTO.ChallengeRequest req) {
        try {
            return ResponseEntity.ok(service.issueChallenge(req));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrors.message(e)));
        }
    }

    @PostMapping("/pin-failed")
    public ResponseEntity<?> pinFailed(@jakarta.validation.Valid @RequestBody CardGatewayDTO.PinFailedRequest req) {
        return run(() -> service.reportPinFailed(req));
    }

    // ---------- Ví: máy đầu cuối (OTP gửi về điện thoại người thuê) ----------
    @PostMapping("/wallet/otp")
    public ResponseEntity<?> walletOtp(@jakarta.validation.Valid @RequestBody CardGatewayDTO.WalletOtpRequest req) {
        return run(() -> wallet.requestOtpByUid(req));
    }

    @PostMapping("/wallet/authorize")
    public ResponseEntity<?> walletAuthorize(@jakarta.validation.Valid @RequestBody CardGatewayDTO.WalletAuthorizeRequest req) {
        return run(() -> wallet.authorize(req));
    }

    @PostMapping("/wallet/receipt")
    public ResponseEntity<?> walletReceipt(@jakarta.validation.Valid @RequestBody CardGatewayDTO.WalletReceiptRequest req) {
        return run(() -> wallet.receipt(req));
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verify(@jakarta.validation.Valid @RequestBody CardGatewayDTO.VerifyRequest req) {
        try {
            return ResponseEntity.ok(service.verify(req));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrors.message(e)));
        }
    }

    private static ResponseEntity<?> run(java.util.function.Supplier<?> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }
}