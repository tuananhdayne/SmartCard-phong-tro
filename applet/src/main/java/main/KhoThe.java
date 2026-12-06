package main;

import applet.MainApplet;
import com.licel.jcardsim.base.Simulator;
import com.licel.jcardsim.base.SimulatorRuntime;
import com.licel.jcardsim.smartcardio.CardSimulator;
import javacard.framework.AID;
import javacard.framework.Applet;
import javacard.framework.OwnerPIN;
import javacard.security.AESKey;
import javacard.security.KeyPair;
import javacard.security.RSAPrivateCrtKey;
import javacard.security.RSAPrivateKey;
import javacard.security.RSAPublicKey;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * KHO THẺ ẢO – MỖI THẺ LÀ 1 FILE RIÊNG ({@code the_ao/<UID>.the}).
 *
 * Thẻ thật giữ dữ liệu trong EEPROM của chính nó, rút điện vẫn còn. jCardSim chỉ chạy trong RAM nên
 * tắt bridge là mất thẻ. Lớp này đóng vai "EEPROM": sau mỗi lệnh gửi xuống chip, toàn bộ bộ nhớ BỀN
 * của đúng thẻ đó được ghi ra file riêng của thẻ; mở bridge lại thì nạp từng file thành từng thẻ.
 *
 * Mỗi file chỉ chứa dữ liệu của 1 thẻ / 1 người: khóa RSA của thẻ, public key server riêng của thẻ,
 * PIN (dạng SHA-256 + số lần thử còn lại), khóa AES + thông tin/ảnh đã mã hóa, số dư + bộ đếm giao dịch.
 * Dữ liệu tạm (RAM: nonce, phiên PIN, phiên Admin) KHÔNG lưu – như thẻ thật mất điện.
 *
 * Chỉ dùng cho thẻ giả lập; applet trên chip không biết gì về file (không dùng java.io).
 */
final class KhoThe {

    private static final int MAGIC = 0x51544831;   // "QTH1"
    private static final String DUOI = ".the";

    /** Thư mục kho thẻ (đổi bằng -Dbridge.card.dir=...). */
    static final Path THU_MUC = Paths.get(System.getProperty("bridge.card.dir", "the_ao")).toAbsolutePath();

    private KhoThe() {}

    /** Thẻ đọc lại từ file. */
    static final class TheDaLuu {
        final String uid;
        final CardSimulator sim;
        final Path file;

        TheDaLuu(String uid, CardSimulator sim, Path file) {
            this.uid = uid;
            this.sim = sim;
            this.file = file;
        }
    }

    static Path fileCua(String uid) {
        return THU_MUC.resolve(uid + DUOI);
    }

    /** Tên hiển thị của thẻ = tên file (the_1, the_2… hoặc UID với thẻ trắng tạo thêm). */
    static String ten(Path file) {
        String n = file.getFileName().toString();
        return n.endsWith(DUOI) ? n.substring(0, n.length() - DUOI.length()) : n;
    }

