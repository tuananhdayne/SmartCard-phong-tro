package com.example.QLPT.security_ATBM.ChuKySo;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.metamodel.EntityType;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Khởi động (sau MaHoaDuLieuCu):
 *  - Lần đầu: ký toàn bộ dữ liệu cũ (chưa có chữ ký) rồi ghi file đánh dấu.
 *  - Các lần sau: quét mọi dòng có chữ ký, in ra dòng bị sửa ngoài server.
 * quet() cũng dùng cho API kiểm tra của chủ trọ.
 */
@Component
@Order(2)
@RequiredArgsConstructor
public class KiemTraChuKy implements ApplicationRunner {

    @PersistenceContext
    private EntityManager em;
    private final PlatformTransactionManager tx;
    private final KyDuLieu kyDuLieu;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!KyDuLieu.daKyLanDau()) {
            int n = new TransactionTemplate(tx).execute(s -> kyDuLieuCu());
            kyDuLieu.danhDauDaKy();
            System.out.println("[CHỮ KÝ SỐ] Đã ký " + n + " dòng dữ liệu cũ (RSA-2048). Từ giờ sửa ngoài server sẽ bị phát hiện.");
            return;
        }
        List<Map<String, Object>> sai = quet();
        if (sai.isEmpty()) System.out.println("[CHỮ KÝ SỐ] Kiểm tra toàn bộ: không có dữ liệu bị sửa ngoài server.");
        else System.err.println("[CHỮ KÝ SỐ] CẢNH BÁO: " + sai.size() + " dòng bị sửa ngoài server (sai chữ ký): " + sai);
    }

    private int kyDuLieuCu() {
        int n = 0;
        KyDuLieu.datDangQuet(true);
        try {
            for (Class<?> cls : loaiCoChuKy()) {
                for (Object o : em.createQuery("select e from " + cls.getSimpleName() + " e", cls).getResultList()) {
                    CoChuKy c = (CoChuKy) o;
                    if (c.getChuKy() == null || c.getChuKy().isBlank()) {
                        c.setChuKy(KyDuLieu.ky(c)); // flush cuối giao dịch => UPDATE
                        n++;
                    }
                }
            }
        } finally {
            KyDuLieu.datDangQuet(false);
        }
        return n;
    }

    /** Danh sách dòng sai chữ ký: {bang, id}. */
    public List<Map<String, Object>> quet() {
        return new TransactionTemplate(tx).execute(s -> {
            List<Map<String, Object>> out = new ArrayList<>();
            KyDuLieu.datDangQuet(true);
            try {
                for (Class<?> cls : loaiCoChuKy()) {
                    for (Object o : em.createQuery("select e from " + cls.getSimpleName() + " e", cls).getResultList()) {
                        if (((CoChuKy) o).isBiSua()) {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("bang", cls.getSimpleName());
                            m.put("id", em.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(o));
                            out.add(m);
                        }
                    }
                }
            } finally {
                KyDuLieu.datDangQuet(false);
                s.setRollbackOnly(); // chỉ đọc
            }
            return out;
        });
    }

    private List<Class<?>> loaiCoChuKy() {
        List<Class<?>> out = new ArrayList<>();
        for (EntityType<?> et : em.getMetamodel().getEntities()) {
            if (CoChuKy.class.isAssignableFrom(et.getJavaType())) out.add(et.getJavaType());
        }
        return out;
    }
}
