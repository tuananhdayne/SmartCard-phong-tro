package com.example.QLPT.TheThongMinh.MaCua;

import com.example.QLPT.Enity.DoorCode;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Repository.DoorCodeRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MÃ CỬA OFFLINE: chủ trọ đặt / đổi mã (app), máy quẹt tải bản băm về để tự kiểm khi mất kết nối server.
 * Băm PBKDF2-HmacSHA256 + muối 16 byte ngẫu nhiên, 120.000 vòng (máy quẹt C# dùng Rfc2898DeriveBytes cùng tham số).
 */
@Service
@RequiredArgsConstructor
public class DoorCodeService {

    private static final long ID = 1L;
    private static final int ITERATIONS = 120_000;
    private static final HexFormat HEX = HexFormat.of();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final com.example.QLPT.Repository.SharedItemRepository itemRepository;
    private final DoorCodeRepository repo;
    private final SmartCardRepository cardRepository;

    /** Phiên bản mã cửa hiện tại (0 = chưa đặt). Máy quẹt dò mỗi giây để biết có cần tải lại. */
    @Transactional(readOnly = true)
    public long version() {
        return repo.findById(ID).map(DoorCode::getVersion).orElse(0L);
    }

    /** Chủ trọ xem mã chung (giải mã từ cột AES-256-GCM) + phiên bản. Cây quẹt không dùng API này. */
    @Transactional(readOnly = true)
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        DoorCode d = repo.findById(ID).orElse(null);
        m.put("set", d != null);
        m.put("code", d == null ? null : d.getMaMaHoa()); // null: mã đặt trước khi có cột này => đổi lại 1 lần là xem được
        m.put("version", d == null ? 0 : d.getVersion());
        m.put("updatedAt", d == null || d.getUpdatedAt() == null ? null : d.getUpdatedAt().toString());
        return m;
    }

    /** Chủ trọ đặt / đổi mã cửa: 4-8 chữ số. version + 1 => máy quẹt cập nhật ngay lần dò kế tiếp. */
    @Transactional
    public Map<String, Object> change(String code) {
        String c = code == null ? "" : code.trim();
        if (!c.matches("\\d{4,8}")) throw new IllegalArgumentException("Mã chung gồm 4-8 chữ số");
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        DoorCode d = repo.findById(ID).orElseGet(() -> DoorCode.builder().id(ID).version(0L).build());
        d.setSaltHex(HEX.formatHex(salt));
        d.setHashHex(HEX.formatHex(pbkdf2(c, salt, ITERATIONS)));
        d.setIterations(ITERATIONS);
        d.setMaMaHoa(c); // converter tự mã hóa AES-256-GCM khi lưu
        d.setVersion(d.getVersion() + 1);
        d.setUpdatedAt(LocalDateTime.now());
        d.setUpdatedBy(SecurityContextHolder.getContext().getAuthentication().getName());
        repo.save(d);
        return Map.of("message", "Đã đổi mã chung – cây quẹt tự cập nhật ngay (dùng khi mất kết nối server)", "version", d.getVersion());
    }

    /**
     * Gói đồng bộ cho máy quẹt (qua kênh ký HMAC): bản băm mã cửa. Thẻ bị khóa không cần gửi:
     * trạng thái khóa được ghi thẳng vào CHIP mỗi khi thẻ cắm vào cây lúc có server.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> forTerminal() {
        Map<String, Object> m = new LinkedHashMap<>();
        DoorCode d = repo.findById(ID).orElse(null);
        m.put("version", d == null ? 0 : d.getVersion());
        if (d != null) {
            m.put("saltHex", d.getSaltHex());
            m.put("hashHex", d.getHashHex());
            m.put("iterations", d.getIterations());
        }
        // Danh mục vật dụng chung: máy quẹt giữ sẵn để mượn / trả được khi mất server (nếu người thuê ủy quyền)
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (var it : itemRepository.findByActiveTrueOrderByNameAsc()) {
            items.add(Map.of("itemId", it.getId(), "name", it.getName(), "quantity", it.getQuantity()));
        }
        m.put("items", items);
        return m;
    }

    static byte[] pbkdf2(String code, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(code.toCharArray(), salt, iterations, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException("Không băm được mã cửa", e);
        }
    }
}