    // ============================ GHI ============================
    /** Ghi bộ nhớ bền của 1 thẻ ra file riêng của nó (ghi file tạm rồi đổi tên => không hỏng file khi đang ghi). */
    static void luu(String uid, CardSimulator sim, Path file) throws Exception {
        MainApplet app = applet(sim);
        Object baoMat = get(app, "baoMat"), maPin = get(app, "maPin"), thanhToan = get(app, "thanhToan");
        Object thongTin = thongTin(app);

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(bos)) {
            o.writeInt(MAGIC);
            o.writeUTF(uid);
            // --- BaoMat: trạng thái + khóa RSA của thẻ + public key server riêng của thẻ ---
            o.writeByte((Byte) get(baoMat, "state"));
            KeyPair kp = (KeyPair) get(baoMat, "cardKeys");
            RSAPublicKey pu = (RSAPublicKey) kp.getPublic();
            byte[] b = new byte[256];
            if (kp.getPrivate() instanceof RSAPrivateCrtKey) {          // khóa dạng CRT
                RSAPrivateCrtKey pr = (RSAPrivateCrtKey) kp.getPrivate();
                o.writeBoolean(true);
                khoi(o, b, pr.getP(b, (short) 0));
                khoi(o, b, pr.getQ(b, (short) 0));
                khoi(o, b, pr.getDP1(b, (short) 0));
                khoi(o, b, pr.getDQ1(b, (short) 0));
                khoi(o, b, pr.getPQ(b, (short) 0));
            } else {                                                     // khóa dạng (n, d)
                RSAPrivateKey pr = (RSAPrivateKey) kp.getPrivate();
                o.writeBoolean(false);
                khoi(o, b, pr.getModulus(b, (short) 0));
                khoi(o, b, pr.getExponent(b, (short) 0));
            }
            khoi(o, b, pu.getModulus(b, (short) 0));
            khoi(o, b, pu.getExponent(b, (short) 0));
            RSAPublicKey sv = (RSAPublicKey) get(baoMat, "serverKey");
            o.writeBoolean(sv.isInitialized());
            if (sv.isInitialized()) {
                khoi(o, b, sv.getModulus(b, (short) 0));
                khoi(o, b, sv.getExponent(b, (short) 0));
            }
            // --- MaPin: SHA-256 của PIN + số lần thử còn lại ---
            OwnerPIN pin = (OwnerPIN) get(maPin, "pin");
            byte[] pinValue = (byte[]) get(pin, "pinValue");
            o.writeByte((Byte) get(pin, "pinSize"));
            khoi(o, pinValue, (short) pinValue.length);
            o.writeByte(((byte[]) get(pin, "triesLeft"))[0]);
            // --- ThongTinThue: khóa AES riêng + thông tin/ảnh đã mã hóa ---
            AESKey aes = (AESKey) get(thongTin, "aesKey");
            khoi(o, b, aes.getKey(b, (short) 0));
            for (String f : new String[] {"userInfo", "infoIv", "infoHash", "userImage", "imgIv"}) {
                byte[] a = (byte[]) get(thongTin, f);
                khoi(o, a, (short) a.length);
            }
            o.writeShort((Short) get(thongTin, "userInfoLen"));
            o.writeShort((Short) get(thongTin, "userImageLen"));
            // --- ThanhToan: số dư + bộ đếm giao dịch ---
            o.writeShort((Short) get(thanhToan, "balance"));
            o.writeShort((Short) get(thanhToan, "txCounter"));
            // --- Vùng dữ liệu offline (thêm sau – file cũ không có phần này) ---
            byte[] off = (byte[]) get(thanhToan, "offline");
            o.writeShort((Short) get(thanhToan, "offlineLen"));
            khoi(o, off, (short) off.length);
        }
        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tam = dir.resolve(file.getFileName() + ".tmp");
        Files.write(tam, bos.toByteArray());
        Files.move(tam, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    // ============================ ĐỌC ============================
    /** Nạp mọi thẻ trong thư mục kho (mỗi file 1 thẻ). File hỏng thì bỏ qua và báo ra console. */
    static List<TheDaLuu> napTatCa(AID aid) {
        List<TheDaLuu> out = new ArrayList<>();
        if (!Files.isDirectory(THU_MUC)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(THU_MUC, "*" + DUOI)) {
            List<Path> files = new ArrayList<>();
            ds.forEach(files::add);
            files.sort((x, y) -> {
                try { return Files.getLastModifiedTime(x).compareTo(Files.getLastModifiedTime(y)); }
                catch (IOException e) { return 0; }
            });
            for (Path f : files) {
                try {
                    out.add(nap(f, aid));
                } catch (Exception e) {
                    System.err.println("[KHO THẺ] Bỏ qua file hỏng " + f.getFileName() + ": " + e);
                }
            }
        } catch (IOException e) {
            System.err.println("[KHO THẺ] Không đọc được thư mục " + THU_MUC + ": " + e);
        }
        return out;
    }

    /** Dựng lại 1 thẻ: cài applet mới rồi chép bộ nhớ bền đã lưu vào (khóa, PIN, dữ liệu, số dư). */
    static TheDaLuu nap(Path file, AID aid) throws Exception {
        CardSimulator sim = new CardSimulator();
        sim.installApplet(aid, MainApplet.class);
        MainApplet app = applet(sim);
        Object baoMat = get(app, "baoMat"), maPin = get(app, "maPin"), thanhToan = get(app, "thanhToan");
        Object thongTin = thongTin(app);

        String uid;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC) throw new IOException("không phải file thẻ");
            uid = in.readUTF();
            set(baoMat, "state", in.readByte());
            KeyPair kp = (KeyPair) get(baoMat, "cardKeys");
            RSAPublicKey pu = (RSAPublicKey) kp.getPublic();
            byte[] x;
            if (in.readBoolean()) {
                RSAPrivateCrtKey pr = (RSAPrivateCrtKey) kp.getPrivate();
                x = doc(in); pr.setP(x, (short) 0, (short) x.length);
                x = doc(in); pr.setQ(x, (short) 0, (short) x.length);
                x = doc(in); pr.setDP1(x, (short) 0, (short) x.length);
                x = doc(in); pr.setDQ1(x, (short) 0, (short) x.length);
                x = doc(in); pr.setPQ(x, (short) 0, (short) x.length);
            } else {
                RSAPrivateKey pr = (RSAPrivateKey) kp.getPrivate();
                x = doc(in); pr.setModulus(x, (short) 0, (short) x.length);
                x = doc(in); pr.setExponent(x, (short) 0, (short) x.length);
            }
            x = doc(in); pu.setModulus(x, (short) 0, (short) x.length);
            x = doc(in); pu.setExponent(x, (short) 0, (short) x.length);
            if (in.readBoolean()) {
                RSAPublicKey sv = (RSAPublicKey) get(baoMat, "serverKey");
                x = doc(in); sv.setModulus(x, (short) 0, (short) x.length);
                x = doc(in); sv.setExponent(x, (short) 0, (short) x.length);
            }
            OwnerPIN pin = (OwnerPIN) get(maPin, "pin");
            set(pin, "pinSize", in.readByte());
            chep(doc(in), (byte[]) get(pin, "pinValue"));
            ((byte[]) get(pin, "triesLeft"))[0] = in.readByte();
            x = doc(in);
            ((AESKey) get(thongTin, "aesKey")).setKey(x, (short) 0);
            for (String f : new String[] {"userInfo", "infoIv", "infoHash", "userImage", "imgIv"}) {
                chep(doc(in), (byte[]) get(thongTin, f));
            }
            set(thongTin, "userInfoLen", in.readShort());
            set(thongTin, "userImageLen", in.readShort());
            set(thanhToan, "balance", in.readShort());
            set(thanhToan, "txCounter", in.readShort());
            try {
                short offLen = in.readShort();
                chep(doc(in), (byte[]) get(thanhToan, "offline"));
                set(thanhToan, "offlineLen", offLen);
            } catch (java.io.EOFException cu) {
                // file thẻ đời cũ: chưa có vùng offline (server ghi lần tới thẻ cắm vào cây lúc có mạng)
            }
        }
        sim.selectApplet(aid);
        return new TheDaLuu(uid, sim, file.toAbsolutePath());
    }

    /** Đọc nhãn thẻ (UID + trạng thái) từ file mà không dựng chip – cho cửa sổ thẻ cứng hiển thị. */
    static String[] docNhan(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC) throw new IOException("không phải file thẻ");
            String uid = in.readUTF();
            byte st = in.readByte();
            return new String[] {uid, st == applet.Config.STATE_PERSONALIZED ? "PERSONALIZED"
                    : st == applet.Config.STATE_BLANK ? "BLANK" : st == applet.Config.STATE_LOCKED ? "LOCKED" : "UNKNOWN"};
        }
    }

    // ============================ helpers ============================
    /** Lấy đối tượng applet đang cài trong simulator (jCardSim không có API công khai cho việc này). */
    static MainApplet applet(CardSimulator sim) throws Exception {
        Object runtime = get(sim, Simulator.class, "runtime");
        Map<?, ?> applets = (Map<?, ?>) get(runtime, SimulatorRuntime.class, "applets");
        if (applets.isEmpty()) throw new IllegalStateException("Thẻ chưa cài applet");
        Applet a = ((SimulatorRuntime.ApplicationInstance) applets.values().iterator().next()).getApplet();
        return (MainApplet) a;
    }

    private static Object thongTin(MainApplet app) throws Exception {
        for (Object c : (Object[]) get(app, "chucNang")) {
            if (c.getClass().getSimpleName().equals("ThongTinThue")) return c;
        }
        throw new IllegalStateException("Không thấy ThongTinThue trong applet");
    }

    private static void khoi(DataOutputStream o, byte[] buf, short len) throws IOException {
        o.writeShort(len);
        o.write(buf, 0, len);
    }

    private static byte[] doc(DataInputStream in) throws IOException {
        byte[] b = new byte[in.readUnsignedShort()];
        in.readFully(b);
        return b;
    }

    private static void chep(byte[] from, byte[] to) throws IOException {
        if (from.length != to.length) throw new IOException("Kích thước vùng nhớ không khớp phiên bản applet");
        System.arraycopy(from, 0, to, 0, from.length);
    }

    private static Object get(Object o, String name) throws Exception {
        return field(o.getClass(), name).get(o);
    }

    private static Object get(Object o, Class<?> owner, String name) throws Exception {
        return field(owner, name).get(o);
    }

    private static void set(Object o, String name, Object v) throws Exception {
        field(o.getClass(), name).set(o, v);
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // tìm ở lớp cha
            }
        }
        throw new NoSuchFieldException(c.getName() + "." + name);
    }
}
