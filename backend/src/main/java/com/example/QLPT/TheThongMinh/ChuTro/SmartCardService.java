package com.example.QLPT.TheThongMinh.ChuTro;


import com.example.QLPT.Repository.CardAccessLogRepository;
import com.example.QLPT.Repository.CardTransactionRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.Config.Media.MediaStorageService;
import com.example.QLPT.Enity.CardTransaction;
import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.Room;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Enity.User;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardGatewayDTO;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardGatewayService;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardWalletService;
import com.example.QLPT.Repository.*;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.TheThongMinh.BaoMat.CardKeyStore;
import com.example.QLPT.TheThongMinh.BaoMat.CardSecureChannel;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * NGHIỆP VỤ THẺ THÔNG MINH PHÍA CHỦ TRỌ.
 * Server ký lệnh bằng khóa RIÊNG của từng thẻ (CardSecureChannel) -> Card Bridge chuyển APDU xuống chip
 * -> server kiểm chữ ký chip trả về. Bridge không giữ khóa nào.
 */
@Service
@RequiredArgsConstructor
public class SmartCardService {

    public static final DateTimeFormatter CARD_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<Enum.CardStatus> LIVE = List.of(Enum.CardStatus.ACTIVE, Enum.CardStatus.LOCKED);

    private final SmartCardRepository cardRepository;
    private final CardAccessLogRepository logRepository;
    private final CardTransactionRepository txRepository;
    private final RoomRepository roomRepository;
    private final ContractRepository contractRepository;
    private final TenantProfileRepository tenantProfileRepository;
    private final com.example.QLPT.Repository.ParcelLockerRepository lockerRepository; // số tủ ghi lên chip
    private final CardBridgeClient bridge;
    private final CardCrypto crypto;
    private final MediaStorageService storage;
    private final CardGatewayService gatewayService;
    private final CardWalletService walletService;
    private final CardSecureChannel secure;
    private final CardKeyStore keyStore;
    private final com.example.QLPT.TheThongMinh.PinThe.CardPinService pinService;

    // ============================ ĐỌC DỮ LIỆU ============================
    @Transactional(readOnly = true)
    public SmartCardDTO.PageResponse<SmartCardDTO.CardItem> list(String status, int page, int size) {
        Enum.CardStatus st = status == null || status.isBlank() ? null : parseStatus(status);
        return SmartCardMapper.page(cardRepository.findForLandlord(currentEmail(), st, pageable(page, size)),
                SmartCardMapper::toItemAn); // chủ trọ: chỉ họ tên + UID
    }

    @Transactional(readOnly = true)
    public SmartCardDTO.CardDetail detail(Long id) {
        SmartCard c = owned(id);
        return SmartCardMapper.toDetailAn(c);
    }

    @Transactional(readOnly = true)
    public SmartCardDTO.PageResponse<SmartCardDTO.LogItem> logs(Long id, int page, int size) {
        owned(id);
        return SmartCardMapper.page(logRepository.findByCardIdOrderByCreatedAtDesc(id, pageable(page, size)), SmartCardMapper::toLog);
    }

    @Transactional(readOnly = true)
    public SmartCardDTO.PageResponse<SmartCardDTO.TransactionItem> transactions(Long id, int page, int size) {
        owned(id);
        return SmartCardMapper.page(txRepository.findByCardIdOrderByCreatedAtDesc(id, pageable(page, size)), SmartCardMapper::toTransaction);
    }

    /** Ảnh bản server. null => đã quá hạn lưu trữ (controller trả 204). */
    @Transactional(readOnly = true)
    public PhotoData photo(Long id) {
        owned(id);
        // Ảnh người thuê chỉ xem được khi đọc chip bằng PIN (ảnh trả về cùng dữ liệu chip)
        throw new IllegalArgumentException("Ảnh chỉ xem được khi người thuê nhập PIN (Đọc chip)");
    }

    public record PhotoData(byte[] bytes, Integer version) { }

    // ============================ ĐẦU ĐỌC ============================
    public JsonNode readerStatus() { return bridge.status(); }

