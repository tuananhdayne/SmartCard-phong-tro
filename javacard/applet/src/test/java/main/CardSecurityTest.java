package main;

import applet.Config;
import applet.MainApplet;
import com.licel.jcardsim.smartcardio.CardSimulator;
import com.licel.jcardsim.utils.AIDUtil;
import javacard.framework.AID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử bảo mật applet trên chip giả lập jcardsim. Test này đóng vai SERVER:
 * mỗi thẻ có 1 cặp khóa server riêng, thẻ chỉ giữ public key của server.
 */
class CardSecurityTest {

    private static final byte[] PIN = "2703".getBytes(StandardCharsets.US_ASCII);

    /** 1 thẻ ảo + cặp khóa server riêng của thẻ đó. */
    static final class Card {
        final CardSimulator sim = new CardSimulator();
        final KeyPair server;
        final PublicKey cardPub;

        Card() throws Exception {
            AID aid = AIDUtil.create("F000000001");
            sim.installApplet(aid, MainApplet.class);
            sim.selectApplet(aid);
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(1024);
            server = g.generateKeyPair();
            byte[] mod = send(Config.INS_GET_PUB_MOD, null, 256).getData();
            byte[] exp = send(Config.INS_GET_PUB_EXP, null, 16).getData();
            cardPub = KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(new BigInteger(1, mod), new BigInteger(1, exp)));
        }

        ResponseAPDU send(byte ins, byte[] data, int le) {
            CommandAPDU c = data == null ? new CommandAPDU(0, ins, 0, 0, le) : new CommandAPDU(0, ins, 0, 0, data, le);
            return sim.transmitCommand(c);
        }

        int personalize() {
            RSAPublicKey pk = (RSAPublicKey) server.getPublic();
            byte[] mod = strip(pk.getModulus().toByteArray());
            byte[] exp = strip(pk.getPublicExponent().toByteArray());
            return send(Config.INS_SET_SERVER_KEY, concat(mod, exp), 0).getSW();
        }

        byte[] nonce() {
            ResponseAPDU r = send(Config.INS_GET_CHALLENGE, null, 16);
            assertEquals(0x9000, r.getSW());
            return r.getData();
        }

        byte[] signed(KeyPair signer, byte[] nonce, byte ins, byte[] payload) throws Exception {
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initSign(signer.getPrivate());
            s.update(nonce);
            s.update(ins);
            s.update(payload);
            return concat(payload, s.sign());
        }

