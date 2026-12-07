package com.example.QLPT.security_ATBM.AES_256_Data;

import jakarta.persistence.Convert;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.EntityType;
import lombok.RequiredArgsConstructor;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * TỰ MÃ HÓA DỮ LIỆU CŨ KHI KHỞI ĐỘNG – không phải làm lại database.
 *
 * Quét MỌI entity, tìm MỌI field gắn @Convert(AES_256_Data / AES_256_Date / AES_256_Email) => biết bảng + cột cần mã hóa.
 * Với từng cột:
 *  1. Cột kiểu cũ (date, varchar ngắn…) => đổi sang TEXT (giữ nguyên dữ liệu) để chứa được bản mã.
 *  2. Dòng nào còn chữ thường (giải mã bằng khóa của mình thất bại) => mã hóa rồi ghi lại.
 * Thêm @Convert vào cột mới sau này => lần khởi động tới tự mã hóa luôn data cũ của cột đó.
 * Chạy lại nhiều lần không sao: dòng đã mã hóa thì bỏ qua (không mã hóa 2 lần).
 */
@Component
@RequiredArgsConstructor
@org.springframework.core.annotation.Order(1)
public class MaHoaDuLieuCu implements ApplicationRunner {

    private final EntityManagerFactory emf;
    private final JdbcTemplate jdbc;

    /** coDinh = email: mã hóa cố định (cùng chuỗi cùng bản mã) để vẫn tìm được. */
    private record Cot(String bang, String cot, String id, boolean coDinh) { }

    @Override
    public void run(ApplicationArguments args) {
        int tong = 0;
        for (Cot c : timCotMaHoa()) {
            try {
                doiSangText(c);
                tong += maHoaCot(c);
            } catch (RuntimeException e) {
                System.err.println("[AES-256] Bỏ qua " + c.bang() + "." + c.cot() + ": " + e.getMessage());
            }
        }
        System.out.println("[AES-256] Đã mã hóa " + tong + " ô dữ liệu cũ (mọi cột gắn @Convert AES).");
    }

    /** Bảng + cột (tên thật trong DB) của mọi field gắn converter AES, lấy từ metamodel Hibernate. */
    private List<Cot> timCotMaHoa() {
        SessionFactoryImplementor sf = emf.unwrap(SessionFactoryImplementor.class);
        List<Cot> out = new ArrayList<>();
        for (EntityType<?> et : emf.getMetamodel().getEntities()) {
            Class<?> cls = et.getJavaType();
            if (!(sf.getMappingMetamodel().getEntityDescriptor(cls) instanceof AbstractEntityPersister p)) continue;
            for (Class<?> k = cls; k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    Convert cv = f.getAnnotation(Convert.class);
                    if (cv == null || (cv.converter() != AES_256_Data.class && cv.converter() != AES_256_Date.class
                            && cv.converter() != AES_256_Email.class)) continue;
                    String[] cols = p.getPropertyColumnNames(f.getName());
                    if (cols.length == 1) out.add(new Cot(p.getTableName(), cols[0], p.getIdentifierColumnNames()[0],
                            cv.converter() == AES_256_Email.class));
                }
            }
        }
        return out;
    }

    /** Cột chưa phải TEXT (VD date, varchar(255)) => ALTER sang TEXT, dữ liệu cũ đổi thành chuỗi. */
    private void doiSangText(Cot c) {
        List<String> kieu = jdbc.queryForList(
                "SELECT data_type FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = ? AND column_name = ?",
                String.class, c.bang(), c.cot());
        if (kieu.isEmpty() || "text".equals(kieu.get(0))) return;
        jdbc.execute("ALTER TABLE " + c.bang() + " ALTER COLUMN " + c.cot() + " TYPE TEXT USING " + c.cot() + "::text");
        System.out.println("[AES-256] Đổi cột " + c.bang() + "." + c.cot() + " (" + kieu.get(0) + ") sang TEXT để chứa bản mã");
    }

    private int maHoaCot(Cot c) {
        int n = 0;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT " + c.id() + " AS id, " + c.cot() + " AS v FROM " + c.bang() + " WHERE " + c.cot() + " IS NOT NULL");
        for (Map<String, Object> r : rows) {
            String v = String.valueOf(r.get("v"));
            if (v.isEmpty() || AES_256_Data.isEncrypted(v)) continue;
            jdbc.update("UPDATE " + c.bang() + " SET " + c.cot() + " = ? WHERE " + c.id() + " = ?", c.coDinh() ? AES_256_Data.encryptDeterministic(AES_256_Email.chuanHoa(v)) : AES_256_Data.encrypt(v), r.get("id"));
            n++;
        }
        if (n > 0) System.out.println("[AES-256] " + c.bang() + "." + c.cot() + ": mã hóa " + n + " dòng cũ");
        return n;
    }
}