    /** Thẻ đang nằm trong đầu đọc + đã cấp cho ai chưa. */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> inspectReader() {
        if (!bridge.status().path("cardPresent").asBoolean(false)) {
            return java.util.Map.of("cardPresent", false, "registered", false);
        }
        JsonNode pk = bridge.publicKey();
        String uid = crypto.fingerprint(pk.path("modulusHex").asText(), pk.path("exponentHex").asText());
        var m = new java.util.LinkedHashMap<String, Object>();
        m.put("cardPresent", true);
        m.put("cardUid", uid);
        m.put("cardState", bridge.cardStatus(uid).path("state").asText(""));
        cardRepository.findByCardUid(uid).ifPresent(c -> {
            m.put("cardId", c.getId());
            m.put("status", c.getStatus().name());
            m.put("roomNumber", c.getRoomNumber());
        });
        m.put("registered", m.containsKey("cardId"));
        return m;
    }

    // ============================ CẤP THẺ ============================
    /** Danh sách phòng có hợp đồng hiệu lực của chủ trọ + dữ liệu sẽ ghi lên thẻ (xem trước khi cấp 1 chạm). */
    @Transactional(readOnly = true)
    public List<SmartCardDTO.IssueCandidate> issueCandidates() {
        String me = currentEmail();
        List<SmartCardDTO.IssueCandidate> out = new java.util.ArrayList<>();
        for (Contract ct : contractRepository.findAllByStatusFetchRoom(Enum.ContractStatus.ACTIVE)) {
            Room room = ct.getRoom();
            if (room.getProperty() == null || room.getProperty().getLandlord() == null
                    || !me.equals(room.getProperty().getLandlord().getEmail())) continue;
            User t = ct.getTenant();
            var profile = tenantProfileRepository.findByUserId(t.getId()).orElse(null);
            LocalDate dob = profile == null ? null : profile.getDateOfBirth();
            boolean photo = storage.hasUserPortrait(t.getId());
            List<String> missing = new java.util.ArrayList<>();
            if (blankToNull(t.getFullName()) == null) missing.add("Họ tên");
            if (dob == null) missing.add("Ngày sinh");
            if (!photo) missing.add("Ảnh chân dung");
            SmartCard cur = cardRepository.findByRoomIdAndStatusIn(room.getId(), LIVE).stream().findFirst().orElse(null);
            LocalDate issued = LocalDate.now();
            out.add(SmartCardDTO.IssueCandidate.builder()
                    .roomId(room.getId()).roomNumber(room.getRoomNumber()).propertyId(room.getProperty().getId()).propertyName(room.getProperty().getName())
                    .tenantId(t.getId()).fullName(t.getFullName()).email(t.getEmail()).phoneNumber(t.getPhoneNumber())
                    .identityNumber(t.getIdentityNumber())
                    .hometown(profile == null ? null : profile.getHometown())
                    .lockerNumbers(lockerRepository.findForTenantInProperty(t.getId(), room.getProperty().getId()).stream()
                            .map(com.example.QLPT.Enity.ParcelLocker::getLockerNumber).sorted()
                            .collect(java.util.stream.Collectors.joining(",")))
                    .dateOfBirth(dob).issuedDate(issued)
                    .expiryDate(ct.getEndDate() != null ? ct.getEndDate() : issued.plusYears(1))
                    .hasPhoto(photo).photoUrl(photo ? "/api/landlady/cards/tenant-photo/" + t.getId() : null)
                    .currentCardId(cur == null ? null : cur.getId())
                    .currentCardStatus(cur == null ? null : cur.getStatus().name())
                    .missing(missing).build());
        }
        out.sort(java.util.Comparator.comparing(SmartCardDTO.IssueCandidate::getPropertyName, java.util.Comparator.nullsLast(String::compareTo))
                .thenComparing(SmartCardDTO.IssueCandidate::getRoomNumber, java.util.Comparator.nullsLast(String::compareTo)));
        return out;
    }

    /** Ảnh chân dung người thuê (chỉ người thuê đang có hợp đồng ở phòng của chủ trọ này). */
    @Transactional(readOnly = true)
    public byte[] tenantPhoto(Long tenantId) {
        String me = currentEmail();
        boolean mine = contractRepository.findByTenantIdAndStatus(tenantId, Enum.ContractStatus.ACTIVE).stream()
                .anyMatch(c -> c.getRoom().getProperty() != null
                        && me.equals(c.getRoom().getProperty().getLandlord().getEmail()));
        if (!mine) throw new IllegalArgumentException("Bạn không có quyền xem ảnh người này");
        return storage.load(MediaStorageService.userPortraitPath(tenantId));
    }