        int verifyPin(byte[] pin) { return send(Config.INS_VERIFY_PIN, pin, 0).getSW(); }
    }

    private Card a;

    @BeforeEach
    void setUp() throws Exception {
        a = new Card();
    }

    @Test
    void personalizeOnlyOnce() {
        assertEquals(Config.STATE_BLANK, a.send(Config.INS_GET_STATUS, null, 4).getData()[0]);
        assertEquals(0x9000, a.personalize());
        assertEquals(Config.STATE_PERSONALIZED, a.send(Config.INS_GET_STATUS, null, 4).getData()[0]);
        // Kẻ gian không thể thay khóa server của thẻ đã cấp
        assertEquals(0x6A81, a.personalize());
    }

    @Test
    void blankCardRefusesDoorAndWallet() throws Exception {
        assertEquals(0x9000, a.verifyPin(PIN));
        assertEquals(0x6A81, a.send(Config.INS_AUTH_DOOR, new byte[16], 256).getSW());
        assertEquals(0x6A81, a.send(Config.INS_CREDIT, new byte[130], 256).getSW());
    }

    @Test
    void adminWriteNeedsServerSignature() throws Exception {
        a.personalize();
        byte[] info = Arrays.copyOf("Nguyen Van A|01/01/2000".getBytes(StandardCharsets.UTF_8), 32);
        assertEquals(0x6982, a.send(Config.INS_UPDATE_INFO, info, 0).getSW());

        // Không xin nonce => từ chối
        assertEquals(0x6A88, a.send(Config.INS_ADMIN_AUTH, new byte[128], 0).getSW());
        // Chữ ký rác => từ chối
        a.nonce();
        assertEquals(0x6982, a.send(Config.INS_ADMIN_AUTH, new byte[128], 0).getSW());

        byte[] n = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_ADMIN_AUTH, a.signed(a.server, n, Config.INS_ADMIN_AUTH, new byte[0]), 0).getSW());
        assertEquals(0x9000, a.send(Config.INS_UPDATE_INFO, info, 0).getSW());

        // Đọc cần PIN
        assertEquals(0x6986, a.send(Config.INS_GET_INFO, null, 240).getSW());
        a.verifyPin(PIN);
        ResponseAPDU r = a.send(Config.INS_GET_INFO, null, 240);
        assertEquals(0x9000, r.getSW());
        assertArrayEquals(info, r.getData());
    }

    // ===================== THÔNG TIN NGƯỜI THUÊ: MÃ HÓA + KHÔNG SỬA ĐƯỢC =====================

    /** Soi thẳng vào bộ nhớ EEPROM của applet (như kẻ tấn công đọc trộm chip) – chỉ dùng trong test. */
    private static Object eeprom(Card c, String field) throws Exception {
        java.lang.reflect.Field rt = com.licel.jcardsim.base.Simulator.class.getDeclaredField("runtime");
        rt.setAccessible(true);
        Object runtime = rt.get(c.sim);
        java.lang.reflect.Method get = com.licel.jcardsim.base.SimulatorRuntime.class.getDeclaredMethod("getApplet", AID.class);
        get.setAccessible(true);
        Object applet = get.invoke(runtime, AIDUtil.create("F000000001"));
        java.lang.reflect.Field fs = MainApplet.class.getDeclaredField("chucNang");
        fs.setAccessible(true);
        for (Object f : (Object[]) fs.get(applet)) {
            if (f.getClass().getSimpleName().equals("ThongTinThue")) {
                java.lang.reflect.Field x = f.getClass().getDeclaredField(field);
                x.setAccessible(true);
                return x.get(f);
            }
        }
        throw new IllegalStateException();
    }

    /** Thẻ ảo lưu ra file riêng rồi nạp lại (tắt / mở bridge): vẫn đúng chip đó – khóa, PIN, số lần thử, dữ liệu. */
    @Test
    void cardSurvivesSaveAndReload() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("the_ao_test");
        a.personalize();
        byte[] info = Arrays.copyOf("Nguyen Van A|01/01/2000|01/12/2026|01/12/2027|P101".getBytes(StandardCharsets.UTF_8), 64);
        adminSession(a);
        assertEquals(0x9000, a.send(Config.INS_UPDATE_INFO, info, 0).getSW());
        assertNotEquals(0x9000, a.verifyPin("0000".getBytes(StandardCharsets.US_ASCII)));   // còn 4 lần
        byte[] mod = a.send(Config.INS_GET_PUB_MOD, null, 256).getData();

        java.nio.file.Path f = dir.resolve("the_1.the");
        KhoThe.luu("UID-1", a.sim, f);
        KhoThe.TheDaLuu t = KhoThe.nap(f, AIDUtil.create("F000000001"));
        CardSimulator sim = t.sim;

        assertEquals("UID-1", t.uid);
        assertArrayEquals(mod, sim.transmitCommand(new CommandAPDU(0, Config.INS_GET_PUB_MOD, 0, 0, 256)).getData(),
                "nạp lại phải đúng cặp khóa RSA của chip cũ");
        byte[] st = sim.transmitCommand(new CommandAPDU(0, Config.INS_GET_STATUS, 0, 0, 4)).getData();
        assertEquals(Config.STATE_PERSONALIZED, st[0]);
        assertEquals(4, st[1], "số lần thử PIN còn lại cũng được lưu (tắt máy không reset bộ đếm)");
        // Lệnh do server ký bằng khóa riêng của thẻ vẫn được chấp nhận => public key server đã lưu đúng
        byte[] n = sim.transmitCommand(new CommandAPDU(0, Config.INS_GET_CHALLENGE, 0, 0, 16)).getData();
        assertEquals(0x9000, sim.transmitCommand(new CommandAPDU(0, Config.INS_ADMIN_AUTH, 0, 0,
                a.signed(a.server, n, Config.INS_ADMIN_AUTH, new byte[0]))).getSW());
        assertEquals(0x9000, sim.transmitCommand(new CommandAPDU(0, Config.INS_VERIFY_PIN, 0, 0, PIN)).getSW());
        assertArrayEquals(info, sim.transmitCommand(new CommandAPDU(0, Config.INS_GET_INFO, 0, 0, 240)).getData(),
                "thông tin mã hóa AES đọc lại đúng => khóa AES + bản mã đã lưu");
        // Thẻ khác không bị dính dữ liệu của thẻ này
        Card b = new Card();
        assertFalse(Arrays.equals(mod, b.send(Config.INS_GET_PUB_MOD, null, 256).getData()));
    }

    private void adminSession(Card c) throws Exception {
        byte[] n = c.nonce();
        assertEquals(0x9000, c.send(Config.INS_ADMIN_AUTH, c.signed(c.server, n, Config.INS_ADMIN_AUTH, new byte[0]), 0).getSW());
    }

    private static boolean contains(byte[] hay, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= hay.length; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return true;
        }
        return false;
    }

    @Test
    void tenantInfoEncryptedOnChipWithRandomIv() throws Exception {
        a.personalize();
        byte[] info = Arrays.copyOf("Nguyen Van A|01/01/2000|01/12/2026|01/12/2027|P101".getBytes(StandardCharsets.UTF_8), 64);
        adminSession(a);
        assertEquals(0x9000, a.send(Config.INS_UPDATE_INFO, info, 0).getSW());
        byte[] cipher1 = ((byte[]) eeprom(a, "userInfo")).clone();
        assertFalse(contains(cipher1, "Nguyen".getBytes(StandardCharsets.UTF_8)), "EEPROM không được chứa họ tên rõ");
        assertFalse(contains(cipher1, "P101".getBytes(StandardCharsets.UTF_8)), "EEPROM không được chứa số phòng rõ");

        // Ghi lại ĐÚNG nội dung cũ => bản mã khác (IV ngẫu nhiên), không đoán được nội dung qua so sánh
        adminSession(a);
        assertEquals(0x9000, a.send(Config.INS_UPDATE_INFO, info, 0).getSW());
        assertFalse(Arrays.equals(cipher1, (byte[]) eeprom(a, "userInfo")));

        // Thẻ khác ghi cùng nội dung => bản mã khác (khóa AES riêng từng thẻ)
        Card b = new Card();
        b.personalize();
        adminSession(b);
        assertEquals(0x9000, b.send(Config.INS_UPDATE_INFO, info, 0).getSW());
        assertFalse(Arrays.equals(Arrays.copyOf((byte[]) eeprom(a, "userInfo"), 64), Arrays.copyOf((byte[]) eeprom(b, "userInfo"), 64)));

        a.verifyPin(PIN);
        assertArrayEquals(info, a.send(Config.INS_GET_INFO, null, 240).getData());
    }

    @Test
    void tenantPhotoEncryptedAndReadableInChunks() throws Exception {
        a.personalize();
        byte[] img = new byte[1000];   // ảnh "JPEG" giả có mẫu dễ nhận ra
        for (int i = 0; i < img.length; i++) img[i] = (byte) (i % 7 == 0 ? 0xFF : 'A');
        byte[] padded = Arrays.copyOf(img, 1008);
        adminSession(a);
        for (int off = 0; off < padded.length; off += 192) {
            byte[] chunk = Arrays.copyOfRange(padded, off, Math.min(off + 192, padded.length));
            assertEquals(0x9000, a.sim.transmitCommand(new CommandAPDU(0, Config.INS_UPDATE_IMG, off >> 8, off & 0xFF, chunk)).getSW());
        }
        assertFalse(contains((byte[]) eeprom(a, "userImage"), "AAAAAA".getBytes(StandardCharsets.US_ASCII)), "ảnh trong EEPROM phải là bản mã");

        // Ghi nhảy cóc (không nối tiếp) => từ chối
        assertEquals(0x6B00, a.sim.transmitCommand(new CommandAPDU(0, Config.INS_UPDATE_IMG, 0, 0x10, new byte[16])).getSW());

        a.verifyPin(PIN);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (int off = 0; off < padded.length; ) {
            ResponseAPDU r = a.sim.transmitCommand(new CommandAPDU(0, Config.INS_GET_IMG, off >> 8, off & 0xFF, 192));
            assertEquals(0x9000, r.getSW());
            out.write(r.getData(), 0, r.getData().length);
            off += r.getData().length;
        }
        assertArrayEquals(padded, out.toByteArray());
    }

    @Test
    void tenantInfoCannotBeModified() throws Exception {
        a.personalize();
        byte[] info = Arrays.copyOf("Nguyen Van A|01/01/2000|01/12/2026|01/12/2027|P101".getBytes(StandardCharsets.UTF_8), 64);
        adminSession(a);
        assertEquals(0x9000, a.send(Config.INS_UPDATE_INFO, info, 0).getSW());
        a.sim.reset();                              // rút thẻ ra cắm lại => hết phiên admin
        a.sim.selectApplet(AIDUtil.create("F000000001"));

        // 1. Người thuê có PIN cũng KHÔNG ghi được (không có chữ ký server)
        assertEquals(0x9000, a.verifyPin(PIN));
        byte[] fake = Arrays.copyOf("Tran Van B|01/01/2000|01/12/2026|01/12/2099|P101".getBytes(StandardCharsets.UTF_8), 64);
        assertEquals(0x6982, a.send(Config.INS_UPDATE_INFO, fake, 0).getSW());
        assertEquals(0x6982, a.sim.transmitCommand(new CommandAPDU(0, Config.INS_UPDATE_IMG, 0, 0, new byte[16])).getSW());

        // 2. Server của thẻ KHÁC không mở được phiên ghi trên thẻ này
        Card b = new Card();
        byte[] n = a.nonce();
        assertEquals(0x6982, a.send(Config.INS_ADMIN_AUTH, a.signed(b.server, n, Config.INS_ADMIN_AUTH, new byte[0]), 0).getSW());
        assertEquals(0x6982, a.send(Config.INS_UPDATE_INFO, fake, 0).getSW());

        // 3. Sửa trộm thẳng vào bộ nhớ chip (lật 1 bit bản mã) => chip phát hiện, KHÔNG trả dữ liệu sai
        ((byte[]) eeprom(a, "userInfo"))[20] ^= 0x01;
        ResponseAPDU r = a.send(Config.INS_GET_INFO, null, 240);
        assertEquals(Config.SW_DATA_CORRUPTED & 0xFFFF, r.getSW());
        assertEquals(0, r.getData().length);
    }

    @Test
    void replayAndCrossCardRejected() throws Exception {
        a.personalize();
        Card b = new Card();
        b.personalize();

        byte[] n = a.nonce();
        byte[] cmd = a.signed(a.server, n, Config.INS_CREDIT, new byte[]{0x01, (byte) 0xF4}); // 500
        a.verifyPin(PIN);
        assertEquals(0x9000, a.send(Config.INS_CREDIT, cmd, 256).getSW());
        // Phát lại đúng lệnh cũ (kể cả có PIN, kể cả sau khi xin nonce mới)
        a.verifyPin(PIN);
        assertEquals(0x6A88, a.send(Config.INS_CREDIT, cmd, 256).getSW());
        a.nonce();
        assertEquals(0x6982, a.send(Config.INS_CREDIT, cmd, 256).getSW());

        // Lệnh ký bằng khóa server của thẻ A không chạy trên thẻ B
        b.verifyPin(PIN);
        byte[] nb = b.nonce();
        assertEquals(0x6982, b.send(Config.INS_CREDIT, a.signed(a.server, nb, Config.INS_CREDIT, new byte[]{0, 100}), 256).getSW());

        // Dùng chữ ký NẠP cho lệnh TRỪ => sai (INS nằm trong dữ liệu ký)
        a.verifyPin(PIN);
        byte[] n2 = a.nonce();
        assertEquals(0x6982, a.send(Config.INS_PAY_OFFLINE, a.signed(a.server, n2, Config.INS_CREDIT, new byte[]{0, 10}), 256).getSW());
    }

    @Test
    void lockLivesInChipAndOnlyServerUnlocks() throws Exception {
        a.personalize();
        // Khóa cần chữ ký server
        byte[] n0 = a.nonce();
        assertNotEquals(0x9000, a.send(Config.INS_LOCK_CARD, a.signed(new Card().server, n0, Config.INS_LOCK_CARD, new byte[0]), 0).getSW());
        byte[] n = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_LOCK_CARD, a.signed(a.server, n, Config.INS_LOCK_CARD, new byte[0]), 0).getSW());
        assertEquals(Config.STATE_LOCKED, a.send(Config.INS_GET_STATUS, null, 4).getData()[0]);
        // Thẻ khóa: PIN đúng cũng bị từ chối, KHÔNG trừ lượt; lệnh server khác (nạp tiền) cũng bị chặn
        assertEquals(Config.SW_CARD_LOCKED & 0xFFFF, a.verifyPin(PIN));
        assertEquals(5, a.send(Config.INS_GET_STATUS, null, 4).getData()[1]);
        byte[] n2 = a.nonce();
        assertNotEquals(0x9000, a.send(Config.INS_CREDIT, a.signed(a.server, n2, Config.INS_CREDIT, new byte[]{0, 1}), 256).getSW());
        // Lưu file rồi nạp lại: vẫn khóa (tắt máy / mất server không gỡ được khóa)
        java.nio.file.Path f = java.nio.file.Files.createTempDirectory("the_ao_test").resolve("khoa.the");
        KhoThe.luu("UID-K", a.sim, f);
        CardSimulator sim = KhoThe.nap(f, AIDUtil.create("F000000001")).sim;
        assertEquals(Config.STATE_LOCKED, sim.transmitCommand(new CommandAPDU(0, Config.INS_GET_STATUS, 0, 0, 4)).getData()[0]);
        // Admin mở khóa (lệnh server ký) => dùng lại bình thường
        byte[] n3 = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_UNBLOCK_PIN, a.signed(a.server, n3, Config.INS_UNBLOCK_PIN, new byte[0]), 0).getSW());
        assertEquals(Config.STATE_PERSONALIZED, a.send(Config.INS_GET_STATUS, null, 4).getData()[0]);
        assertEquals(0x9000, a.verifyPin(PIN));
    }

    @Test
    void offlinePayOnlyWhenTenantAuthorized() throws Exception {
        a.personalize();
        a.verifyPin(PIN);
        byte[] n = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_CREDIT, a.signed(a.server, n, Config.INS_CREDIT, new byte[]{0x01, (byte) 0xF4}), 256).getSW()); // 500

        // Chưa ủy quyền => chip từ chối trả bằng PIN
        a.verifyPin(PIN);
        assertEquals(0x6982, a.send(Config.INS_PAY_PIN, new byte[]{0, 100}, 256).getSW());

        // Ủy quyền mở cổng + tủ nhưng KHÔNG thanh toán (VD người thuê bật OTP) => vẫn từ chối
        byte[] chiCong = {(byte) (Config.OFFLINE_FLAG_GATE | Config.OFFLINE_FLAG_LOCKER), 2, 'A', '3', 0};
        byte[] n0 = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_SET_OFFLINE, a.signed(a.server, n0, Config.INS_SET_OFFLINE, chiCong), 0).getSW());
        a.verifyPin(PIN);
        assertEquals(0x6982, a.send(Config.INS_PAY_PIN, new byte[]{0, 100}, 256).getSW());

        // Vùng offline chỉ server ghi được
        byte[] data = {(byte) (Config.OFFLINE_FLAG_GATE | Config.OFFLINE_FLAG_PAY_PIN), 2, 'A', '3', 0};
        byte[] n1 = a.nonce();
        assertNotEquals(0x9000, a.send(Config.INS_SET_OFFLINE, a.signed(new Card().server, n1, Config.INS_SET_OFFLINE, data), 0).getSW());
        byte[] n2 = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_SET_OFFLINE, a.signed(a.server, n2, Config.INS_SET_OFFLINE, data), 0).getSW());
        a.sim.reset(); // rút / cắm lại thẻ: phiên PIN mất
        a.sim.selectApplet(AIDUtil.create("F000000001"));
        assertEquals(0x6986, a.send(Config.INS_GET_OFFLINE, null, 128).getSW(), "đọc vùng offline cần PIN");
        a.verifyPin(PIN);
        assertArrayEquals(data, a.send(Config.INS_GET_OFFLINE, null, 128).getData());

        // Trả bằng PIN: chip trừ, ký biên lai bằng nonce tự sinh => server kiểm được khi có mạng lại
        a.verifyPin(PIN);
        ResponseAPDU r = a.send(Config.INS_PAY_PIN, new byte[]{0, 100}, 256);
        assertEquals(0x9000, r.getSW());
        byte[] d = r.getData();
        assertEquals(400, ((d[0] & 0xFF) << 8) | (d[1] & 0xFF));
        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(a.cardPub);
        v.update(Arrays.copyOfRange(d, 4, 20));
        v.update(new byte[]{Config.INS_PAY_PIN, 0, 100, 0x01, (byte) 0x90, d[2], d[3]});
        assertTrue(v.verify(Arrays.copyOfRange(d, 20, d.length)));
        // 1 lần PIN = 1 giao dịch; không đủ tiền => từ chối
        assertEquals(0x6986, a.send(Config.INS_PAY_PIN, new byte[]{0, 1}, 256).getSW());
        a.verifyPin(PIN);
        assertEquals(0x6985, a.send(Config.INS_PAY_PIN, new byte[]{0x01, (byte) 0xF4}, 256).getSW());
        // Lưu file / nạp lại: cờ ủy quyền vẫn còn
        java.nio.file.Path f = java.nio.file.Files.createTempDirectory("the_ao_test").resolve("off.the");
        KhoThe.luu("UID-O", a.sim, f);
        CardSimulator sim = KhoThe.nap(f, AIDUtil.create("F000000001")).sim;
        assertEquals(0x9000, sim.transmitCommand(new CommandAPDU(0, Config.INS_VERIFY_PIN, 0, 0, PIN)).getSW());
        assertArrayEquals(data, sim.transmitCommand(new CommandAPDU(0, Config.INS_GET_OFFLINE, 0, 0, 128)).getData());
    }

    @Test
    void walletReceiptSignedByCard() throws Exception {
        a.personalize();
        byte[] n = a.nonce();
        byte[] topUp = a.signed(a.server, n, Config.INS_CREDIT, new byte[]{0x03, (byte) 0xE8});
        // Nạp tiền: KHÔNG cần PIN – chỉ cần lệnh có chữ ký server (server đã kiểm OTP)
        ResponseAPDU r = a.send(Config.INS_CREDIT, topUp, 256);
        assertEquals(0x9000, r.getSW());
        byte[] d = r.getData();
        assertEquals(1000, ((d[0] & 0xFF) << 8) | (d[1] & 0xFF));
        assertEquals(1, ((d[2] & 0xFF) << 8) | (d[3] & 0xFF));

        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(a.cardPub);
        v.update(n);
        v.update(new byte[]{Config.INS_CREDIT, 0x03, (byte) 0xE8, 0x03, (byte) 0xE8, 0x00, 0x01});
        assertTrue(v.verify(Arrays.copyOfRange(d, 4, d.length)));

        // Trừ tiền: thiếu PIN => từ chối và KHÔNG đốt nonce
        byte[] n2 = a.nonce();
        byte[] pay = a.signed(a.server, n2, Config.INS_PAY_OFFLINE, new byte[]{0x00, 0x64});
        assertEquals(0x6986, a.send(Config.INS_PAY_OFFLINE, pay, 256).getSW());
        a.verifyPin(PIN);
        assertEquals(0x9000, a.send(Config.INS_PAY_OFFLINE, pay, 256).getSW());
        // 1 lần PIN = 1 lần thanh toán
        assertEquals(0x6986, a.send(Config.INS_GET_BALANCE, null, 2).getSW());
        a.verifyPin(PIN);
        byte[] bal = a.send(Config.INS_GET_BALANCE, null, 2).getData();
        assertEquals(900, ((bal[0] & 0xFF) << 8) | (bal[1] & 0xFF));

        // Không vượt quá 30.000
        a.verifyPin(PIN);
        byte[] n3 = a.nonce();
        assertEquals(0x6A84, a.send(Config.INS_CREDIT, a.signed(a.server, n3, Config.INS_CREDIT, new byte[]{0x75, 0x30}), 256).getSW());
    }

    @Test
    void doorNeedsPinOnChipAndOneSignaturePerPin() throws Exception {
        a.personalize();
        byte[] ch = new byte[16];
        new SecureRandom().nextBytes(ch);
        assertEquals(0x6986, a.send(Config.INS_AUTH_DOOR, ch, 256).getSW());
        a.verifyPin(PIN);
        ResponseAPDU r = a.send(Config.INS_AUTH_DOOR, ch, 256);
        assertEquals(0x9000, r.getSW());
        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(a.cardPub);
        v.update(ch);
        assertTrue(v.verify(r.getData()));
        assertEquals(0x6986, a.send(Config.INS_AUTH_DOOR, ch, 256).getSW());
    }

    @Test
    void pinBlocksAfterFiveWrongAndOnlyServerUnblocks() throws Exception {
        a.personalize();
        byte[] wrong = "0000".getBytes(StandardCharsets.US_ASCII);
        for (int i = 4; i >= 1; i--) assertEquals(0x63C0 | i, a.verifyPin(wrong));
        assertEquals(0x6983, a.verifyPin(wrong));
        assertEquals(0x6983, a.verifyPin(PIN)); // PIN đúng cũng không vào được

        assertEquals(0x6A88, a.send(Config.INS_UNBLOCK_PIN, new byte[128], 0).getSW());
        byte[] n = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_UNBLOCK_PIN, a.signed(a.server, n, Config.INS_UNBLOCK_PIN, new byte[0]), 0).getSW());
        assertEquals(0x9000, a.verifyPin(PIN));
    }

    @Test
    void randomPinSetOnlyByServerSignedCommand() throws Exception {
        a.personalize();
        Card b = new Card();
        b.personalize();
        byte[] newPin = "583016".getBytes();
        // Không chữ ký / ký bằng khóa server của thẻ khác => chip không đổi PIN
        a.nonce();
        byte[] forged = new byte[newPin.length + 128];
        System.arraycopy(newPin, 0, forged, 0, newPin.length);
        assertEquals(0x6982, a.send(Config.INS_RESET_PIN, forged, 0).getSW());
        assertEquals(0x6982, a.send(Config.INS_RESET_PIN, a.signed(b.server, a.nonce(), Config.INS_RESET_PIN, newPin), 0).getSW());
        assertEquals(0x9000, a.verifyPin(PIN)); // vẫn là PIN vận chuyển
        // PIN không phải số => từ chối (dù có chữ ký)
        assertEquals(0x6984, a.send(Config.INS_RESET_PIN, a.signed(a.server, a.nonce(), Config.INS_RESET_PIN, "12ab56".getBytes()), 0).getSW());
        // Server ký PIN ngẫu nhiên mới => PIN vận chuyển hết tác dụng
        assertEquals(0x9000, a.send(Config.INS_RESET_PIN, a.signed(a.server, a.nonce(), Config.INS_RESET_PIN, newPin), 0).getSW());
        assertEquals(0x63C4, a.verifyPin(PIN));
        assertEquals(0x9000, a.verifyPin(newPin));
        // Thẻ khác không bị ảnh hưởng
        assertEquals(0x9000, b.verifyPin(PIN));
    }

    @Test
    void changePinRequiresOldPinAndDigits() {
        assertEquals(0x6986, a.send(Config.INS_CHANGE_PIN, "1234".getBytes(), 0).getSW());
        a.verifyPin(PIN);
        assertEquals(0x6984, a.send(Config.INS_CHANGE_PIN, "12ab".getBytes(), 0).getSW());
        assertEquals(0x9000, a.send(Config.INS_CHANGE_PIN, "123456".getBytes(), 0).getSW());
        assertEquals(0x63C4, a.verifyPin(PIN));
        assertEquals(0x9000, a.verifyPin("123456".getBytes()));
    }

    @Test
    void bridgeServiceSupportsManyCards() throws Exception {
        CardService svc = new CardService();
        int before = svc.slotUids().size();
        assertEquals("", svc.getActiveCardUid(), "đầu đọc của cây bật lên khe phải trống");
        svc.createAndInsertNewCard();
        String first = svc.getActiveCardUid();
        svc.createAndInsertNewCard();
        svc.createAndInsertNewCard();
        assertEquals(before + 3, svc.slotUids().size());
        // Mỗi thẻ 1 file riêng; bật lại đầu đọc (tắt/mở cây) vẫn thấy đủ thẻ
        assertTrue(java.nio.file.Files.exists(KhoThe.fileCua(first)));
        assertEquals(before + 3, new CardService().slotUids().size());
        assertNotEquals(first, svc.getActiveCardUid());
        assertEquals(200, svc.insertSlot(first).httpStatus);
        assertEquals(first, svc.getActiveCardUid());
        assertTrue(svc.cardStatus(first).jsonBody.contains("BLANK"));
        assertEquals(409, svc.cardStatus("DEADBEEF").httpStatus);
        // Thẻ cứng cắm vào khe: khe đang có thẻ khác thì phải rút ra trước
        java.nio.file.Path f = KhoThe.THU_MUC.resolve("the_test.the");
        java.nio.file.Files.deleteIfExists(f);
        String uid = CardService.sanXuatThe(f);
        assertEquals(409, svc.insertFile(f.toString()).httpStatus);
        svc.ejectCard();
        assertEquals(200, svc.insertFile(f.toString()).httpStatus);
        assertEquals(uid, svc.getActiveCardUid());
        assertEquals("the_test", svc.tenThe(uid));
    }

    @Test
    void bridgeJsonParserHandlesLargeImage() {
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i < 3072; i++) hex.append("AB");
        String json = "{\"expectedCardUid\":\"AA11\",\"adminPayloadHex\":\"00\",\"imageHex\":\"" + hex
                + "\",\"infoText\":\"Nguyễn \\\"A\\\"|01/01/2000\"}";
        assertEquals(hex.toString(), CardBridgeServer.getStr(json, "imageHex"));
        assertEquals("AA11", CardBridgeServer.getStr(json, "expectedCardUid"));
        assertEquals("Nguyễn \"A\"|01/01/2000", CardBridgeServer.getStr(json, "infoText"));
        assertEquals("", CardBridgeServer.getStr(json, "missing"));
    }

    private static byte[] strip(byte[] b) {
        int i = 0;
        while (i < b.length - 1 && b[i] == 0) i++;
        return Arrays.copyOfRange(b, i, b.length);
    }

    private static byte[] concat(byte[] x, byte[] y) {
        byte[] o = Arrays.copyOf(x, x.length + y.length);
        System.arraycopy(y, 0, o, x.length, y.length);
        return o;
    }
}
