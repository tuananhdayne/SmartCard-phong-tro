package applet;

import javacard.framework.*;

/**
 * VÍ TRÊN THẺ: NẠP TIỀN / THANH TOÁN.
 *  SỐ DƯ NẰM TRONG CHIP (EEPROM), chỉ chính chip cộng/trừ – server không sửa được số dư.
 *  - Nạp (CREDIT) : PIN đúng (kiểm TRÊN CHIP) + chữ ký server (khóa riêng thẻ) trên nonce mới của chip.
 *  - Trừ (DEBIT)  : PIN đúng (kiểm TRÊN CHIP) + chữ ký server. Server chỉ ký khi người thuê nhập đúng OTP (lớp 2).
 *  - Mỗi lần nhập PIN chỉ dùng cho ĐÚNG 1 giao dịch; chặn vượt số dư tối đa / không đủ tiền ngay trên chip.
 *  - Biên lai     : thẻ ký SHA256withRSA( nonce || INS || amount || balance || txCounter ) bằng private key thẻ
 *                   => server biết chắc số dư do chính chip này báo, không bị sửa trên đường truyền.
 *  - txCounter    : bộ đếm giao dịch chỉ tăng, giúp server phát hiện giao dịch bị mất / chèn.
 * Payload lệnh = amount(2) || chữ ký server(128). Response = balance(2) || txCounter(2) || chữ ký thẻ(128).
 */
public class ThanhToan extends ChucNang {

    private short balance;
    private short txCounter;
    /** Vùng dữ liệu offline do server ghi: cờ ủy quyền(1) || số tủ || hóa đơn chờ trả (chip tự kiểm bit thanh toán). */
    private final byte[] offline;
    private short offlineLen;
    private final MaPin maPin;
    private final byte[] receipt;

    public ThanhToan(BaoMat baoMat, MaPin maPin) {
        super(baoMat);
        this.maPin = maPin;
        receipt = JCSystem.makeTransientByteArray((short) 7, JCSystem.CLEAR_ON_DESELECT);
        offline = new byte[Config.OFFLINE_MAX];
    }