    @Transactional
    public SmartCardDTO.CardDetail issue(SmartCardDTO.IssueRequest req, MultipartFile photo) {
        return secure.exclusive(() -> doIssue(req, photo));
    }

    private SmartCardDTO.CardDetail doIssue(SmartCardDTO.IssueRequest req, MultipartFile photo) {
        if (req == null || req.getRoomId() == null) throw new IllegalArgumentException("Thiếu roomId");

        Room room = roomRepository.findById(req.getRoomId()).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phòng"));
        if (!room.getProperty().getLandlord().getEmail().equals(currentEmail())) {
            throw new IllegalArgumentException("Phòng không thuộc quyền quản lý của bạn");
        }
        Contract contract = contractRepository.findByRoomIdAndStatus(room.getId(), Enum.ContractStatus.ACTIVE)
                .orElseThrow(() -> new IllegalArgumentException("Phòng " + room.getRoomNumber() + " chưa có hợp đồng hiệu lực"));
        User tenant = contract.getTenant();

        // Ảnh BẮT BUỘC: mặc định lấy ảnh chân dung trong hồ sơ người thuê (đã có lúc đăng ký) => cấp 1 chạm
        BufferedImage image = photo != null && !photo.isEmpty() ? storage.readUpload(photo) : storage.loadUserPortrait(tenant.getId());
        if (image == null) {
            throw new IllegalArgumentException("Người thuê " + tenant.getFullName()
                    + " chưa có ảnh chân dung. Hãy cập nhật ở mục Quản lý người dùng trước khi cấp thẻ");
        }
        LocalDate profileDob = tenantProfileRepository.findByUserId(tenant.getId()).map(p -> p.getDateOfBirth()).orElse(null);
        if (req.getDateOfBirth() == null && profileDob == null) {
            throw new IllegalArgumentException("Người thuê " + tenant.getFullName()
                    + " chưa có ngày sinh. Hãy cập nhật ở mục Quản lý người dùng trước khi cấp thẻ");
        }

        // 1. Chọn thẻ trong đầu đọc (cấp nhiều thẻ liên tiếp: thẻ đang cắm đã có chủ => giả lập tự lấy thẻ trắng mới)
        JsonNode pk = usableCardInReader();
        String mod = pk.path("modulusHex").asText(), exp = pk.path("exponentHex").asText();
        String uid = crypto.fingerprint(mod, exp);
        SmartCard card = cardRepository.findByCardUid(uid).orElse(null);
        if (card != null && card.getStatus() != Enum.CardStatus.REVOKED) {
            throw new IllegalArgumentException("Thẻ " + uid + " đang được dùng cho phòng " + card.getRoomNumber() + ". Hãy thu hồi trước khi cấp lại");
        }

        // 2. Chuẩn bị dữ liệu
        String holderName = blankToNull(req.getHolderName()) != null ? req.getHolderName().trim() : tenant.getFullName();
        if (holderName == null || holderName.isBlank()) throw new IllegalArgumentException("Thiếu họ tên chủ thẻ");
        LocalDate dob = req.getDateOfBirth() != null ? req.getDateOfBirth() : profileDob;
        LocalDate issued = req.getIssuedDate() != null ? req.getIssuedDate() : LocalDate.now();
        LocalDate expiry = req.getExpiryDate() != null ? req.getExpiryDate()
                : (contract.getEndDate() != null ? contract.getEndDate() : issued.plusYears(1));
        if (expiry.isBefore(issued)) throw new IllegalArgumentException("Hạn sử dụng phải sau ngày đăng ký");

        // 3. Đổi chủ phòng: thu hồi thẻ cũ của phòng, ghi nhận chủ cũ để app dọn cache sau 30 ngày
        Long previousOwner = null;
        LocalDateTime ownerChangedAt = null;
        for (SmartCard old : cardRepository.findByRoomIdAndStatusIn(room.getId(), LIVE)) {
            old.setStatus(Enum.CardStatus.REVOKED);
            if (!old.getTenant().getId().equals(tenant.getId())) {
                previousOwner = old.getTenant().getId();
                ownerChangedAt = LocalDateTime.now();
            }
        }
        if (card != null && !card.getTenant().getId().equals(tenant.getId()) && previousOwner == null) {
            previousOwner = card.getTenant().getId();   // Tái sử dụng thẻ cũ cho người mới
            ownerChangedAt = LocalDateTime.now();
        }

        // 4. Cá nhân hóa (nạp public key server RIÊNG của thẻ) rồi ghi xuống chip bằng lệnh có chữ ký
        String info = infoText(holderName, dob, issued, expiry, room.getRoomNumber(), extraInfo(tenant, room));
        secure.personalize(uid);
        writeInfoToChip(uid, info);
        String chipPhotoHash = writeImageToChip(uid, storage.compressForCard(image));

        // 5. Lưu DB
        if (card == null) card = new SmartCard();
        card.setCardUid(uid);
        card.setTenant(tenant);
        card.setRoom(room);
        card.setContract(contract);
        card.setHolderName(holderName);
        card.setDateOfBirth(dob);
        card.setRoomNumber(room.getRoomNumber());
        card.setIssuedDate(issued);
        card.setExpiryDate(expiry);
        card.setPublicKeyModulus(mod);
        card.setPublicKeyExponent(exp);
        card.setStatus(Enum.CardStatus.ACTIVE);
        card.setChipPhotoHash(chipPhotoHash);
        card.setChipSyncPending(false);
        // Thay PIN vận chuyển bằng PIN NGẪU NHIÊN riêng của thẻ; DB chỉ giữ BCrypt của PIN ban đầu
        String initialPin = pinService.assignRandomPin(card);
        card.setInfoVersion(nz(card.getInfoVersion()) + 1);
        if (previousOwner != null) {
            card.setPreviousOwnerId(previousOwner);
            card.setOwnerChangedAt(ownerChangedAt);
        }
        card = cardRepository.save(card);
        storePhoto(card, image);
        SmartCardDTO.CardDetail out = SmartCardMapper.toDetailAn(card);
        out.setInitialPin(initialPin);
        return out;
    }


