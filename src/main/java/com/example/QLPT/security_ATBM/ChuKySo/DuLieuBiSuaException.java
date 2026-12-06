package com.example.QLPT.security_ATBM.ChuKySo;

/** Chữ ký số của 1 dòng dữ liệu không khớp => dữ liệu đã bị sửa ngoài server. */
public class DuLieuBiSuaException extends RuntimeException {
    public DuLieuBiSuaException(String loai) {
        super("Dữ liệu " + loai + " bị sửa trái phép (sai chữ ký số) – đã chặn, liên hệ quản trị");
    }
}
