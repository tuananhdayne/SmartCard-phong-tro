package com.example.QLPT.TheThongMinh.ChuTro;

import com.example.QLPT.Config.ApiErrors;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * API thẻ thông minh cho CHỦ TRỌ: /api/landlady/cards/** (đã nằm trong LANDLORD_ENDPOINTS).
 * Lỗi thẻ (sai PIN, khóa, bridge offline...) do CardBridgeExceptionHandler trả về kèm pinTriesRemaining.
 */
@RestController
@RequestMapping("/api/landlady/cards")
@RequiredArgsConstructor
public class SmartCardController {

    private final SmartCardService service;
    private final ObjectMapper mapper;

    // ============================ DANH SÁCH / CHI TIẾT ============================
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) String status,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        return run(() -> service.list(status, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> detail(@PathVariable Long id) {
        return run(() -> service.detail(id));
    }

    @GetMapping("/{id}/logs")
    public ResponseEntity<?> logs(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        return run(() -> service.logs(id, page, size));
    }

    @GetMapping("/{id}/transactions")
    public ResponseEntity<?> transactions(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return run(() -> service.transactions(id, page, size));
    }

    /** Ảnh thẻ: ETag theo version + cache 90 ngày; 204 nếu ảnh đã quá hạn lưu trữ trên server. */
    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable Long id,
                                        @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        try {
            return photoResponse(service.photo(id), ifNoneMatch);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    static ResponseEntity<byte[]> photoResponse(SmartCardService.PhotoData data, String ifNoneMatch) {
        if (data.bytes() == null) return ResponseEntity.noContent().build();
        String etag = "\"v" + data.version() + "\"";
        CacheControl cache = CacheControl.maxAge(90, TimeUnit.DAYS).cachePrivate();
        if (etag.equals(ifNoneMatch)) return ResponseEntity.status(304).eTag(etag).cacheControl(cache).build();
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).eTag(etag).cacheControl(cache).body(data.bytes());
    }

    // ============================ ĐẦU ĐỌC ============================
    @GetMapping("/reader")
    public ResponseEntity<?> reader() {
        return run(service::readerStatus);
    }

    @GetMapping("/reader/inspect")
    public ResponseEntity<?> inspect() {
        return run(service::inspectReader);
    }

    // Không còn API tạo thẻ trắng / đặt thẻ vào đầu đọc: thẻ là thẻ cứng, người dùng tự cắm vào cây quẹt.

    // ============================ CẤP / SỬA ============================
    /** Phòng đang có hợp đồng + dữ liệu sẽ ghi lên thẻ (họ tên, ngày sinh, ngày ĐK, hạn, phòng, ảnh). */
    @GetMapping("/issue/candidates")
    public ResponseEntity<?> candidates() {
        return run(service::issueCandidates);
    }

    @GetMapping("/tenant-photo/{tenantId}")
    public ResponseEntity<?> tenantPhoto(@PathVariable Long tenantId) {
        try {
            byte[] b = service.tenantPhoto(tenantId);
            if (b == null) return ResponseEntity.noContent().build();
            return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                    .header("Cache-Control", "private, no-store").body(b);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(403).body(java.util.Map.of("message", e.getMessage()));
        }
    }

    /** Cấp thẻ 1 chạm: chỉ cần roomId, mọi thông tin + ảnh lấy từ hồ sơ người thuê và hợp đồng. */
    @PostMapping("/issue/auto")
    public ResponseEntity<?> issueAuto(@jakarta.validation.Valid @RequestBody SmartCardDTO.IssueRequest req) {
        SmartCardDTO.IssueRequest only = new SmartCardDTO.IssueRequest();
        only.setRoomId(req == null ? null : req.getRoomId());
        return run(() -> service.issue(only, null));
    }

    /** Ghi lại hồ sơ người thuê hiện tại (tên, ngày sinh, ảnh) xuống chip. */
    /** Ghi lại hồ sơ xuống chip – body {pin} của người thuê. */
    @PostMapping("/{id}/sync")
    public ResponseEntity<?> sync(@PathVariable Long id, @jakarta.validation.Valid @RequestBody(required = false) SmartCardDTO.PinRequest req) {
        return run(() -> service.syncCard(id, req == null ? null : req.getPin()));
    }

    /** multipart: part "data" = JSON IssueRequest, part "photo" = ảnh chân dung (bắt buộc). */
    @PostMapping(value = "/issue", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> issue(@RequestPart("data") String data,
                                   @RequestPart(value = "photo", required = false) MultipartFile photo) {
        return run(() -> service.issue(parse(data, SmartCardDTO.IssueRequest.class), photo));
    }

    @PutMapping("/{id}/info")
    public ResponseEntity<?> updateInfo(@PathVariable Long id, @jakarta.validation.Valid @RequestBody SmartCardDTO.UpdateInfoRequest req) {
        return run(() -> service.updateInfo(id, req));
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> updatePhoto(@PathVariable Long id, @RequestPart(value = "photo", required = false) MultipartFile photo,
                                         @RequestParam(value = "pin", required = false) String pin) {
        return run(() -> service.updatePhoto(id, photo, pin));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<?> status(@PathVariable Long id, @jakarta.validation.Valid @RequestBody SmartCardDTO.StatusRequest req) {
        return run(() -> service.setStatus(id, req.getStatus(), req.getPin()));
    }

    // ============================ CHIP / PIN ============================
    @PostMapping("/{id}/read")
    public ResponseEntity<?> read(@PathVariable Long id, @jakarta.validation.Valid @RequestBody SmartCardDTO.PinRequest req) {
        return run(() -> service.readCard(id, req.getPin(), !Boolean.FALSE.equals(req.getIncludeImage())));
    }

    @PostMapping("/{id}/pin/verify")
    public ResponseEntity<?> verifyPin(@PathVariable Long id, @jakarta.validation.Valid @RequestBody SmartCardDTO.PinRequest req) {
        return run(() -> service.verifyPin(id, req.getPin()));
    }

    /** Đặt lại PIN bước 1: gửi mã về app người thuê. */
    @PostMapping("/{id}/pin/reset/request")
    public ResponseEntity<?> resetPinRequest(@PathVariable Long id) {
        return run(() -> service.requestPinReset(id));
    }

    /** Đặt lại PIN bước 2: nhập mã người thuê đọc => PIN ngẫu nhiên mới (hiện 1 lần). */
    @PostMapping("/{id}/pin/reset/confirm")
    public ResponseEntity<?> resetPinConfirm(@PathVariable Long id, @jakarta.validation.Valid @RequestBody SmartCardDTO.PinResetConfirm req) {
        return run(() -> service.confirmPinReset(id, req));
    }

    // ============================ VÍ ============================
    /** Gửi OTP về điện thoại người thuê; body {type: CREDIT|DEBIT, amount}. */
    @PostMapping("/{id}/wallet/otp")
    public ResponseEntity<?> walletOtp(@PathVariable Long id, @jakarta.validation.Valid @RequestBody SmartCardDTO.WalletOtpRequest req) {
        return run(() -> service.walletOtp(id, req));
    }

    @PostMapping("/{id}/credit")
    public ResponseEntity<?> credit(@PathVariable Long id, @jakarta.validation.Valid @RequestBody SmartCardDTO.AmountRequest req) {
        return run(() -> service.credit(id, req));
    }


    // ============================ helpers ============================
    private static final jakarta.validation.Validator VALIDATOR =
            jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();

    private <T> T parse(String json, Class<T> type) {
        T v;
        try {
            v = mapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalArgumentException("Dữ liệu JSON không hợp lệ");
        }
        // Phần JSON trong multipart không qua @Valid => kiểm annotation thủ công
        var loi = VALIDATOR.validate(v);
        if (!loi.isEmpty()) throw new IllegalArgumentException(loi.iterator().next().getMessage());
        return v;
    }

    /** Lỗi nghiệp vụ -> 400 (giống style các controller cũ); lỗi thẻ -> để CardBridgeExceptionHandler xử lý. */
    static ResponseEntity<?> run(Supplier<?> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (CardBridgeException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", String.valueOf(ApiErrors.message(e))));
        }
    }
}
