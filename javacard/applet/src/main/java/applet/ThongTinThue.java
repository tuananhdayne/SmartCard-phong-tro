package applet;

import javacard.framework.*;
import javacard.security.*;
import javacardx.crypto.*;

/**
 * THÔNG TIN NGƯỜI THUÊ: "hoTen|ngaySinh|ngayDK|hanSD|phong" + ảnh chân dung (≤ 3KB).
 *
 * MÃ HÓA  : AES-128-CBC, khóa SINH NGẪU NHIÊN TRÊN CHIP (mỗi thẻ 1 khóa, không có lệnh nào xuất ra),
 *           IV ngẫu nhiên mới mỗi lần ghi => cùng nội dung ghi 2 lần cũng ra bản mã khác nhau.
 *           Ảnh đọc/ghi theo từng đoạn: CBC giải mã được từ giữa vì IV của khối i chính là bản mã khối i-1.
 * KHÔNG SỬA ĐƯỢC:
 *   - Ghi chỉ trong phiên Admin, mở bằng lệnh có chữ ký RSA của server (khóa riêng thẻ + nonce 1 lần).
 *     Người thuê, đầu đọc, bridge... đều không có khóa => không ghi được.
 *   - Chip lưu SHA-256 của thông tin lúc ghi; mỗi lần đọc giải mã xong phải khớp hash,
 *     dữ liệu bị thay đổi trong bộ nhớ => chip báo lỗi 6581 thay vì trả dữ liệu sai.
 *   - Server lưu hash ảnh đã ghi, đối chiếu mỗi lần đọc chip.
 * ĐỌC     : cần PIN.
 */
public class ThongTinThue extends ChucNang {
    private final Cipher aesCipher;
    private final AESKey aesKey;
    private final MessageDigest sha256;
    private final MaPin maPin;

    private final byte[] userInfo;
    private short userInfoLen;
    private final byte[] infoIv;
    private final byte[] infoHash;

    private final byte[] userImage;
    private short userImageLen;
    private final byte[] imgIv;

    private final byte[] ivBuf;     // RAM: IV dùng cho 1 lần init
    private final byte[] hashBuf;   // RAM: hash tính lại khi đọc

