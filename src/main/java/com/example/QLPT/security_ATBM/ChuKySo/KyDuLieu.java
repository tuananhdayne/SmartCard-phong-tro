package com.example.QLPT.security_ATBM.ChuKySo;

import com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * CHỮ KÝ SỐ DỮ LIỆU (RSA-2048, SHA256withRSA) – chống sửa thẳng trong database.
 *
 * - Server có 1 cặp khóa RSA riêng cho việc ký dữ liệu, KHÔNG nằm trong database:
 *     keys/ky_du_lieu_private.enc  = khóa bí mật PKCS#8, mã hóa AES-256-GCM (khóa AES trong application.properties)
 *     keys/ky_du_lieu_public.pem   = khóa công khai X.509 (Base64) để kiểm
 *   Lần đầu chạy chưa có thì tự sinh.
 * - Mỗi dòng (User, thẻ, khóa thẻ, hồ sơ, người ở ghép, tài khoản ngân hàng) có cột chu_ky = chữ ký trên các
 *   trường quan trọng (giá trị thật sau giải mã). Ai sửa thẳng trong DB (đổi mật khẩu băm, đổi vai trò, đổi
 *   public key thẻ…) mà không có khóa bí mật => không ký lại được => server phát hiện khi đọc và chặn.
 */
@Component
public class KyDuLieu {

    private static final String THUAT_TOAN = "SHA256withRSA";
    private static final char NGAN = '\u001f'; // ký tự phân cách (không xuất hiện trong dữ liệu thường)

    private static PrivateKey khoaBiMat;
    private static PublicKey khoaCongKhai;
    private static volatile boolean daKyLanDau;                 // false: dòng cũ chưa có chữ ký thì chưa coi là bị sửa
    private static final ThreadLocal<Boolean> DANG_QUET = ThreadLocal.withInitial(() -> false);

    private final Path thuMuc;

    /** Tiêm AES_256_Data để chắc khóa AES đã nạp trước khi giải mã khóa bí mật. */
    public KyDuLieu(AES_256_Data aes, @Value("${app.security.data-sign-dir:keys}") String dir) throws Exception {
        thuMuc = Path.of(dir).toAbsolutePath();
        Files.createDirectories(thuMuc);
        Path fPriv = thuMuc.resolve("ky_du_lieu_private.enc");
        Path fPub = thuMuc.resolve("ky_du_lieu_public.pem");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        if (Files.exists(fPriv) && Files.exists(fPub)) {
            String pkcs8 = AES_256_Data.decrypt(Files.readString(fPriv).trim());
            khoaBiMat = kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pkcs8)));
            khoaCongKhai = kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(Files.readString(fPub).trim())));
        } else {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            KeyPair kp = g.generateKeyPair();
            khoaBiMat = kp.getPrivate();
            khoaCongKhai = kp.getPublic();
            Files.writeString(fPriv, AES_256_Data.encrypt(Base64.getEncoder().encodeToString(khoaBiMat.getEncoded())));
            Files.writeString(fPub, Base64.getEncoder().encodeToString(khoaCongKhai.getEncoded()));
            System.out.println("[CHỮ KÝ SỐ] Đã sinh cặp khóa RSA-2048 ký dữ liệu tại " + thuMuc);
        }
        daKyLanDau = Files.exists(fileDanhDau());
    }

    Path fileDanhDau() {
        return thuMuc.resolve("da_ky_du_lieu_cu.txt");
    }

    void danhDauDaKy() throws java.io.IOException {
        Files.writeString(fileDanhDau(), "Đã ký toàn bộ dữ liệu cũ lúc " + java.time.LocalDateTime.now()
                + ". Từ giờ dòng nào thiếu / sai chữ ký = bị sửa ngoài server.");
        daKyLanDau = true;
    }

    // ===================== DÙNG CHUNG =====================

    public static boolean sanSang() {
        return khoaBiMat != null;
    }

    static boolean daKyLanDau() {
        return daKyLanDau;
    }

    static boolean dangQuet() {
        return DANG_QUET.get();
    }

    static void datDangQuet(boolean v) {
        DANG_QUET.set(v);
    }

    /** Ghép các trường thành 1 chuỗi để ký (null => rỗng đánh dấu riêng). */
    public static String noi(Object... phan) {
        StringBuilder sb = new StringBuilder();
        for (Object p : phan) sb.append(p == null ? "∅" : String.valueOf(p)).append(NGAN);
        return sb.toString();
    }

    private static byte[] duLieu(CoChuKy e) {
        return (e.getClass().getSimpleName() + NGAN + e.noiDungKy()).getBytes(StandardCharsets.UTF_8);
    }

    public static String ky(CoChuKy e) {
        try {
            Signature s = Signature.getInstance(THUAT_TOAN);
            s.initSign(khoaBiMat);
            s.update(duLieu(e));
            return Base64.getEncoder().encodeToString(s.sign());
        } catch (Exception ex) {
            throw new IllegalStateException("Lỗi ký số dữ liệu", ex);
        }
    }

    /** Chữ ký khớp nội dung? Dòng cũ chưa ký (trước lần ký đầu tiên) được coi là hợp lệ. */
    public static boolean hopLe(CoChuKy e) {
        String ck = e.getChuKy();
        if (ck == null || ck.isBlank()) return !daKyLanDau;
        try {
            Signature s = Signature.getInstance(THUAT_TOAN);
            s.initVerify(khoaCongKhai);
            s.update(duLieu(e));
            return s.verify(Base64.getDecoder().decode(ck));
        } catch (Exception ex) {
            return false;
        }
    }
}