    // ============================ CẬP NHẬT ============================
    @Transactional
    public SmartCardDTO.CardDetail updateInfo(Long id, SmartCardDTO.UpdateInfoRequest req) {
        SmartCard c = owned(id);
        requireUsable(c);
        requireTenantPin(c, req == null ? null : req.getPin()); // người thuê phải nhập PIN (chip kiểm)
        if (blankToNull(req.getHolderName()) != null) c.setHolderName(req.getHolderName().trim());
        if (req.getDateOfBirth() != null) c.setDateOfBirth(req.getDateOfBirth());
        if (req.getExpiryDate() != null) {
            if (req.getExpiryDate().isBefore(c.getIssuedDate())) throw new IllegalArgumentException("Hạn sử dụng phải sau ngày đăng ký");
            c.setExpiryDate(req.getExpiryDate());
        }
        c.setRoomNumber(c.getRoom().getRoomNumber());
        writeInfoToChip(c.getCardUid(), infoOf(c));
        c.setInfoVersion(nz(c.getInfoVersion()) + 1);
        return SmartCardMapper.toDetailAn(c);
    }

    @Transactional
    public SmartCardDTO.CardDetail updatePhoto(Long id, MultipartFile photo, String pin) {
        SmartCard c = owned(id);
        requireUsable(c);
        requireTenantPin(c, pin);
        BufferedImage image = storage.readUpload(photo);
        c.setChipPhotoHash(writeImageToChip(c.getCardUid(), storage.compressForCard(image)));
        storePhoto(c, image);
        return SmartCardMapper.toDetailAn(c);
    }

    // ============================ ĐỒNG BỘ HỒ SƠ NGƯỜI THUÊ -> CHIP ============================
    /**
     * Gọi sau khi chủ trọ sửa người dùng. Ghi xuống chip LUÔN cần PIN của người thuê, nên ở đây chỉ đánh dấu
     * chipSyncPending; chủ trọ bấm "Ghi lại xuống thẻ" khi người thuê có mặt và nhập PIN.
     */
    @Transactional
    public SmartCardDTO.SyncResult syncTenant(Long tenantId, boolean photoChanged) {
        int pending = 0;
        for (SmartCard c : cardRepository.findByTenantIdAndStatusIn(tenantId, LIVE)) {
            c.setChipSyncPending(true);
            cardRepository.save(c);
            pending++;
        }
        String msg = pending == 0 ? "Người dùng chưa có thẻ"
                : "Thông tin mới chưa ghi xuống " + pending + " thẻ – cần người thuê nhập PIN (nút \"Ghi lại xuống thẻ\")";
        return SmartCardDTO.SyncResult.builder().synced(0).pending(pending).message(msg).build();
    }

