package com.example.QLPT.TheThongMinh.ChuTro;

import com.example.QLPT.Enity.CardAccessLog;
import com.example.QLPT.Enity.CardTransaction;
import com.example.QLPT.Enity.SmartCard;
import org.springframework.data.domain.Slice;

import java.time.LocalDate;
import java.util.function.Function;

/** Entity -> DTO dùng chung cho màn chủ trọ và màn người thuê (tránh lặp code). */
public final class SmartCardMapper {

    private SmartCardMapper() { }

    public static SmartCardDTO.CardItem toItem(SmartCard c, String photoUrl) {
        boolean hasPhoto = c.getPhotoPath() != null;
        return SmartCardDTO.CardItem.builder()
                .id(c.getId())
                .cardUid(c.getCardUid())
                .holderName(c.getHolderName())
                .tenantId(c.getTenant().getId())
                .roomId(c.getRoom().getId())
                .roomNumber(c.getRoomNumber())
                .propertyName(c.getRoom().getProperty() == null ? null : c.getRoom().getProperty().getName())
                .status(c.getStatus().name())
                .expiryDate(c.getExpiryDate())
                .expired(c.getExpiryDate() != null && c.getExpiryDate().isBefore(LocalDate.now()))
                .photoVersion(c.getPhotoVersion())
                .photoAvailable(hasPhoto)
                .photoUrl(hasPhoto ? photoUrl + "?v=" + c.getPhotoVersion() : null)
                .infoVersion(c.getInfoVersion())
                .previousOwnerId(c.getPreviousOwnerId())
                .ownerChangedAt(c.getOwnerChangedAt())
                // Số dư nằm trong chip: chỉ hiện khi thẻ đang cắm trong cây
                .inReader(com.example.QLPT.TheThongMinh.KetNoiThe.TheTrongCay.dangCam(c.getCardUid()))
                .lastKnownBalance(com.example.QLPT.TheThongMinh.KetNoiThe.TheTrongCay.dangCam(c.getCardUid()) ? c.getLastKnownBalance() : null)
                .lastSeenAt(c.getLastSeenAt())
                .updatedAt(c.getUpdatedAt())
                .chipSyncPending(Boolean.TRUE.equals(c.getChipSyncPending()))
                .build();
    }

    public static SmartCardDTO.CardDetail toDetail(SmartCard c, String photoUrl) {
        return SmartCardDTO.CardDetail.builder()
                .card(toItem(c, photoUrl))
                .tenantEmail(c.getTenant().getEmail())
                .dateOfBirth(c.getDateOfBirth())
                .issuedDate(c.getIssuedDate())
                .contractId(c.getContract() == null ? null : c.getContract().getId())
                .photoUpdatedAt(c.getPhotoUpdatedAt())
                .photoPurgedAt(c.getPhotoPurgedAt())
                .createdAt(c.getCreatedAt())
                .build();
    }

    // ============================ PHÍA CHỦ TRỌ: ẨN THÔNG TIN ============================
    /**
     * Chủ trọ KHÔNG được xem thông tin người thuê từ server: chỉ họ tên + UID (+ trạng thái thẻ để quản lý).
     * Phòng, khu, ảnh, hạn, số dư, email, ngày sinh… chỉ hiện khi người thuê nhập PIN cho chip giải mã (Đọc chip).
     */
    public static SmartCardDTO.CardItem toItemAn(SmartCard c) {
        return SmartCardDTO.CardItem.builder()
                .id(c.getId())
                .cardUid(c.getCardUid())
                .holderName(c.getHolderName())
                .tenantId(c.getTenant().getId())
                .roomId(c.getRoom().getId())
                .status(c.getStatus().name())
                .expired(c.getExpiryDate() != null && c.getExpiryDate().isBefore(LocalDate.now()))
                .photoAvailable(false)
                .photoVersion(c.getPhotoVersion())
                .infoVersion(c.getInfoVersion())
                .inReader(com.example.QLPT.TheThongMinh.KetNoiThe.TheTrongCay.dangCam(c.getCardUid()))
                .lastSeenAt(c.getLastSeenAt())
                .updatedAt(c.getUpdatedAt())
                .chipSyncPending(Boolean.TRUE.equals(c.getChipSyncPending()))
                .build();
    }

    public static SmartCardDTO.CardDetail toDetailAn(SmartCard c) {
        return SmartCardDTO.CardDetail.builder()
                .card(toItemAn(c))
                .contractId(c.getContract() == null ? null : c.getContract().getId())
                .createdAt(c.getCreatedAt())
                .build();
    }

    public static SmartCardDTO.LogItem toLog(CardAccessLog l) {
        return SmartCardDTO.LogItem.builder()
                .id(l.getId()).action(l.getAction().name()).granted(l.getGranted()).reason(l.getReason())
                .deviceId(l.getDeviceId()).note(l.getNote()).createdAt(l.getCreatedAt()).build();
    }

    public static SmartCardDTO.TransactionItem toTransaction(CardTransaction t) {
        return SmartCardDTO.TransactionItem.builder()
                .id(t.getId()).type(t.getType().name()).amount(t.getAmount()).balanceAfter(t.getBalanceAfter())
                .macValid(t.getMacValid()).description(t.getDescription()).createdAt(t.getCreatedAt()).build();
    }

    public static <E, D> SmartCardDTO.PageResponse<D> page(Slice<E> slice, Function<E, D> mapper) {
        return SmartCardDTO.PageResponse.<D>builder()
                .items(slice.getContent().stream().map(mapper).toList())
                .page(slice.getNumber())
                .size(slice.getSize())
                .hasNext(slice.hasNext())
                .build();
    }
}
