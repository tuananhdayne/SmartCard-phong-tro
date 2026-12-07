package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import com.example.QLPT.Enity.CardAccessLog;
import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Repository.CardAccessLogRepository;
import com.example.QLPT.Repository.ContractRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.TheThongMinh.BaoMat.CardSecureChannel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class CardGatewayService {

    private static final long CHALLENGE_TTL_MS = 30_000;
    private static final int MAX_PENDING = 2_000;

    private final SmartCardRepository cardRepository;
    private final CardAccessLogRepository logRepository;
    private final ContractRepository contractRepository;
    private final CardCrypto crypto;
    private final CardBridgeClient bridge;
    private final CardSecureChannel secure;

    private record Pending(String cardUid, Enum.CardAccessAction action, String deviceId, String note,
                           String challengeHex, long createdAt) { }

    private final Map<String, Pending> pending = new ConcurrentHashMap<>();

    public CardGatewayDTO.ChallengeResponse issueChallenge(CardGatewayDTO.ChallengeRequest req) {
        if (req.getCardUid() == null || req.getCardUid().isBlank()) throw new IllegalArgumentException("Thiếu cardUid");
        Enum.CardAccessAction action = parseAction(req.getAction());
        if (!Boolean.TRUE.equals(req.getPinVerified())) {
            throw new IllegalArgumentException("Cần nhập đúng mã PIN của thẻ trước khi quẹt");
        }
        cleanup();
        if (pending.size() >= MAX_PENDING) throw new IllegalStateException("Quá nhiều yêu cầu quẹt thẻ đang chờ");

        String id = UUID.randomUUID().toString();
        String hex = crypto.newChallengeHex();
        pending.put(id, new Pending(req.getCardUid().trim().toUpperCase(), action, trim(req.getDeviceId(), 64),
                trim(req.getNote(), 200), hex, System.currentTimeMillis()));
        return CardGatewayDTO.ChallengeResponse.builder()
                .challengeId(id).challengeHex(hex).expiresInSeconds((int) (CHALLENGE_TTL_MS / 1000)).build();
    }

    @Transactional
    public CardGatewayDTO.VerifyResponse verify(CardGatewayDTO.VerifyRequest req) {
        Pending p = req.getChallengeId() == null ? null : pending.remove(req.getChallengeId());
        if (p == null || System.currentTimeMillis() - p.createdAt() > CHALLENGE_TTL_MS) {
            return deny(null, null, "Challenge không tồn tại hoặc đã hết hạn");
        }
        SmartCard card = cardRepository.findByCardUid(p.cardUid()).orElse(null);
        if (card == null) return deny(null, p, "Thẻ chưa được đăng ký trong hệ thống");

        String reason = checkCard(card);
        if (reason == null && (req.getSignatureHex() == null
                || !crypto.verifyRsa(card.getPublicKeyModulus(), card.getPublicKeyExponent(), p.challengeHex(), req.getSignatureHex()))) {
            reason = "Chữ ký RSA không hợp lệ (thẻ giả hoặc sao chép)";
        }
        boolean granted = reason == null;
        String message = granted ? successMessage(p.action(), card) : reason;

        card.setLastSeenAt(LocalDateTime.now());
        cardRepository.save(card);

        CardAccessLog log = logRepository.save(CardAccessLog.builder()
                .card(card).tenantId(card.getTenant().getId()).action(p.action()).deviceId(p.deviceId())
                .granted(granted).reason(message).note(p.note()).build());

        return CardGatewayDTO.VerifyResponse.builder()
                .granted(granted).message(message).action(p.action().name()).cardUid(card.getCardUid())
                .holderName(granted ? card.getHolderName() : null).roomNumber(card.getRoomNumber())
                .logId(log.getId()).build();
    }

    public CardGatewayDTO.VerifyResponse swipeViaBridge(SmartCard card, String action, String deviceId, String pin, String note) {
        Enum.CardAccessAction act = parseAction(action);
        String device = deviceId == null || deviceId.isBlank() ? "APP-LANDLORD" : trim(deviceId, 64);
        if (pin == null || pin.isBlank()) throw new IllegalArgumentException("Cần nhập mã PIN của thẻ");
        // PIN được kiểm NGAY TRÊN CHIP: chip chỉ ký challenge khi vừa nhập đúng PIN (1 PIN = 1 lần ký).
        // Giữ khóa kênh để không request nào chen vào giữa "nhập PIN" và "ký".
        return secure.exclusive(() -> {
            try {
                bridge.verifyPin(card.getCardUid(), pin);
            } catch (CardBridgeException e) {
                if (e.getPinTriesRemaining() == null && e.getSw() == null) throw e;
                return pinFailed(card, act, device, note, e.getPinTriesRemaining());
            }
            CardGatewayDTO.ChallengeResponse ch = issueChallenge(CardGatewayDTO.ChallengeRequest.builder()
                    .cardUid(card.getCardUid()).action(act.name()).deviceId(device).note(note).pinVerified(true).build());
            String signature = bridge.sign(card.getCardUid(), ch.getChallengeHex()).path("signatureHex").asText(null);
            return verify(new CardGatewayDTO.VerifyRequest(ch.getChallengeId(), signature));
        });
    }

    @Transactional
    public CardGatewayDTO.VerifyResponse reportPinFailed(CardGatewayDTO.PinFailedRequest req) {
        if (req.getCardUid() == null || req.getCardUid().isBlank()) throw new IllegalArgumentException("Thiếu cardUid");
        SmartCard card = cardRepository.findByCardUid(req.getCardUid().trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Thẻ chưa được đăng ký trong hệ thống"));
        return pinFailed(card, parseAction(req.getAction()), trim(req.getDeviceId(), 64), req.getNote(), req.getPinTriesRemaining());
    }

    private CardGatewayDTO.VerifyResponse pinFailed(SmartCard card, Enum.CardAccessAction action, String deviceId,
                                                    String note, Integer triesLeft) {
        String message = triesLeft != null && triesLeft <= 0
                ? "Thẻ đã bị khóa PIN do nhập sai quá nhiều lần – liên hệ chủ trọ"
                : "Sai mã PIN" + (triesLeft == null ? "" : " (còn " + triesLeft + " lần)");
        CardAccessLog log = logRepository.save(CardAccessLog.builder()
                .card(card).tenantId(card.getTenant().getId()).action(action).deviceId(deviceId)
                .granted(false).reason(message).note(trim(note, 200)).build());
        return CardGatewayDTO.VerifyResponse.builder().granted(false).message(message).action(action.name())
                .cardUid(card.getCardUid()).roomNumber(card.getRoomNumber()).logId(log.getId())
                .pinTriesRemaining(triesLeft).build();
    }

    public String denyReason(SmartCard card) {
        return checkCard(card);
    }

    private String checkCard(SmartCard card) {
        if (card.getStatus() == Enum.CardStatus.LOCKED) return "Thẻ đang bị khóa";
        if (card.getStatus() == Enum.CardStatus.REVOKED) return "Thẻ đã bị thu hồi";
        if (card.getExpiryDate() != null && card.getExpiryDate().isBefore(LocalDate.now())) return "Thẻ đã hết hạn sử dụng";
        Contract active = contractRepository.findByRoomIdAndStatus(card.getRoom().getId(), Enum.ContractStatus.ACTIVE).orElse(null);
        if (active == null || !active.getTenant().getId().equals(card.getTenant().getId())) {
            return "Người giữ thẻ không còn hợp đồng hiệu lực với phòng " + card.getRoomNumber();
        }
        return null;
    }

    private static String successMessage(Enum.CardAccessAction action, SmartCard card) {
        return switch (action) {
            case DOOR_IN -> "Mời vào – " + card.getHolderName();
            case DOOR_OUT -> "Tạm biệt – " + card.getHolderName();
            case GATE_OPEN -> "Đã mở cổng – " + card.getHolderName();
            case LOCKER_OPEN -> "Đã mở tủ bưu kiện phòng " + card.getRoomNumber();
            case ITEM_BORROW -> "Đã ghi nhận mượn vật dụng";
            case ITEM_RETURN -> "Đã ghi nhận trả vật dụng";
        };
    }

    private CardGatewayDTO.VerifyResponse deny(SmartCard card, Pending p, String message) {
        return CardGatewayDTO.VerifyResponse.builder().granted(false).message(message)
                .action(p == null ? null : p.action().name()).cardUid(p == null ? null : p.cardUid()).build();
    }

    public static Enum.CardAccessAction parseAction(String action) {
        try {
            return Enum.CardAccessAction.valueOf(action == null ? "DOOR_IN" : action.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Hành động không hợp lệ: " + action);
        }
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        pending.entrySet().removeIf(e -> now - e.getValue().createdAt() > CHALLENGE_TTL_MS);
    }

    private static String trim(String s, int max) {
        if (s == null) return null;
        s = s.trim();
        return s.length() > max ? s.substring(0, max) : s;
    }
}