    /** Nút "Ghi lại xuống thẻ": người thuê nhập PIN (chip kiểm) rồi mới ghi hồ sơ mới xuống chip. */
    @Transactional
    public SmartCardDTO.CardDetail syncCard(Long id, String pin) {
        SmartCard c = owned(id);
        requireUsable(c);
        requireTenantPin(c, pin);
        secure.exclusive(() -> { rewriteChip(c, true); return null; });
        c.setChipSyncPending(false);
        return SmartCardMapper.toDetailAn(c);
    }

    private void rewriteChip(SmartCard c, boolean withPhoto) {
        User t = c.getTenant();
        placeInReader(c.getCardUid());
        if (blankToNull(t.getFullName()) != null) c.setHolderName(t.getFullName().trim());
        tenantProfileRepository.findByUserId(t.getId()).map(p -> p.getDateOfBirth()).ifPresent(c::setDateOfBirth);
        c.setRoomNumber(c.getRoom().getRoomNumber());
        writeInfoToChip(c.getCardUid(), infoOf(c));
        c.setInfoVersion(nz(c.getInfoVersion()) + 1);
        if (withPhoto) {
            BufferedImage img = storage.loadUserPortrait(t.getId());
            if (img != null) {
                c.setChipPhotoHash(writeImageToChip(c.getCardUid(), storage.compressForCard(img)));
                storePhoto(c, img);
            }
        }
    }

    /**
     * Thẻ là THẺ CỨNG: server không tự "đặt" thẻ vào đầu đọc. Người thuê phải cắm đúng thẻ vào cây quẹt;
     * khe trống => báo rõ, khe có thẻ khác => bridge trả 409 "sai thẻ" ở lệnh tiếp theo.
     */
    private void placeInReader(String uid) {
        if (!bridge.status().path("cardPresent").asBoolean(false)) {
            throw new IllegalArgumentException("Chưa có thẻ trong cây quẹt – người thuê cắm thẻ của mình vào cây rồi thử lại");
        }
    }

    @Transactional
    public SmartCardDTO.CardItem setStatus(Long id, String status, String pin) {
        SmartCard c = owned(id);
        Enum.CardStatus st = parseStatus(status);
        if (c.getStatus() == Enum.CardStatus.REVOKED && st != Enum.CardStatus.REVOKED) {
            throw new IllegalArgumentException("Thẻ đã thu hồi không thể kích hoạt lại, hãy cấp lại thẻ");
        }
        if (st == c.getStatus()) {
            throw new IllegalArgumentException(st == Enum.CardStatus.ACTIVE ? "Thẻ đang hoạt động, không cần kích hoạt lại"
                    : st == Enum.CardStatus.LOCKED ? "Thẻ đã bị khóa rồi" : "Thẻ đã thu hồi rồi");
        }
        if (st == Enum.CardStatus.ACTIVE) {
            // MỞ KHÓA: chỉ chủ trọ, không cần PIN. PIN trên chip (nếu bị khóa do nhập sai) tự gỡ lần tới cắm vào cây quẹt.
            c.setPinUnblockPending(true);
        }
        // KHÓA / THU HỒI: chủ trọ quyết, KHÔNG cần PIN người thuê (thẻ có thể đang mất / người thuê không hợp tác).
        // Lệnh khóa ghi xuống chip (có chữ ký server) ngay lần tới thẻ cắm vào cây quẹt.
        c.setStatus(st);
        return SmartCardMapper.toItemAn(c);
    }

