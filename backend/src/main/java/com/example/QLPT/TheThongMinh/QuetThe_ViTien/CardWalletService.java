package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.Enity.CardTransaction;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Repository.CardTransactionRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.TheThongMinh.BaoMat.CardSecureChannel;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CardWalletService {

    private final CardOtpService otp;
    private final CardGatewayService gateway;
    private final SmartCardRepository cardRepository;
    private final CardTransactionRepository txRepository;
    private final CardCrypto crypto;
    private final CardBridgeClient bridge;
    private final CardSecureChannel secure;

    /** Kết quả lệnh ví trên chip + nonce đã dùng (để kiểm chữ ký biên lai). */
    private record ChipResult(JsonNode res, String nonceHex) { }

    @Transactional(readOnly = true)
    public CardGatewayDTO.WalletOtpResponse requestOtp(SmartCard card, String type, Integer amount, String source) {
        Enum.CardTransactionType t = CardOtpService.parseType(type);
        CardOtpService.validateAmount(amount);
        String reason = gateway.denyReason(card);
        if (reason != null) throw new IllegalArgumentException(reason);

        // Nạp tiền LUÔN cần OTP. Thanh toán: theo cài đặt của người thuê (mặc định bật)
        boolean needOtp = t == Enum.CardTransactionType.CREDIT || !Boolean.FALSE.equals(card.getPaymentOtpRequired());
        String token = card.getTenant().getFcmToken();
        CardOtpService.OtpRequest r = otp.create(card.getId(), card.getTenant().getId(), card.getCardUid(),
                card.getRoomNumber(), token, t, amount, source, needOtp);
        if (!needOtp) {
            return CardGatewayDTO.WalletOtpResponse.builder()
                    .requestId(r.id()).type(t.name()).amount(amount)
                    .expiresInSeconds((int) (CardOtpService.OTP_TTL_MS / 1000))
                    .holderName(card.getHolderName()).roomNumber(card.getRoomNumber())
                    .pushSent(false).otpRequired(false)
                    .message("Người thuê đã tắt OTP thanh toán – chỉ cần nhập lại PIN")
                    .build();
        }
        boolean push = token != null && !token.isBlank();
        return CardGatewayDTO.WalletOtpResponse.builder()
                .requestId(r.id()).type(t.name()).amount(amount)
                .expiresInSeconds((int) (CardOtpService.OTP_TTL_MS / 1000))
                .holderName(card.getHolderName()).roomNumber(card.getRoomNumber())
                .pushSent(push).otpRequired(true)
                .message(push
                        ? "Đã gửi mã xác nhận tới điện thoại của " + card.getHolderName()
                        : "Người thuê chưa bật thông báo – mở app, mục \"Thẻ của tôi\" để xem mã")
                .build();
    }

    @Transactional(readOnly = true)
    public CardGatewayDTO.WalletOtpResponse requestOtpByUid(CardGatewayDTO.WalletOtpRequest req) {
        SmartCard card = byUid(req.getCardUid());
        return requestOtp(card, req.getType(), req.getAmount(), source(req.getDeviceId()));
    }

    @Transactional
    public CardGatewayDTO.WalletReceiptResponse executeViaBridge(SmartCard card, String type, Integer amount,
                                                                 String requestId, String otpCode, String pin,
                                                                 String description, String performedBy) {
        Enum.CardTransactionType t = CardOtpService.parseType(type);
        CardOtpService.validateAmount(amount);
        // NẠP: chỉ cần OTP người thuê (server kiểm) + lệnh ký RSA gửi chip. TRỪ tiền: thêm PIN (chip tự kiểm).
        if (t != Enum.CardTransactionType.CREDIT && (pin == null || pin.isBlank())) {
            throw new IllegalArgumentException("Thanh toán cần nhập PIN của thẻ");
        }
        String reason = gateway.denyReason(card);
        if (reason != null) throw new IllegalArgumentException(reason);

        CardOtpService.OtpRequest r = otp.lock(requestId, card.getId(), t, amount, otpCode);
        String uid = card.getCardUid();
        ChipResult chip;
        try {
            // Nonce từ chip -> server ký bằng khóa riêng của thẻ -> bridge gửi lệnh (không phát lại được)
            chip = secure.wallet(uid, ins(t), amount, (payload, nonce) -> new ChipResult(
                    t == Enum.CardTransactionType.CREDIT ? bridge.credit(uid, pin, payload) : bridge.debit(uid, pin, payload),
                    nonce));
        } catch (RuntimeException e) {
            otp.release(r);
            throw e;
        }
        otp.complete(r);
        JsonNode res = chip.res();
        return record(card, t, amount, res.path("balance").asInt(), res.path("txCounter").asInt(-1),
                receiptSig(res.path("receiptSignatureHex").asText(null), res.path("receiptMacHex").asText(null)),
                chip.nonceHex(), description, performedBy);
    }

    public CardGatewayDTO.WalletAuthorizeResponse authorize(CardGatewayDTO.WalletAuthorizeRequest req) {
        // Máy đầu cuối tự xin nonce từ chip và gửi lên; server ký lệnh cho đúng nonce đó
        CardOtpService.OtpRequest r = otp.authorize(req.getRequestId(), req.getCardUid(), req.getOtp(), req.getCardNonceHex(),
                (type, amount) -> secure.signWithNonce(req.getCardUid().trim().toUpperCase(), req.getCardNonceHex(),
                        ins(type), amount));
        return CardGatewayDTO.WalletAuthorizeResponse.builder()
                .requestId(r.id()).type(r.type().name()).amount(r.amount()).payloadHex(r.payloadHex()).build();
    }

    @Transactional
    public CardGatewayDTO.WalletReceiptResponse receipt(CardGatewayDTO.WalletReceiptRequest req) {
        if (req.getBalance() == null || receiptSig(req.getReceiptSignatureHex(), req.getReceiptMacHex()) == null) {
            throw new IllegalArgumentException("Thiếu biên lai từ chip");
        }
        // Số dư chip nằm trong 0..MAX (chip chặn vượt trần); txCounter là short không dấu
        if (req.getBalance() < 0 || req.getBalance() > CardOtpService.MAX_AMOUNT) {
            throw new IllegalArgumentException("Số dư trên biên lai không hợp lệ");
        }
        if (req.getTxCounter() != null && (req.getTxCounter() < 0 || req.getTxCounter() > 0xFFFF)) {
            throw new IllegalArgumentException("Bộ đếm giao dịch trên biên lai không hợp lệ");
        }
        CardOtpService.OtpRequest r = otp.takeAuthorized(req.getRequestId());
        try {
            SmartCard card = cardRepository.findById(r.cardId()).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ"));
            CardGatewayDTO.WalletReceiptResponse res = record(card, r.type(), r.amount(), req.getBalance(),
                    req.getTxCounter() == null ? -1 : req.getTxCounter(),
                    receiptSig(req.getReceiptSignatureHex(), req.getReceiptMacHex()), r.nonceHex(),
                    req.getDescription(), r.source());
            otp.complete(r);
            return res;
        } catch (RuntimeException e) {
            otp.restoreAuthorized(r);
            throw e;
        }
    }

    private CardGatewayDTO.WalletReceiptResponse record(SmartCard card, Enum.CardTransactionType type, int amount,
                                                        int newBalance, int txCounter, String signature, String nonceHex,
                                                        String description, String performedBy) {
        // Biên lai hợp lệ = chữ ký RSA của CHÍNH chip này (public key lưu lúc cấp thẻ) trên nonce của lệnh vừa gửi
        boolean macValid = txCounter >= 0 && crypto.verifyReceipt(card.getPublicKeyModulus(), card.getPublicKeyExponent(),
                nonceHex, ins(type), amount, newBalance, txCounter, signature);
        if (macValid) {
            card.setLastKnownBalance(newBalance);
        }
        CardTransaction tx = txRepository.save(CardTransaction.builder()
                .card(card).tenantId(card.getTenant().getId()).type(type).amount(amount).balanceAfter(newBalance)
                .receiptMac(signature == null || signature.length() > 512 ? null : signature).macValid(macValid)
                .chipTxCounter(txCounter < 0 ? null : txCounter)
                .description(description == null || description.isBlank() ? null : trim(description.trim(), 255))
                .performedBy(trim(performedBy, 255)).build());
        return CardGatewayDTO.WalletReceiptResponse.builder()
                .transactionId(tx.getId()).type(type.name()).amount(amount).balance(newBalance).macValid(macValid)
                .message(macValid ? "Giao dịch thành công" : "CẢNH BÁO: chữ ký biên lai từ chip không hợp lệ")
                .build();
    }

    static byte ins(Enum.CardTransactionType t) {
        return t == Enum.CardTransactionType.CREDIT ? CardCrypto.INS_CREDIT : CardCrypto.INS_DEBIT;
    }

    private static String receiptSig(String signature, String legacy) {
        String s = signature != null && !signature.isBlank() ? signature : legacy;
        return s == null || s.isBlank() ? null : s.trim();
    }

    private SmartCard byUid(String uid) {
        if (uid == null || uid.isBlank()) throw new IllegalArgumentException("Thiếu cardUid");
        return cardRepository.findByCardUid(uid.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Thẻ chưa được đăng ký trong hệ thống"));
    }

    private static String source(String deviceId) {
        return deviceId == null || deviceId.isBlank() ? "Máy đầu cuối" : "Máy đầu cuối " + trim(deviceId.trim(), 64);
    }

    private static String trim(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}