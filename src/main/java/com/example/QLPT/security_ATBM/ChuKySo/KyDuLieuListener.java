package com.example.QLPT.security_ATBM.ChuKySo;

import jakarta.persistence.PostLoad;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

/** Lưu (thêm / sửa qua server) => ký lại; đọc từ DB => kiểm chữ ký. */
public class KyDuLieuListener {

    @PrePersist
    @PreUpdate
    public void ky(Object o) {
        if (o instanceof CoChuKy c && KyDuLieu.sanSang()) c.setChuKy(KyDuLieu.ky(c));
    }

    @PostLoad
    public void kiem(Object o) {
        if (!(o instanceof CoChuKy c) || !KyDuLieu.sanSang()) return;
        boolean sai = !KyDuLieu.hopLe(c);
        c.setBiSua(sai);
        if (sai && c.chanKhiBiSua() && !KyDuLieu.dangQuet()) {
            throw new DuLieuBiSuaException(o.getClass().getSimpleName());
        }
    }
}
