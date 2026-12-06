package applet;

import javacard.framework.*;
import javacard.security.*;

/**
 * RA VÀO CỔNG / MỞ TỦ BƯU KIỆN / MƯỢN – TRẢ VẬT DỤNG.
 * Challenge–response: server phát challenge ngẫu nhiên, thẻ ký bằng private key RIÊNG của thẻ
 * (SHA256withRSA), server kiểm bằng public key đã lưu lúc cấp thẻ.
 * PIN được kiểm NGAY TRÊN CHIP: chưa nhập PIN đúng thì thẻ không ký, mỗi lần nhập PIN chỉ ký 1 lần.
 */
public class RaVaoRSA extends ChucNang {

    private static final short MIN_CHALLENGE = 16;
    private static final short MAX_CHALLENGE = 64;

    private final MaPin maPin;

    public RaVaoRSA(BaoMat baoMat, MaPin maPin) {
        super(baoMat);
        this.maPin = maPin;
    }

    public boolean xuLy(APDU apdu, byte ins) {
        switch (ins) {
            case Config.INS_AUTH_DOOR:
                authDoor(apdu, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_GET_PUB_MOD: {
                byte[] buf = apdu.getBuffer();
                apdu.setOutgoingAndSend((short) 0, baoMat.cardPublicKey().getModulus(buf, (short) 0));
                return true;
            }
            case Config.INS_GET_PUB_EXP: {
                byte[] buf = apdu.getBuffer();
                apdu.setOutgoingAndSend((short) 0, baoMat.cardPublicKey().getExponent(buf, (short) 0));
                return true;
            }
            default:
                return false;
        }
    }

    private void authDoor(APDU apdu, short len) {
        baoMat.requirePersonalized();       // Thẻ trắng (chưa cấp) không mở được cửa
        maPin.requireValidated();
        if (len < MIN_CHALLENGE || len > MAX_CHALLENGE) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        byte[] buf = apdu.getBuffer();
        short sigLen = baoMat.signWithCard(buf, ISO7816.OFFSET_CDATA, len, buf, (short) 0);
        maPin.consume();
        apdu.setOutgoingAndSend((short) 0, sigLen);
    }
}
