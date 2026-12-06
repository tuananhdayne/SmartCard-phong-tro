package com.example.QLPT.security_ATBM.AES_256_Data;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalDate;

/**
 * MÃ HÓA CỘT NGÀY (ngày sinh…) bằng AES-256-GCM – cùng khóa với AES_256_Data.
 * Trong Java vẫn là LocalDate; trong DB là chuỗi mã hóa (cột kiểu TEXT – MaHoaDuLieuCu tự đổi kiểu cột cũ).
 * Data cũ chưa mã hóa ("2006-01-31") vẫn đọc được bình thường, khởi động lại server sẽ tự mã hóa.
 */
@Converter
public class AES_256_Date implements AttributeConverter<LocalDate, String> {

    @Override
    public String convertToDatabaseColumn(LocalDate d) {
        return d == null ? null : AES_256_Data.encrypt(d.toString());
    }

    @Override
    public LocalDate convertToEntityAttribute(String db) {
        if (db == null || db.isBlank()) return null;
        String s = AES_256_Data.decrypt(db).trim();
        return LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s); // "2006-01-31" (bỏ phần giờ nếu có)
    }
}
