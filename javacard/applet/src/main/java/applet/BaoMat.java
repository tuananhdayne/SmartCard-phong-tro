package applet;

import javacard.framework.*;
import javacard.security.*;

/**
 * KÊNH BẢO MẬT CỦA THẺ.
 *
 * Khóa:
 *  - Cặp khóa RSA-1024 của THẺ (sinh trên chip lúc cài). Private key không bao giờ rời chip,
 *    public key được server lưu lúc cấp thẻ => thẻ ký challenge ra vào + ký biên lai ví.
 *  - Public key RSA-1024 của SERVER, RIÊNG cho thẻ này (server giữ private key tương ứng).
 *    Nạp đúng 1 lần khi thẻ còn trắng; sau đó mọi lệnh quản trị/nạp/trừ tiền phải có chữ ký server.
 *
 * Lệnh có chữ ký server (chống giả mạo + chống phát lại):
 *   1. Đầu đọc xin nonce: INS_GET_CHALLENGE -> 16 byte ngẫu nhiên (lưu RAM, xóa khi rút thẻ).
 *   2. Server ký: SHA256withRSA( nonce || INS || payload ) bằng private key RIÊNG của thẻ.
 *   3. Gửi APDU: data = payload || chữ ký(128).
 *   4. Thẻ kiểm chữ ký bằng public key server; nonce bị HỦY ngay sau lần kiểm (đúng hay sai)
 *      => lệnh cũ không dùng lại được, lệnh của thẻ A không chạy được trên thẻ B (khác khóa).
 */
public class BaoMat extends ChucNang {

    private byte state;

    private final KeyPair cardKeys;
    private final RSAPublicKey serverKey;
    private final Signature cardSigner;
    private final Signature serverVerifier;
    private final RandomData rng;

    private final byte[] nonce;      // nonce đang chờ dùng
    private final byte[] lastNonce;  // nonce của lệnh vừa xác thực (để thẻ ký biên lai)
    private final byte[] scratch;    // 1 byte INS
    private final boolean[] flags;   // [0] nonce còn hiệu lực, [1] phiên Admin

    public BaoMat() {
        super(null);
        state = Config.STATE_BLANK;

        cardKeys = new KeyPair(KeyPair.ALG_RSA, KeyBuilder.LENGTH_RSA_1024);
        cardKeys.genKeyPair();
        serverKey = (RSAPublicKey) KeyBuilder.buildKey(KeyBuilder.TYPE_RSA_PUBLIC, KeyBuilder.LENGTH_RSA_1024, false);

        cardSigner = Signature.getInstance(Signature.ALG_RSA_SHA_256_PKCS1, false);
        serverVerifier = Signature.getInstance(Signature.ALG_RSA_SHA_256_PKCS1, false);
        rng = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);

