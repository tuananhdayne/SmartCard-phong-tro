package com.example.QLPT.TheThongMinh.DoDung;

import com.example.QLPT.Enity.ItemLoan;
import com.example.QLPT.Enity.Property;
import com.example.QLPT.Enity.SharedItem;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.ItemLoanRepository;
import com.example.QLPT.Repository.PropertyRepository;
import com.example.QLPT.Repository.SharedItemRepository;
import com.example.QLPT.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * VẬT DỤNG CHO MƯỢN của khu trọ – chủ trọ thêm / sửa / xóa; người thuê mượn / trả ở máy quẹt bằng cách CHỌN.
 *  - Xóa = ẩn (giữ lịch sử mượn cũ). Đang có người mượn thì không xóa được, không giảm số lượng dưới số đang mượn.
 *  - Khu chưa có đồ nào => tạo sẵn vài món mặc định (chủ trọ sửa / xóa tùy ý).
 */
@Service
@RequiredArgsConstructor
public class SharedItemService {

    private static final Map<String, Integer> MAC_DINH = new LinkedHashMap<>();
    static {
        MAC_DINH.put("Thang nhôm", 1);
        MAC_DINH.put("Bơm xe", 2);
        MAC_DINH.put("Bộ dụng cụ sửa chữa", 1);
        MAC_DINH.put("Máy khoan", 1);
        MAC_DINH.put("Ô (dù) dùng chung", 4);
        MAC_DINH.put("Xe đẩy hàng", 1);
    }
    private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final SharedItemRepository itemRepository;
    private final ItemLoanRepository loanRepository;
    private final PropertyRepository propertyRepository;
    private final UserRepository userRepository;

    /** Khu trọ chưa từng có đồ cho mượn => tạo danh mục mặc định. */
    @Transactional
    public void ensureDefaults(Property property) {
        if (itemRepository.existsByPropertyId(property.getId())) return;
        MAC_DINH.forEach((ten, sl) -> itemRepository.save(SharedItem.builder().property(property).name(ten).quantity(sl).active(true).build()));
    }

    /** Danh sách theo từng khu trọ của chủ trọ: đồ, số lượng, đang mượn, ai đang mượn. */
    @Transactional
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Property p : propertyRepository.findByLandlordIdAndDeletedAtIsNull(landlord().getId())) {
            ensureDefaults(p);
            Map<Long, List<Map<String, Object>>> nguoiMuon = new HashMap<>();
            for (ItemLoan l : loanRepository.findOpenOfProperty(p.getId())) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("holderName", l.getCard().getHolderName());
                m.put("roomNumber", l.getCard().getRoomNumber());
                m.put("borrowedAt", l.getBorrowedAt() == null ? null : l.getBorrowedAt().format(F));
                nguoiMuon.computeIfAbsent(l.getItem().getId(), k -> new ArrayList<>()).add(m);
            }
            List<Map<String, Object>> items = new ArrayList<>();
            for (SharedItem it : itemRepository.findByPropertyIdAndActiveTrueOrderByNameAsc(p.getId())) {
                List<Map<String, Object>> ai = nguoiMuon.getOrDefault(it.getId(), List.of());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", it.getId());
                m.put("name", it.getName());
                m.put("quantity", it.getQuantity());
                m.put("borrowed", ai.size());
                m.put("available", Math.max(0, it.getQuantity() - ai.size()));
                m.put("borrowers", ai);
                items.add(m);
            }
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("propertyId", p.getId());
            g.put("propertyName", p.getName());
            g.put("items", items);
            out.add(g);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> create(Long propertyId, String name, Integer quantity) {
        Property p = propertyRepository.findById(propertyId == null ? -1 : propertyId)
                .filter(x -> x.getDeletedAt() == null && x.getLandlord().getId().equals(landlord().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy khu trọ của bạn"));
        String ten = ten(name);
        int sl = soLuong(quantity);
        ensureDefaults(p);
        // Trùng tên đồ đã xóa trước đó => khôi phục (giữ lịch sử mượn cũ)
        SharedItem it = itemRepository.findByPropertyIdAndNameIgnoreCase(p.getId(), ten).orElse(null);
        if (it != null && Boolean.TRUE.equals(it.getActive())) throw new IllegalArgumentException("Khu này đã có \"" + ten + "\"");
        if (it == null) it = SharedItem.builder().property(p).name(ten).build();
        it.setName(ten);
        it.setQuantity(sl);
        it.setActive(true);
        itemRepository.save(it);
        return Map.of("id", it.getId());
    }

    @Transactional
    public Map<String, Object> update(Long id, String name, Integer quantity) {
        SharedItem it = owned(id);
        if (name != null) {
            String ten = ten(name);
            itemRepository.findByPropertyIdAndNameIgnoreCase(it.getProperty().getId(), ten)
                    .filter(x -> !x.getId().equals(it.getId()))
                    .ifPresent(x -> { throw new IllegalArgumentException("Khu này đã có \"" + ten + "\""); });
            it.setName(ten);
        }
        if (quantity != null) {
            int sl = soLuong(quantity);
            long dang = loanRepository.countOpenOf(it.getId());
            if (sl < dang) throw new IllegalArgumentException("Đang có " + dang + " lượt mượn – số lượng không được nhỏ hơn " + dang);
            it.setQuantity(sl);
        }
        return Map.of("id", it.getId());
    }

    /** Xóa = ẩn khỏi danh mục (lịch sử mượn cũ vẫn giữ). Đang có người mượn => phải trả hết trước. */
    @Transactional
    public void delete(Long id) {
        SharedItem it = owned(id);
        long dang = loanRepository.countOpenOf(it.getId());
        if (dang > 0) throw new IllegalArgumentException("\"" + it.getName() + "\" đang được mượn (" + dang + ") – chờ trả hết rồi mới xóa");
        it.setActive(false);
    }

    private SharedItem owned(Long id) {
        return itemRepository.findById(id == null ? -1 : id)
                .filter(x -> Boolean.TRUE.equals(x.getActive()) && x.getProperty().getLandlord().getId().equals(landlord().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vật dụng"));
    }

    private static String ten(String name) {
        String t = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) throw new IllegalArgumentException("Tên vật dụng không được trống");
        if (t.length() > 80) throw new IllegalArgumentException("Tên vật dụng tối đa 80 ký tự");
        return t;
    }

    private static int soLuong(Integer q) {
        if (q == null || q < 1 || q > 999) throw new IllegalArgumentException("Số lượng từ 1 đến 999");
        return q;
    }

    private User landlord() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản"));
    }
}