    // ============================ ĐỌC CHIP / PIN ============================
    @Transactional
    public SmartCardDTO.CardReadResult readCard(Long id, String pin, boolean includeImage) {
        SmartCard c = owned(id);
        JsonNode r = bridge.readAll(c.getCardUid(), pin, includeImage);
        String raw = r.path("infoText").asText(null);
        String[] parts = raw == null ? new String[0] : raw.split("\\|", -1);
        String imgHex = r.path("imageHex").asText(null);
        int balance = r.path("balance").asInt();
        c.setLastKnownBalance(balance);

        String expected = infoOf(c);
        boolean infoOk = expected.equals(raw);
        // Ảnh: so SHA-256 ảnh đọc từ chip với ảnh server đã ghi (chỉ khi có đọc ảnh)
        Boolean photoOk = null;
        if (includeImage && c.getChipPhotoHash() != null) {
            photoOk = imgHex != null && !imgHex.isEmpty()
                    && c.getChipPhotoHash().equals(chipImageHash(HexFormat.of().parseHex(imgHex)));
        }
        return SmartCardDTO.CardReadResult.builder()
                .cardUid(c.getCardUid())
                .holderName(part(parts, 0)).dateOfBirth(part(parts, 1)).issuedDate(part(parts, 2))
                .expiryDate(part(parts, 3)).roomNumber(part(parts, 4))
                .identityNumber(part(parts, 5)).phoneNumber(part(parts, 6))
                .tenantEmail(c.getTenant().getEmail()) // PIN đúng mới trả
                .propertyName(part(parts, 7)).hometown(part(parts, 8)).lockerNumbers(part(parts, 9))
                .rawInfo(raw)
                .photoBase64(imgHex == null || imgHex.isEmpty() ? null : Base64.getEncoder().encodeToString(HexFormat.of().parseHex(imgHex)))
                .balance(balance)
                .pinTriesRemaining(r.path("pinTriesRemaining").isMissingNode() ? null : r.path("pinTriesRemaining").asInt())
                .infoMatchesServer(infoOk)
                .photoMatchesServer(photoOk)
                .matchesServer(infoOk && !Boolean.FALSE.equals(photoOk))
                .build();
    }

    public JsonNode verifyPin(Long id, String pin) {
        return bridge.verifyPin(uidOf(id), pin);
    }

    /** Đặt lại PIN – bước 1: server gửi mã 6 số về app người thuê. */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> requestPinReset(Long id) {
        return pinService.requestAdminReset(owned(id));
    }

    /** Đặt lại PIN – bước 2: nhập mã người thuê đọc => PIN ngẫu nhiên mới ghi xuống chip, trả về 1 lần. */
    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public java.util.Map<String, Object> confirmPinReset(Long id, SmartCardDTO.PinResetConfirm req) {
        SmartCard c = owned(id);
        requireUsable(c);
        placeInReader(c.getCardUid());
        String pin = pinService.confirmAdminReset(c, req == null ? null : req.getRequestId(), req == null ? null : req.getCode());
        return java.util.Map.of("newPin", pin, "message", "Đã đặt lại PIN. Đưa PIN mới cho người thuê và nhắc họ đổi sang PIN riêng");
    }

