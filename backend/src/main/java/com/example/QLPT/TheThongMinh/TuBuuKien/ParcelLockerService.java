package com.example.QLPT.TheThongMinh.TuBuuKien;

import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.ParcelLocker;
import com.example.QLPT.Enity.Property;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.ContractRepository;
import com.example.QLPT.Repository.ParcelLockerRepository;
import com.example.QLPT.Repository.PropertyRepository;
import com.example.QLPT.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * TỦ BƯU KIỆN.
 *  • Chủ trọ: đăng ký tủ (số tủ) cho khu trọ, giao tủ cho người thuê đang có hợp đồng ở khu đó, thu hồi / xóa tủ.
 *  • Máy quẹt: "Mở tủ" => server tra tủ của CHỦ THẺ trong đúng khu trọ của thẻ => chỉ mở tủ đó.
 *  • Người thuê: xem số tủ của mình trong app.
 */
@Service
@RequiredArgsConstructor
public class ParcelLockerService {

    private final ParcelLockerRepository lockers;
    private final PropertyRepository properties;
    private final ContractRepository contracts;
    private final UserRepository users;
    private final com.example.QLPT.Repository.SmartCardRepository cards;

    /** Số tủ có ghi trên chip => giao / thu hồi / xóa tủ thì thẻ của người đó cần ghi lại (nút "Ghi lại xuống thẻ"). */
    private void canGhiLaiThe(User t) {
        if (t == null) return;
        for (var c : cards.findByTenantIdAndStatusIn(t.getId(),
                List.of(Enum.CardStatus.ACTIVE, Enum.CardStatus.LOCKED))) {
            c.setChipSyncPending(true);
            cards.save(c);
        }
    }

    // ============================ CHỦ TRỌ ============================
    @Transactional(readOnly = true)
    public List<ParcelLockerDTO.LockerItem> listForLandlord() {
        return lockers.findForLandlord(email()).stream().map(ParcelLockerService::toItem).toList();
    }

    /** Khu trọ của chủ trọ + người thuê đang có hợp đồng ACTIVE (để chọn giao tủ). */
    @Transactional(readOnly = true)
    public List<ParcelLockerDTO.PropertyOption> options() {
        List<Property> props = properties.findByLandlordIdAndDeletedAtIsNull(me().getId());
        Map<Long, List<ParcelLockerDTO.TenantOption>> tenants = new HashMap<>();
        if (!props.isEmpty()) {
            for (Contract c : contracts.findByPropertyIdsAndStatus(props.stream().map(Property::getId).toList(), Enum.ContractStatus.ACTIVE)) {
                tenants.computeIfAbsent(c.getRoom().getProperty().getId(), k -> new ArrayList<>())
                        .add(new ParcelLockerDTO.TenantOption(c.getTenant().getId(), c.getTenant().getFullName(), c.getRoom().getRoomNumber()));
            }
        }
        return props.stream().map(p -> new ParcelLockerDTO.PropertyOption(p.getId(), p.getName(),
                tenants.getOrDefault(p.getId(), List.of()))).toList();
    }

    @Transactional
    public ParcelLockerDTO.LockerItem create(ParcelLockerDTO.CreateRequest req) {
        if (req == null || req.getPropertyId() == null) throw new IllegalArgumentException("Chọn khu trọ");
        String number = req.getLockerNumber() == null ? "" : req.getLockerNumber().trim().toUpperCase();
        if (!number.matches("[A-Z0-9-]{1,10}")) throw new IllegalArgumentException("Số tủ gồm 1-10 ký tự chữ/số (VD: 01, A12)");
        Property p = properties.findById(req.getPropertyId())
                .filter(x -> x.getDeletedAt() == null) // khu trọ đã xóa mềm coi như không tồn tại
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy khu trọ"));
        if (!p.getLandlord().getEmail().equals(email())) throw new IllegalArgumentException("Bạn không có quyền với khu trọ này");
        if (lockers.existsByPropertyIdAndLockerNumber(p.getId(), number)) throw new IllegalArgumentException("Tủ số " + number + " đã tồn tại");
        ParcelLocker l = lockers.save(ParcelLocker.builder().property(p).lockerNumber(number).build());
        if (req.getTenantId() != null) assignTo(l, req.getTenantId());
        return toItem(l);
    }

    /** Giao tủ cho người thuê (tenantId = null => thu hồi tủ). */
    @Transactional
    public ParcelLockerDTO.LockerItem assign(Long id, Long tenantId) {
        ParcelLocker l = owned(id);
        canGhiLaiThe(l.getTenant()); // người đang giữ tủ (nếu có)
        if (tenantId == null) {
            l.setTenant(null);
            l.setAssignedAt(null);
        } else {
            assignTo(l, tenantId);
        }
        return toItem(l);
    }

    @Transactional
    public void delete(Long id) {
        ParcelLocker l = owned(id);
        canGhiLaiThe(l.getTenant());
        lockers.delete(l);
    }

    private void assignTo(ParcelLocker l, Long tenantId) {
        boolean living = contracts.findByTenantIdAndStatus(tenantId, Enum.ContractStatus.ACTIVE).stream()
                .anyMatch(c -> c.getRoom().getProperty().getId().equals(l.getProperty().getId()));
        if (!living) throw new IllegalArgumentException("Người thuê không có hợp đồng đang hiệu lực ở khu trọ này");
        User t = users.findById(tenantId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy người thuê"));
        l.setTenant(t);
        l.setAssignedAt(LocalDateTime.now());
        canGhiLaiThe(t);
    }

    // ============================ MÁY QUẸT / NGƯỜI THUÊ ============================
    /** Tủ của chủ thẻ trong khu trọ của thẻ (null nếu chưa được giao tủ). */
    @Transactional(readOnly = true)
    public String lockerOf(SmartCard card) {
        return lockers.findForTenantInProperty(card.getTenant().getId(), card.getRoom().getProperty().getId())
                .stream().map(ParcelLocker::getLockerNumber).findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    public List<String> lockersOfTenant(Long tenantId) {
        return lockers.findByTenantId(tenantId).stream()
                .map(l -> l.getProperty().getName() + " – tủ " + l.getLockerNumber()).toList();
    }

    /** Sơ đồ tủ cho màn giả lập ở máy quẹt: chỉ số tủ + có người dùng hay chưa (KHÔNG lộ tên người thuê). */
    @Transactional(readOnly = true)
    public List<ParcelLockerDTO.LockerSlot> layout() {
        return lockers.findAllWithProperty().stream()
                .map(l -> new ParcelLockerDTO.LockerSlot(l.getProperty().getName(), l.getLockerNumber(), l.getTenant() != null))
                .toList();
    }

    // ============================ helpers ============================
    private ParcelLocker owned(Long id) {
        ParcelLocker l = lockers.findById(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tủ"));
        if (!l.getProperty().getLandlord().getEmail().equals(email())) throw new IllegalArgumentException("Bạn không có quyền với tủ này");
        return l;
    }

    private User me() {
        return users.findByEmail(email()).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản"));
    }

    private static String email() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    private static ParcelLockerDTO.LockerItem toItem(ParcelLocker l) {
        User t = l.getTenant();
        return new ParcelLockerDTO.LockerItem(l.getId(), l.getProperty().getId(), l.getProperty().getName(), l.getLockerNumber(),
                t == null ? null : t.getId(), t == null ? null : t.getFullName(), l.getAssignedAt());
    }
}