        nonce = JCSystem.makeTransientByteArray(Config.NONCE_LEN, JCSystem.CLEAR_ON_DESELECT);
        lastNonce = JCSystem.makeTransientByteArray(Config.NONCE_LEN, JCSystem.CLEAR_ON_DESELECT);
        scratch = JCSystem.makeTransientByteArray((short) 1, JCSystem.CLEAR_ON_DESELECT);
        flags = JCSystem.makeTransientBooleanArray((short) 2, JCSystem.CLEAR_ON_DESELECT);
    }

    public boolean xuLy(APDU apdu, byte ins) {
        switch (ins) {
            case Config.INS_GET_CHALLENGE:
                getChallenge(apdu);
                return true;
            case Config.INS_SET_SERVER_KEY:
                setServerKey(apdu, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_LOCK_CARD: {
                // Server khóa thẻ: ghi trạng thái KHÓA vào bộ nhớ bền của chip
                byte[] buf = apdu.getBuffer();
                short len = apdu.setIncomingAndReceive();
                short payload = verifyServerCommand(buf, ISO7816.OFFSET_CDATA, len, ins);
                if (payload != 0) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
                state = Config.STATE_LOCKED;
                flags[1] = false;
                return true;
            }
            case Config.INS_ADMIN_AUTH: {
                byte[] buf = apdu.getBuffer();
                short len = apdu.setIncomingAndReceive();
                short payload = verifyServerCommand(buf, ISO7816.OFFSET_CDATA, len, ins);
                if (payload != 0) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
                flags[1] = true;
                return true;
            }
            default:
                return false;
        }
    }

    public void khiRutThe() {
        flags[0] = false;
        flags[1] = false;
    }

    // ============================ NONCE ============================
    private void getChallenge(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        rng.generateData(nonce, (short) 0, Config.NONCE_LEN);
        flags[0] = true;
        Util.arrayCopyNonAtomic(nonce, (short) 0, buf, (short) 0, Config.NONCE_LEN);
        apdu.setOutgoingAndSend((short) 0, Config.NONCE_LEN);
    }

    // ============================ CÁ NHÂN HÓA ============================
    /** data = modulus(128) || exponent(1..4). Chỉ chạy được 1 lần khi thẻ còn trắng. */
    private void setServerKey(APDU apdu, short len) {
        if (state != Config.STATE_BLANK) ISOException.throwIt(Config.SW_WRONG_STATE);
        if (len <= Config.RSA_LEN || len > (short) (Config.RSA_LEN + 4)) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        byte[] buf = apdu.getBuffer();
        if (buf[ISO7816.OFFSET_CDATA] == 0) ISOException.throwIt(ISO7816.SW_DATA_INVALID); // modulus phải đủ 1024 bit

        JCSystem.beginTransaction();
        serverKey.setModulus(buf, ISO7816.OFFSET_CDATA, Config.RSA_LEN);
        serverKey.setExponent(buf, (short) (ISO7816.OFFSET_CDATA + Config.RSA_LEN), (short) (len - Config.RSA_LEN));
        state = Config.STATE_PERSONALIZED;
        JCSystem.commitTransaction();
    }

    // ============================ KIỂM LỆNH SERVER ============================
    /**
     * Kiểm chữ ký server cho lệnh [ins]. data = payload || sig(128).
     * @return độ dài payload (nằm ngay tại off). Nonce luôn bị hủy sau khi gọi.
     */
    public short verifyServerCommand(byte[] buf, short off, short len, byte ins) {
        // Thẻ đang khóa chỉ nhận lệnh mở khóa (hoặc khóa lại) của server – nạp/trừ tiền, ghi dữ liệu… đều bị chặn
        if (state == Config.STATE_LOCKED) {
            if (ins != Config.INS_UNBLOCK_PIN && ins != Config.INS_LOCK_CARD) ISOException.throwIt(Config.SW_CARD_LOCKED);
        } else {
            requirePersonalized();
        }
        if (!flags[0]) ISOException.throwIt(Config.SW_NO_CHALLENGE);
        flags[0] = false; // Dùng 1 lần, kể cả khi sai
        if (len < Config.RSA_LEN) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        short payloadLen = (short) (len - Config.RSA_LEN);

        scratch[0] = ins;
        serverVerifier.init(serverKey, Signature.MODE_VERIFY);
        serverVerifier.update(nonce, (short) 0, Config.NONCE_LEN);
        serverVerifier.update(scratch, (short) 0, (short) 1);
        boolean ok = serverVerifier.verify(buf, off, payloadLen, buf, (short) (off + payloadLen), Config.RSA_LEN);

        Util.arrayCopyNonAtomic(nonce, (short) 0, lastNonce, (short) 0, Config.NONCE_LEN);
        Util.arrayFillNonAtomic(nonce, (short) 0, Config.NONCE_LEN, (byte) 0);
        if (!ok) {
            Util.arrayFillNonAtomic(lastNonce, (short) 0, Config.NONCE_LEN, (byte) 0);
            ISOException.throwIt(Config.SW_BAD_SIGNATURE);
        }
        return payloadLen;
    }

    // ============================ KÝ BẰNG KHÓA THẺ ============================
    /** Ký dữ liệu bất kỳ (challenge cửa). */
    public short signWithCard(byte[] in, short inOff, short inLen, byte[] out, short outOff) {
        cardSigner.init(cardKeys.getPrivate(), Signature.MODE_SIGN);
        return cardSigner.sign(in, inOff, inLen, out, outOff);
    }

    /** Giao dịch OFFLINE (không có lệnh server): chip tự sinh nonce làm "nonce lệnh" để ký biên lai, trả nonce ra ngoài. */
    public void taoNonceOffline(byte[] out, short off) {
        rng.generateData(lastNonce, (short) 0, Config.NONCE_LEN);
        Util.arrayCopyNonAtomic(lastNonce, (short) 0, out, off, Config.NONCE_LEN);
    }

    /** Ký biên lai: SHA256withRSA( nonce lệnh vừa dùng || data ). */
    public short signReceipt(byte[] in, short inOff, short inLen, byte[] out, short outOff) {
        cardSigner.init(cardKeys.getPrivate(), Signature.MODE_SIGN);
        cardSigner.update(lastNonce, (short) 0, Config.NONCE_LEN);
        return cardSigner.sign(in, inOff, inLen, out, outOff);
    }

    // ============================ TIỆN ÍCH ============================
    public RSAPublicKey cardPublicKey() { return (RSAPublicKey) cardKeys.getPublic(); }
    public RandomData rng() { return rng; }
    public byte state() { return state; }

    /** Server mở khóa (sau khi đã kiểm chữ ký lệnh): thẻ về trạng thái dùng bình thường. */
    public void moKhoa() {
        if (state == Config.STATE_LOCKED) state = Config.STATE_PERSONALIZED;
    }

    /** Thẻ đang khóa => từ chối mọi thao tác của người dùng. */
    public void requireNotLocked() {
        if (state == Config.STATE_LOCKED) ISOException.throwIt(Config.SW_CARD_LOCKED);
    }

    public void requirePersonalized() {
        requireNotLocked();
        if (state != Config.STATE_PERSONALIZED) ISOException.throwIt(Config.SW_WRONG_STATE);
    }

    public void requireAdmin() {
        requirePersonalized();
        if (!flags[1]) ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
    }
}