    public ThongTinThue(BaoMat baoMat, MaPin maPin) {
        super(baoMat);
        this.maPin = maPin;
        userInfo = new byte[Config.INFO_MAX_SIZE];
        userImage = new byte[Config.IMG_MAX_SIZE];
        infoIv = new byte[16];
        imgIv = new byte[16];
        infoHash = new byte[Config.HASH_LEN];
        ivBuf = JCSystem.makeTransientByteArray((short) 16, JCSystem.CLEAR_ON_DESELECT);
        hashBuf = JCSystem.makeTransientByteArray(Config.HASH_LEN, JCSystem.CLEAR_ON_DESELECT);

        // Khóa AES riêng của thẻ: sinh ngẫu nhiên ngay trên chip, xóa bản tạm trong RAM
        baoMat.rng().generateData(ivBuf, (short) 0, (short) 16);
        aesKey = (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES, KeyBuilder.LENGTH_AES_128, false);
        aesKey.setKey(ivBuf, (short) 0);
        Util.arrayFillNonAtomic(ivBuf, (short) 0, (short) 16, (byte) 0);

        aesCipher = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_CBC_NOPAD, false);
        sha256 = MessageDigest.getInstance(MessageDigest.ALG_SHA_256, false);
    }

    public boolean xuLy(APDU apdu, byte ins) {
        switch (ins) {
            case Config.INS_UPDATE_INFO:
                baoMat.requireAdmin();
                updateInfo(apdu, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_UPDATE_IMG:
                baoMat.requireAdmin();
                updateImage(apdu, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_GET_INFO:
                maPin.requireValidated();
                getInfo(apdu);
                return true;
            case Config.INS_GET_IMG:
                maPin.requireValidated();
                getImage(apdu);
                return true;
            default:
                return false;
        }
    }

    // ============================ THÔNG TIN ============================
    private void updateInfo(APDU apdu, short len) {
        if (len == 0 || (len % 16) != 0 || len > Config.INFO_MAX_SIZE) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        byte[] buf = apdu.getBuffer();
        baoMat.rng().generateData(ivBuf, (short) 0, (short) 16);

        JCSystem.beginTransaction();
        Util.arrayCopy(ivBuf, (short) 0, infoIv, (short) 0, (short) 16);
        sha256.reset();
        sha256.doFinal(buf, ISO7816.OFFSET_CDATA, len, infoHash, (short) 0);
        aesCipher.init(aesKey, Cipher.MODE_ENCRYPT, infoIv, (short) 0, (short) 16);
        userInfoLen = aesCipher.doFinal(buf, ISO7816.OFFSET_CDATA, len, userInfo, (short) 0);
        JCSystem.commitTransaction();
    }

    private void getInfo(APDU apdu) {
        if (userInfoLen == 0) ISOException.throwIt(ISO7816.SW_RECORD_NOT_FOUND);
        byte[] buf = apdu.getBuffer();
        aesCipher.init(aesKey, Cipher.MODE_DECRYPT, infoIv, (short) 0, (short) 16);
        short decLen = aesCipher.doFinal(userInfo, (short) 0, userInfoLen, buf, (short) 0);

        // Toàn vẹn: dữ liệu giải mã phải khớp hash đã lưu lúc ghi
        sha256.reset();
        sha256.doFinal(buf, (short) 0, decLen, hashBuf, (short) 0);
        if (Util.arrayCompare(hashBuf, (short) 0, infoHash, (short) 0, Config.HASH_LEN) != 0) {
            Util.arrayFillNonAtomic(buf, (short) 0, decLen, (byte) 0);
            ISOException.throwIt(Config.SW_DATA_CORRUPTED);
        }
        apdu.setOutgoingAndSend((short) 0, decLen);
    }

    // ============================ ẢNH ============================
    /** IV cho khối bắt đầu tại offset: offset 0 => IV ngẫu nhiên đã lưu; còn lại => bản mã 16 byte ngay trước. */
    private void loadIv(short offset) {
        if (offset == 0) Util.arrayCopyNonAtomic(imgIv, (short) 0, ivBuf, (short) 0, (short) 16);
        else Util.arrayCopyNonAtomic(userImage, (short) (offset - 16), ivBuf, (short) 0, (short) 16);
    }

    private void updateImage(APDU apdu, short len) {
        byte[] buf = apdu.getBuffer();
        short offset = Util.makeShort(buf[ISO7816.OFFSET_P1], buf[ISO7816.OFFSET_P2]);
        if (len == 0 || (len % 16) != 0 || offset < 0 || (offset % 16) != 0 || (short) (offset + len) > Config.IMG_MAX_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        // Ghi tuần tự (chuỗi CBC): đoạn mới phải nối tiếp ngay sau dữ liệu đã có
        if (offset != 0 && offset != userImageLen) ISOException.throwIt(ISO7816.SW_WRONG_P1P2);

        if (offset == 0) baoMat.rng().generateData(ivBuf, (short) 0, (short) 16);
        else loadIv(offset);

        JCSystem.beginTransaction();
        if (offset == 0) {
            Util.arrayCopy(ivBuf, (short) 0, imgIv, (short) 0, (short) 16);
            userImageLen = 0;
        }
        aesCipher.init(aesKey, Cipher.MODE_ENCRYPT, ivBuf, (short) 0, (short) 16);
        aesCipher.doFinal(buf, ISO7816.OFFSET_CDATA, len, userImage, offset);
        userImageLen = (short) (offset + len);
        JCSystem.commitTransaction();
    }

    private void getImage(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short getOff = Util.makeShort(buf[ISO7816.OFFSET_P1], buf[ISO7816.OFFSET_P2]);
        if (getOff < 0 || getOff >= userImageLen || (getOff % 16) != 0) ISOException.throwIt(ISO7816.SW_WRONG_P1P2);

        short le = apdu.setOutgoing();
        if (le == 0 || le > (short) 240) le = (short) 240;
        if ((short) (getOff + le) > userImageLen) le = (short) (userImageLen - getOff);
        if ((le % 16) != 0) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);

        loadIv(getOff);
        aesCipher.init(aesKey, Cipher.MODE_DECRYPT, ivBuf, (short) 0, (short) 16);
        short decLen = aesCipher.doFinal(userImage, getOff, le, buf, (short) 0);
        apdu.setOutgoingLength(decLen);
        apdu.sendBytes((short) 0, decLen);
    }
}