    // ============================ VÍ TRÊN THẺ (bắt buộc OTP gửi về điện thoại người thuê) ============================
    /** Bước 1: gửi mã OTP tới điện thoại người thuê. */
    @Transactional(readOnly = true)
    public CardGatewayDTO.WalletOtpResponse walletOtp(Long id, SmartCardDTO.WalletOtpRequest req) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu");
        SmartCard c = owned(id);
        requireUsable(c);
        if (!"CREDIT".equalsIgnoreCase(req.getType() == null ? "" : req.getType().trim())) {
            throw new IllegalArgumentException("Chủ trọ chỉ được nạp tiền cho người thuê; thanh toán do người thuê tự làm ở máy quẹt");
        }
        return walletService.requestOtp(c, "CREDIT", req.getAmount(), "ứng dụng chủ trọ");
    }

    /** Bước 2: nạp tiền – cần requestId + OTP. */
    @Transactional
    public SmartCardDTO.WalletResult credit(Long id, SmartCardDTO.AmountRequest req) {
        return wallet(id, Enum.CardTransactionType.CREDIT, req);
    }

    private SmartCardDTO.WalletResult wallet(Long id, Enum.CardTransactionType type, SmartCardDTO.AmountRequest req) {
        SmartCard c = owned(id);
        requireUsable(c);
        int amount = amount(req);
        if (blankToNull(req.getRequestId()) == null || blankToNull(req.getOtp()) == null) {
            throw new IllegalArgumentException("Cần mã xác nhận (OTP) gửi về điện thoại người thuê");
        }
        CardGatewayDTO.WalletReceiptResponse r = walletService.executeViaBridge(c, type.name(), amount,
                req.getRequestId(), req.getOtp(), req.getPin(), req.getDescription(), currentEmail());
        return SmartCardDTO.WalletResult.builder().balance(r.getBalance()).amount(r.getAmount()).type(r.getType())
                .macValid(r.getMacValid()).transactionId(r.getTransactionId()).build();
    }

    // Chủ trọ KHÔNG có quẹt thẻ (mở cổng / tủ / mượn trả), thanh toán hay xem số dư riêng:
    // các việc đó chỉ người thuê làm ở máy quẹt bằng thẻ + PIN của mình.

    // ============================ helpers ============================
    private void writeInfoToChip(String uid, String info) {
        secure.admin(uid, CardCrypto.INS_ADMIN_AUTH, payload -> bridge.writeInfo(uid, payload, info));
    }

    /** Ghi ảnh xuống chip, trả về SHA-256 của bản ảnh nằm trên chip (đã đệm tới bội số 16 byte như chip lưu). */
    private String writeImageToChip(String uid, byte[] jpeg) {
        secure.admin(uid, CardCrypto.INS_ADMIN_AUTH, payload -> bridge.writeImage(uid, payload, jpeg));
        return chipImageHash(jpeg);
    }

    static String chipImageHash(byte[] img) {
        byte[] padded = java.util.Arrays.copyOf(img, (img.length + 15) / 16 * 16);
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(padded));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Thẻ đang cắm trong CÂY QUẸT dùng được để cấp khi: chưa có chủ (hoặc đã thu hồi) VÀ (còn trắng hoặc server
     * có khóa của nó). Server KHÔNG tự sinh thẻ: thẻ trắng phải được cắm vào cây trước (the_N_<UID>.bat → Cắm vào cây).
     */
    private JsonNode usableCardInReader() {
        if (!bridge.status().path("cardPresent").asBoolean(false)) {
            throw new IllegalArgumentException("Chưa có thẻ trong cây quẹt – cắm 1 thẻ TRẮNG vào cây rồi bấm cấp thẻ");
        }
        JsonNode pk = bridge.publicKey();
        if (usable(pk)) return pk;
        throw new IllegalArgumentException("Thẻ đang cắm trong cây đã được cấp cho người khác – rút ra và cắm 1 thẻ TRẮNG");
    }

    private boolean usable(JsonNode pk) {
        String uid = crypto.fingerprint(pk.path("modulusHex").asText(), pk.path("exponentHex").asText());
        SmartCard existing = cardRepository.findByCardUid(uid).orElse(null);
        if (existing != null && existing.getStatus() != Enum.CardStatus.REVOKED) return false;
        String state = bridge.cardStatus(uid).path("state").asText("");
        return "BLANK".equals(state) || keyStore.find(uid).isPresent();
    }

    private void storePhoto(SmartCard c, BufferedImage image) {
        int version = nz(c.getPhotoVersion()) + 1;
        c.setPhotoPath(storage.saveCardPhoto(c.getId(), version, image));
        c.setPhotoVersion(version);
        c.setPhotoUpdatedAt(LocalDateTime.now());
        c.setPhotoPurgedAt(null);
    }

    /** Thông tin thêm ghi lên chip (sau 5 trường gốc): CCCD, SĐT, khu trọ, quê quán. */
    private record ThongTinThem(String cccd, String sdt, String khuTro, String queQuan, String tu) { }

    private ThongTinThem extraInfo(User t, Room room) {
        String que = t == null ? null : tenantProfileRepository.findByUserId(t.getId()).map(p -> p.getHometown()).orElse(null);
        // Tủ bưu kiện được giao trong khu trọ của phòng (nhiều tủ => "A01,A02")
        String tu = t == null || room == null || room.getProperty() == null ? null
                : lockerRepository.findForTenantInProperty(t.getId(), room.getProperty().getId()).stream()
                        .map(com.example.QLPT.Enity.ParcelLocker::getLockerNumber).sorted()
                        .collect(java.util.stream.Collectors.joining(","));
        return new ThongTinThem(t == null ? null : t.getIdentityNumber(), t == null ? null : t.getPhoneNumber(),
                room == null || room.getProperty() == null ? null : room.getProperty().getName(), que, tu);
    }

    /** Dữ liệu chip đúng của 1 thẻ theo hồ sơ hiện tại (để ghi / so khớp khi đọc). */
    private String infoOf(SmartCard c) {
        return infoText(c.getHolderName(), c.getDateOfBirth(), c.getIssuedDate(), c.getExpiryDate(), c.getRoomNumber(),
                extraInfo(c.getTenant(), c.getRoom()));
    }

    /** Chip chỉ chứa tối đa 240 byte (đã đệm 16). */
    private static final int CHIP_INFO_MAX = 240;

    /**
     * "hoTen|ngaySinh|ngayDK|hanSD|phong|cccd|sdt|khuTro|queQuan|tuBuuKien" (5 trường đầu giữ nguyên thứ tự cũ => thẻ /
     * cây quẹt cũ vẫn đọc được). Quá 240 byte: rút gọn quê quán, rồi tên khu trọ; vẫn quá thì báo rút gọn họ tên.
     */
    private static String infoText(String name, LocalDate dob, LocalDate issued, LocalDate expiry, String room, ThongTinThem x) {
        String goc = clean(name) + "|" + fmt(dob) + "|" + fmt(issued) + "|" + fmt(expiry) + "|" + clean(room);
        String cccd = clean(x.cccd()), sdt = clean(x.sdt()), khu = clean(x.khuTro()), que = clean(x.queQuan());
        String tu = clean(x.tu());
        while (true) {
            String s = goc + "|" + cccd + "|" + sdt + "|" + khu + "|" + que + "|" + tu;
            if (vua(s)) return s;
            if (!que.isEmpty()) que = que.substring(0, que.length() - 1).trim();
            else if (!khu.isEmpty()) khu = khu.substring(0, khu.length() - 1).trim();
            else if (vua(goc + "|" + cccd + "|" + sdt + "|||" + tu)) return goc + "|" + cccd + "|" + sdt + "|||" + tu;
            else throw new IllegalArgumentException("Thông tin quá dài để ghi lên thẻ (tối đa 240 byte), hãy rút gọn họ tên");
        }
    }

    private static boolean vua(String s) {
        return ((s.getBytes(StandardCharsets.UTF_8).length + 15) / 16) * 16 <= CHIP_INFO_MAX;
    }

    private static String fmt(LocalDate d) { return d == null ? "" : d.format(CARD_DATE); }
    private static String clean(String s) { return s == null ? "" : s.replace("|", " ").trim(); }
    private static String part(String[] p, int i) { return i < p.length && !p[i].isEmpty() ? p[i] : null; }
    private static int nz(Integer i) { return i == null ? 0 : i; }
    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s; }

    private static int amount(SmartCardDTO.AmountRequest req) {
        if (req == null || req.getAmount() == null) throw new IllegalArgumentException("Thiếu số tiền");
        return req.getAmount();
    }

    /** Thao tác thay đổi thẻ của chủ trọ: người thuê phải nhập PIN, CHIP tự kiểm (sai => trừ lượt, 5 lần khóa). */
    private void requireTenantPin(SmartCard c, String pin) {
        if (pin == null || !pin.trim().matches("[0-9]{4,8}")) {
            throw new IllegalArgumentException("Cần người thuê nhập PIN thẻ (4-8 chữ số)");
        }
        placeInReader(c.getCardUid());
        bridge.verifyPin(c.getCardUid(), pin.trim()); // sai PIN => CardBridgeException (422 + số lần còn lại)
    }

    private static void requireUsable(SmartCard c) {
        if (c.getStatus() == Enum.CardStatus.REVOKED) throw new IllegalArgumentException("Thẻ đã bị thu hồi");
    }

    private String uidOf(Long id) {
        return owned(id).getCardUid();
    }

    private SmartCard owned(Long id) {
        SmartCard c = cardRepository.findDetailById(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thẻ"));
        if (!c.getRoom().getProperty().getLandlord().getEmail().equals(currentEmail())) {
            throw new IllegalArgumentException("Bạn không có quyền với thẻ này");
        }
        return c;
    }

    private static String photoPath(SmartCard c) {
        return "/api/landlady/cards/" + c.getId() + "/photo";
    }

    private static Enum.CardStatus parseStatus(String s) {
        try {
            return Enum.CardStatus.valueOf(s.trim().toUpperCase());
        } catch (Exception e) {
            throw new IllegalArgumentException("Trạng thái không hợp lệ: " + s);
        }
    }

    static PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)));
    }

    static String currentEmail() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
