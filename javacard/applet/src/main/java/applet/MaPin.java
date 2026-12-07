package applet;

import javacard.framework.*;
import javacard.security.*;

/**
 * XÁC THỰC PIN.
 *  - PIN lưu dạng SHA-256 trong OwnerPIN (bộ đếm sai nằm trong chip, trừ TRƯỚC khi so sánh => rút thẻ giữa chừng không né được).
 *  - Sai 5 lần => khóa cứng (0x6983), chỉ server (lệnh có chữ ký) mới mở khóa / đặt lại được.
 *  - PIN mặc định lúc sản xuất chỉ là "PIN vận chuyển": khi CẤP THẺ server sinh PIN NGẪU NHIÊN riêng cho thẻ
 *    và gửi xuống bằng lệnh RESET_PIN có chữ ký (PIN mới nằm trong phần dữ liệu được ký). Server không lưu PIN.
 *  - Trạng thái "đã nhập PIN" tự xóa khi rút thẻ, và bị xóa sau mỗi thao tác nhạy cảm (ký cửa, thanh toán).
 */
public class MaPin extends ChucNang {
    private final OwnerPIN pin;
    private final MessageDigest sha256;
    private final byte[] ramBuffer;

    public MaPin(BaoMat baoMat, byte[] defaultPin, short defOffset, short defLen) {
        super(baoMat);
        ramBuffer = JCSystem.makeTransientByteArray(Config.HASH_LEN, JCSystem.CLEAR_ON_DESELECT);
        pin = new OwnerPIN(Config.PIN_MAX_TRIES, Config.HASH_LEN);
        sha256 = MessageDigest.getInstance(MessageDigest.ALG_SHA_256, false);

        // PIN vận chuyển (chỉ dùng tới lúc cấp thẻ, sau đó server thay bằng PIN ngẫu nhiên)
        sha256.doFinal(defaultPin, defOffset, defLen, ramBuffer, (short) 0);
        pin.update(ramBuffer, (short) 0, Config.HASH_LEN);
    }

    public boolean xuLy(APDU apdu, byte ins) {
        byte[] buf = apdu.getBuffer();
        switch (ins) {
            case Config.INS_VERIFY_PIN:
                verify(buf, ISO7816.OFFSET_CDATA, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_CHANGE_PIN:
                change(buf, ISO7816.OFFSET_CDATA, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_GET_TRIES:
                buf[0] = pin.getTriesRemaining();
                apdu.setOutgoingAndSend((short) 0, (short) 1);
                return true;
            case Config.INS_UNBLOCK_PIN: {
                short len = apdu.setIncomingAndReceive();
                baoMat.verifyServerCommand(buf, ISO7816.OFFSET_CDATA, len, ins);
                JCSystem.beginTransaction();
                pin.resetAndUnblock();
                baoMat.moKhoa(); // mở khóa của admin: gỡ cả khóa PIN lẫn khóa thẻ
                JCSystem.commitTransaction();
                return true;
            }
            case Config.INS_RESET_PIN: {
                // data = PIN mới (4-8 chữ số, server sinh ngẫu nhiên) || chữ ký server trên nonce||INS||PIN mới
                short len = apdu.setIncomingAndReceive();
                short n = baoMat.verifyServerCommand(buf, ISO7816.OFFSET_CDATA, len, ins);
                if (n < Config.PIN_MIN_LEN || n > Config.PIN_MAX_LEN) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
                for (short i = 0; i < n; i++) {
                    byte b = buf[(short) (ISO7816.OFFSET_CDATA + i)];
                    if (b < '0' || b > '9') ISOException.throwIt(Config.SW_WRONG_DATA);
                }
                sha256.reset();
                sha256.doFinal(buf, ISO7816.OFFSET_CDATA, n, ramBuffer, (short) 0);
                JCSystem.beginTransaction();
                pin.update(ramBuffer, (short) 0, Config.HASH_LEN);
                pin.resetAndUnblock();
                JCSystem.commitTransaction();
                return true;
            }
            default:
                return false;
        }
    }

    public void khiRutThe() {
        pin.reset();
    }

    private void verify(byte[] in, short off, short len) {
        baoMat.requireNotLocked(); // thẻ bị khóa trong chip: không nhận PIN (không trừ lượt)
        if (pin.getTriesRemaining() == (byte) 0) ISOException.throwIt(Config.SW_PIN_BLOCKED);
        if (len < Config.PIN_MIN_LEN || len > Config.PIN_MAX_LEN) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        requireDigits(in, off, len); // PIN không phải số => từ chối TRƯỚC khi so, không mất lượt thử
        sha256.reset();
        sha256.doFinal(in, off, len, ramBuffer, (short) 0);
        if (!pin.check(ramBuffer, (short) 0, Config.HASH_LEN)) {
            byte left = pin.getTriesRemaining();
            if (left == 0) ISOException.throwIt(Config.SW_PIN_BLOCKED);
            ISOException.throwIt((short) (0x63C0 | left)); // 63Cx: còn x lần
        }
    }

    private void change(byte[] in, short off, short len) {
        requireValidated();
        if (len < Config.PIN_MIN_LEN || len > Config.PIN_MAX_LEN) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        requireDigits(in, off, len);
        sha256.reset();
        sha256.doFinal(in, off, len, ramBuffer, (short) 0);
        pin.update(ramBuffer, (short) 0, Config.HASH_LEN);
    }

    private static void requireDigits(byte[] in, short off, short len) {
        for (short i = 0; i < len; i++) {
            byte b = in[(short) (off + i)];
            if (b < '0' || b > '9') ISOException.throwIt(Config.SW_WRONG_DATA);
        }
    }

    // ===== Dùng cho các chức năng khác =====
    public void requireValidated() {
        if (!pin.isValidated()) ISOException.throwIt(Config.SW_PIN_REQUIRED);
    }

    /** Một lần nhập PIN chỉ dùng cho 1 thao tác nhạy cảm. */
    public void consume() {
        pin.reset();
    }

    public byte triesRemaining() {
        return pin.getTriesRemaining();
    }
}