    public boolean xuLy(APDU apdu, byte ins) {
        switch (ins) {
            case Config.INS_CREDIT:
                // NẠP không cần PIN: chỉ cộng tiền, và lệnh bắt buộc có chữ ký RSA của server + nonce dùng 1 lần
                // (server chỉ ký sau khi người thuê xác nhận OTP). TRỪ tiền vẫn bắt buộc PIN.
                credit(apdu, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_PAY_OFFLINE:
                maPin.requireValidated(); // Kiểm PIN trước để không đốt nonce vô ích
                debit(apdu, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_SET_OFFLINE: {
                byte[] buf = apdu.getBuffer();
                short n = baoMat.verifyServerCommand(buf, ISO7816.OFFSET_CDATA, apdu.setIncomingAndReceive(), ins);
                if (n > Config.OFFLINE_MAX) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
                JCSystem.beginTransaction();
                Util.arrayCopy(buf, ISO7816.OFFSET_CDATA, offline, (short) 0, n);
                offlineLen = n;
                JCSystem.commitTransaction();
                return true;
            }
            case Config.INS_GET_OFFLINE: {
                maPin.requireValidated();
                byte[] buf = apdu.getBuffer();
                Util.arrayCopyNonAtomic(offline, (short) 0, buf, (short) 0, offlineLen);
                apdu.setOutgoingAndSend((short) 0, offlineLen);
                return true;
            }
            case Config.INS_PAY_PIN:
                maPin.requireValidated();
                payPin(apdu, apdu.setIncomingAndReceive());
                return true;
            case Config.INS_GET_BALANCE: {
                maPin.requireValidated();
                byte[] buf = apdu.getBuffer();
                Util.setShort(buf, (short) 0, balance);
                apdu.setOutgoingAndSend((short) 0, (short) 2);
                return true;
            }
            default:
                return false;
        }
    }

    private short readAmount(byte[] buf, short len, byte ins) {
        short payloadLen = baoMat.verifyServerCommand(buf, ISO7816.OFFSET_CDATA, len, ins);
        if (payloadLen != 2) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        short amount = Util.getShort(buf, ISO7816.OFFSET_CDATA);
        if (amount <= 0 || amount > Config.MAX_BALANCE) ISOException.throwIt(ISO7816.SW_DATA_INVALID);
        return amount;
    }

    private void credit(APDU apdu, short len) {
        byte[] buf = apdu.getBuffer();
        short amount = readAmount(buf, len, Config.INS_CREDIT);
        if (amount > (short) (Config.MAX_BALANCE - balance)) ISOException.throwIt(ISO7816.SW_FILE_FULL);

        JCSystem.beginTransaction();
        balance = (short) (balance + amount);
        txCounter++;
        JCSystem.commitTransaction();
        sendReceipt(apdu, Config.INS_CREDIT, amount);
    }

    private void debit(APDU apdu, short len) {
        byte[] buf = apdu.getBuffer();
        short amount = readAmount(buf, len, Config.INS_PAY_OFFLINE);
        if (balance < amount) ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);

        JCSystem.beginTransaction();
        balance = (short) (balance - amount);
        txCounter++;
        JCSystem.commitTransaction();
        maPin.consume();
        sendReceipt(apdu, Config.INS_PAY_OFFLINE, amount);
    }

    /**
     * TRẢ BẰNG PIN KHI OFFLINE: data = amount(2). Chỉ chạy khi server đã bật cờ "không OTP" vào chip.
     * Response = balance(2) || txCounter(2) || nonce chip(16) || chữ ký thẻ(128) – server kiểm khi có mạng lại.
     */
    private void payPin(APDU apdu, short len) {
        baoMat.requirePersonalized(); // thẻ bị khóa / còn trắng => từ chối
        if (offlineLen < 1 || (offline[0] & Config.OFFLINE_FLAG_PAY_PIN) == 0) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED); // người thuê bật OTP => phải có server
        }
        if (len != 2) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        byte[] buf = apdu.getBuffer();
        short amount = Util.getShort(buf, ISO7816.OFFSET_CDATA);
        if (amount <= 0 || amount > Config.MAX_BALANCE) ISOException.throwIt(ISO7816.SW_DATA_INVALID);
        if (balance < amount) ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);

        JCSystem.beginTransaction();
        balance = (short) (balance - amount);
        txCounter++;
        JCSystem.commitTransaction();
        maPin.consume();

        receipt[0] = Config.INS_PAY_PIN;
        Util.setShort(receipt, (short) 1, amount);
        Util.setShort(receipt, (short) 3, balance);
        Util.setShort(receipt, (short) 5, txCounter);
        Util.setShort(buf, (short) 0, balance);
        Util.setShort(buf, (short) 2, txCounter);
        baoMat.taoNonceOffline(buf, (short) 4);
        short sigLen = baoMat.signReceipt(receipt, (short) 0, (short) 7, buf, (short) (4 + Config.NONCE_LEN));
        apdu.setOutgoingAndSend((short) 0, (short) (4 + Config.NONCE_LEN + sigLen));
    }

    private void sendReceipt(APDU apdu, byte ins, short amount) {
        byte[] buf = apdu.getBuffer();
        receipt[0] = ins;
        Util.setShort(receipt, (short) 1, amount);
        Util.setShort(receipt, (short) 3, balance);
        Util.setShort(receipt, (short) 5, txCounter);

        Util.setShort(buf, (short) 0, balance);
        Util.setShort(buf, (short) 2, txCounter);
        short sigLen = baoMat.signReceipt(receipt, (short) 0, (short) 7, buf, (short) 4);
        apdu.setOutgoingAndSend((short) 0, (short) (4 + sigLen));
    }

    public short txCounter() { return txCounter; }
}
