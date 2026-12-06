package com.example.QLPT.security_ATBM.AES_256_Data;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Locale;

/**
 * MÃ HÓA EMAIL bằng AES-256-GCM "cố định": cùng email => cùng bản mã.
 * Nhờ vậy DB không còn email chữ thường mà findByEmail / so sánh email trong truy vấn / unique index vẫn chạy
 * (Hibernate tự mã hóa luôn tham số khi so sánh với cột này). Email được chuẩn hóa: bỏ khoảng trắng, chữ thường.
 * Data cũ còn chữ thường: MaHoaDuLieuCu tự mã hóa khi khởi động.
 */
@Converter
public class AES_256_Email implements AttributeConverter<String, String> {

    public static String chuanHoa(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public String convertToDatabaseColumn(String email) {
        if (email == null || AES_256_Data.isEncrypted(email)) return email;
        return AES_256_Data.encryptDeterministic(chuanHoa(email));
    }

    @Override
    public String convertToEntityAttribute(String db) {
        return db == null ? null : AES_256_Data.decrypt(db);
    }
}
