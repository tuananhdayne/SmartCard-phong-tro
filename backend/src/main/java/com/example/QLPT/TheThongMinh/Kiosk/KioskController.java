package com.example.QLPT.TheThongMinh.Kiosk;

import com.example.QLPT.Config.ApiErrors;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.function.Supplier;

/** API cho Trạm Quẹt Thẻ (Kiosk / Terminal): /api/kiosk/** (ký HMAC bằng khóa riêng của máy – xem CardGatewayAuthFilter). */
@RestController
@RequestMapping("/api/kiosk")
@RequiredArgsConstructor
public class KioskController {

    private final KioskService service;
    private final com.example.QLPT.TheThongMinh.MayQuet.MayQuetService mayQuet;

    @GetMapping("/poll")
    public ResponseEntity<?> poll(@RequestParam(defaultValue = "0") long afterTapId) {
        return run(() -> service.poll(afterTapId));
    }

    @GetMapping("/scan")
    public ResponseEntity<?> scan() {
        return run(service::scan);
    }

    @PostMapping("/read-chip")
    public ResponseEntity<?> readChip(@jakarta.validation.Valid @RequestBody KioskDTO.ReadChipRequest req) {
        return run(() -> {
            KioskDTO.ReadChipResponse r = service.readChip(req);
            mayQuet.dongBoChip(req.getCardUid()); // ghi khóa / ủy quyền offline mới xuống chip (như máy quẹt C#)
            return r;
        });
    }

    @PostMapping("/access")
    public ResponseEntity<?> access(@jakarta.validation.Valid @RequestBody KioskDTO.AccessRequest req) {
        return run(() -> service.access(req));
    }

    @PostMapping("/wallet/otp")
    public ResponseEntity<?> walletOtp(@jakarta.validation.Valid @RequestBody KioskDTO.WalletOtpRequest req) {
        return run(() -> service.requestWalletOtp(req));
    }

    @PostMapping("/wallet/execute")
    public ResponseEntity<?> walletExecute(@jakarta.validation.Valid @RequestBody KioskDTO.WalletExecuteRequest req) {
        return run(() -> service.executeWallet(req));
    }

    private static ResponseEntity<?> run(Supplier<?> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (CardBridgeException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }
}