package main;

import applet.Config;
import applet.MainApplet;
import com.licel.jcardsim.smartcardio.CardSimulator;
import com.licel.jcardsim.utils.AIDUtil;
import javacard.framework.AID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

public class CardService {
    public static final byte CLA = 0x00;
    private static final int IMG_CHUNK_SIZE = 192;

    // PHẢI KHỚP 100% với app.card.gateway-secret trong application.properties của Spring Boot
    public static final String GATEWAY_SECRET = System.getProperty(
            "card.gateway.secret", "c9a7f3e18b42d6059e1c4a7b2f8d3065a1e9c7b4d2f803619a5e3c7b1f4d8206");
    /** Khóa RIÊNG của cây quẹt khi gọi thẳng đầu đọc – KHÁC khóa server, chỉ dùng được lệnh chip TỰ KIỂM (PIN, cờ ủy quyền offline). */
    public static final String KIOSK_ID = System.getProperty("card.kiosk.id", "MAY-QUET-01");
    public static final String KIOSK_SECRET = System.getProperty(
            "card.kiosk.secret", "00265758425de3d008f26847091869c48f1a2b0dea4d176c58785ac8cfcd479b");
    public static final String SPRING_BOOT_URL = System.getProperty(
            "springboot.url", "http://localhost:8080");

    public static class BridgeResult {
        public final int httpStatus;
        public final String jsonBody;

        public BridgeResult(int httpStatus, String jsonBody) {
            this.httpStatus = httpStatus;
            this.jsonBody = jsonBody;
        }
    }

    private static class CardSlot {
        final String cardUid;
        final String modulusHex;
        final String exponentHex;
        final CardSimulator simulator;
        final AID aid;
        /** File riêng của thẻ này (bộ nhớ bền của chip) – mỗi thẻ 1 file. */
        final Path file;

        CardSlot(String cardUid, String modulusHex, String exponentHex, CardSimulator simulator, AID aid, Path file) {
            this.cardUid = cardUid;
            this.modulusHex = modulusHex;
            this.exponentHex = exponentHex;
            this.simulator = simulator;
            this.aid = aid;
            this.file = file;
        }
    }

    private static final AID APPLET_AID = AIDUtil.create("F000000001");

    private final Map<String, CardSlot> slots = new LinkedHashMap<>();
    private CardSlot activeSlot;
    /** Tăng mỗi lần cắm / rút thẻ: máy quẹt nhận ra "vừa cắm thẻ mới" kể cả khi cắm lại đúng thẻ cũ. */
    private long insertSeq;
    private Consumer<String> statusListener = msg -> {};

    /**
     * ĐẦU ĐỌC CỦA CÂY QUẸT. Lúc bật khe còn TRỐNG – thẻ cứng (mỗi thẻ 1 file .the) được cắm vào qua
     * {@link #insertFile} (cửa sổ thẻ the_1_<UID>.bat…). Mọi giao tiếp với server đều đi qua đầu đọc này.
     */
    public CardService() {
        for (KhoThe.TheDaLuu t : KhoThe.napTatCa(APPLET_AID)) them(t);
        System.out.println("[ĐẦU ĐỌC] Kho thẻ " + KhoThe.THU_MUC + " – " + slots.size() + " thẻ, khe đang trống");
    }

    /** Tên thẻ (the_1… hoặc UID). */
    public synchronized String tenThe(String uid) {
        CardSlot s = slots.get(uid);
        return s == null ? uid : KhoThe.ten(s.file);
    }

    /** Cắm 1 thẻ cứng (file .the) vào khe đầu đọc. Thẻ chưa từng thấy thì nạp từ file. */
    public synchronized BridgeResult insertFile(String path) {
        if (path == null || path.trim().isEmpty()) return err(400, "Thiếu đường dẫn file thẻ", null, null);
        Path f = Paths.get(path.trim()).toAbsolutePath().normalize();
        if (!f.getFileName().toString().toLowerCase().endsWith(".the")) {
            return err(400, "Chỉ nhận file thẻ đuôi .the", null, null);
        }
        if (activeSlot != null && !activeSlot.file.toAbsolutePath().normalize().equals(f)) {
            return err(409, "Khe đầu đọc đang có thẻ " + KhoThe.ten(activeSlot.file) + " – rút thẻ đó ra trước", "6985", null);
        }
        for (CardSlot s : slots.values()) {
            if (s.file.toAbsolutePath().normalize().equals(f)) return insertSlot(s.cardUid);
        }
        if (!Files.exists(f)) return err(404, "Không có thẻ " + f, null, null);
        try {
            CardSlot slot = them(KhoThe.nap(f, APPLET_AID));
            return insertSlot(slot.cardUid);
        } catch (Exception e) {
            return err(422, "File thẻ hỏng: " + e.getMessage(), null, null);
        }
    }

    /** Gửi 1 lệnh xuống chip đang cắm rồi ghi ngay bộ nhớ bền của thẻ ra file riêng của nó. */
    private ResponseAPDU tx(CommandAPDU cmd) {
        ResponseAPDU r = activeSlot.simulator.transmitCommand(cmd);
        luu(activeSlot);
        return r;
    }

    private static void luu(CardSlot s) {
        try {
            KhoThe.luu(s.cardUid, s.simulator, s.file);
        } catch (Exception e) {
            System.err.println("[KHO THẺ] Không lưu được thẻ " + s.cardUid + ": " + e);
        }
    }

    private CardSlot them(KhoThe.TheDaLuu t) {
        ResponseAPDU resMod = t.sim.transmitCommand(new CommandAPDU(CLA, Config.INS_GET_PUB_MOD, 0, 0, 256));
        ResponseAPDU resExp = t.sim.transmitCommand(new CommandAPDU(CLA, Config.INS_GET_PUB_EXP, 0, 0, 16));
        CardSlot slot = new CardSlot(t.uid, bytesToHex(resMod.getData()), bytesToHex(resExp.getData()), t.sim, APPLET_AID, t.file);
        slots.put(t.uid, slot);
        return slot;
    }

    /** "Sản xuất" 1 thẻ trắng: chip tự sinh cặp khóa RSA riêng; ghi file riêng cho thẻ. */
    private CardSlot taoTheMoi(Path file) {
        CardSimulator sim = new CardSimulator();
        sim.installApplet(APPLET_AID, MainApplet.class);
        sim.selectApplet(APPLET_AID);
        ResponseAPDU resMod = sim.transmitCommand(new CommandAPDU(CLA, Config.INS_GET_PUB_MOD, 0, 0, 256));
        ResponseAPDU resExp = sim.transmitCommand(new CommandAPDU(CLA, Config.INS_GET_PUB_EXP, 0, 0, 16));
        String uid = fingerprint(resMod.getData(), resExp.getData());
        CardSlot slot = new CardSlot(uid, bytesToHex(resMod.getData()), bytesToHex(resExp.getData()), sim, APPLET_AID,
                file != null ? file : KhoThe.fileCua(uid));
        slots.put(uid, slot);
        luu(slot);
        return slot;
    }

    /** Sản xuất sẵn thẻ trắng vào đúng file (dùng cho 3 thẻ test the_1/2/3). Có file rồi thì giữ nguyên. */
    static String sanXuatThe(Path file) throws Exception {
        if (Files.exists(file)) return KhoThe.nap(file, APPLET_AID).uid + " (đã có, giữ nguyên)";
        CardSimulator sim = new CardSimulator();
        sim.installApplet(APPLET_AID, MainApplet.class);
        sim.selectApplet(APPLET_AID);
        byte[] mod = sim.transmitCommand(new CommandAPDU(CLA, Config.INS_GET_PUB_MOD, 0, 0, 256)).getData();
        byte[] exp = sim.transmitCommand(new CommandAPDU(CLA, Config.INS_GET_PUB_EXP, 0, 0, 16)).getData();
        String uid = fingerprint(mod, exp);
        KhoThe.luu(uid, sim, file.toAbsolutePath());
        return uid;
    }

    public void setStatusListener(Consumer<String> listener) {
        if (listener != null) this.statusListener = listener;
    }

    public synchronized String getActiveCardUid() {
        return activeSlot == null ? "" : activeSlot.cardUid;
    }

    // =========================================================================
    // KHI BẤM "QUÉT THẺ" BÊN JAVA CARD -> RESET SESSION & BÁO SANG SPRING BOOT
    // =========================================================================
    public synchronized String tapCardToSpringBoot() throws Exception {
        if (activeSlot == null) throw new IllegalStateException("Chưa cắm thẻ vào đầu đọc");
        activeSlot.simulator.reset();
        activeSlot.simulator.selectApplet(activeSlot.aid);

        String path = "/api/card-gateway/tap";
        String bodyStr = "{\"cardUid\":\"" + activeSlot.cardUid + "\"}";
        byte[] bodyBytes = bodyStr.getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis();
        String sig = signGateway(ts, "POST", path, bodyBytes);

        URL url = new URL(SPRING_BOOT_URL + path);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(4000);
        conn.setReadTimeout(4000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("X-Gateway-Id", "JAVACARD-READER-01");
        conn.setRequestProperty("X-Gateway-Timestamp", String.valueOf(ts));
        conn.setRequestProperty("X-Gateway-Signature", sig);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(bodyBytes);
        }

        int code = conn.getResponseCode();
        InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String resp = readStream(is);
        if (code >= 400) {
            throw new IllegalStateException("Spring Boot từ chối (" + code + "): " + resp);
        }
        return activeSlot.cardUid;
    }

    // =========================================================================
    // CÁC API BRIDGE PHỤC VỤ SPRING BOOT (/bridge/**)
    // =========================================================================
    public synchronized BridgeResult status() {
        boolean present = (activeSlot != null);
        String uid = present ? activeSlot.cardUid : "";
        String state = present ? cardStateName() : "";
        return new BridgeResult(200,
                "{\"mode\":\"SIM\",\"reader\":\"jCardSim\",\"cardPresent\":" + present +
                        ",\"cardUid\":\"" + uid + "\",\"cardName\":\"" + (present ? KhoThe.ten(activeSlot.file) : "") +
                        "\",\"cardState\":\"" + state + "\",\"slots\":" + slots.size() +
                        ",\"insertSeq\":" + insertSeq + "}");
    }

    /** Danh sách thẻ ảo đang có trong simulator (nhiều thẻ, 1 thẻ đang cắm). */
    public synchronized java.util.List<String> slotUids() {
        return new java.util.ArrayList<>(slots.keySet());
    }

    public synchronized BridgeResult listSlots() {
        StringBuilder sb = new StringBuilder("{\"active\":\"").append(getActiveCardUid()).append("\",\"slots\":[");
        int i = 0;
        for (CardSlot s : slots.values()) {
            if (i++ > 0) sb.append(',');
            sb.append("{\"cardUid\":\"").append(s.cardUid).append("\",\"name\":\"").append(KhoThe.ten(s.file)).append("\",\"state\":\"")
              .append(stateName(s == activeSlot ? s.simulator : chon(s))).append("\"}");
        }
        return new BridgeResult(200, sb.append("]}").toString());
    }

    // =========================================================================
    // KÊNH BẢO MẬT: nonce chống phát lại, trạng thái thẻ, nạp public key server (1 lần)
    // =========================================================================
    public synchronized BridgeResult challenge(String expectedUid) {
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;
        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_GET_CHALLENGE, 0, 0, Config.NONCE_LEN));
        if (res.getSW() != 0x9000) return err(422, "Thẻ không cấp được nonce", swHex(res.getSW()), null);
        return new BridgeResult(200, "{\"nonceHex\":\"" + bytesToHex(res.getData()) + "\"}");
    }

    public synchronized BridgeResult cardStatus(String expectedUid) {
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;
        ResponseAPDU res = tx(new CommandAPDU(CLA, Config.INS_GET_STATUS, 0, 0, 4));
        if (res.getSW() != 0x9000) return err(422, "Không đọc được trạng thái thẻ", swHex(res.getSW()), null);
        byte[] d = res.getData();
        return new BridgeResult(200, "{\"cardUid\":\"" + activeSlot.cardUid + "\",\"state\":\"" + stateName(d[0]) +
                "\",\"pinTriesRemaining\":" + (d[1] & 0xFF) +
                ",\"txCounter\":" + (((d[2] & 0xFF) << 8) | (d[3] & 0xFF)) + "}");
    }

    public synchronized BridgeResult setServerKey(String expectedUid, String modulusHex, String exponentHex) {
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;
        byte[] mod = stripLeadingZero(hexToBytes(modulusHex));
        byte[] exp = stripLeadingZero(hexToBytes(exponentHex));
        if (mod.length != Config.RSA_LEN || exp.length < 1 || exp.length > 4) {
            return err(400, "Public key server phải là RSA-1024", "6700", null);
        }
        byte[] data = new byte[mod.length + exp.length];
        System.arraycopy(mod, 0, data, 0, mod.length);
        System.arraycopy(exp, 0, data, mod.length, exp.length);
        ResponseAPDU res = tx(new CommandAPDU(CLA, Config.INS_SET_SERVER_KEY, 0, 0, data));
        if (res.getSW() != 0x9000) {
            return err(422, res.getSW() == 0x6A81 ? "Thẻ đã được cá nhân hóa trước đó" : "Nạp khóa server thất bại",
                    swHex(res.getSW()), null);
        }
        statusListener.accept("ĐÃ CÁ NHÂN HÓA THẺ " + activeSlot.cardUid);
        return new BridgeResult(200, "{\"ok\":true,\"state\":\"PERSONALIZED\"}");
    }

    private String cardStateName() {
        return stateName(activeSlot.simulator);
    }

    /** Thẻ KHÔNG nằm trong khe: chọn applet để đọc trạng thái (không ảnh hưởng thẻ đang cắm). */
    private static CardSimulator chon(CardSlot s) {
        s.simulator.selectApplet(s.aid);
        return s.simulator;
    }

    private static String stateName(CardSimulator sim) {
        ResponseAPDU r = sim.transmitCommand(new CommandAPDU(CLA, Config.INS_GET_STATUS, 0, 0, 4));
        return r.getSW() == 0x9000 ? stateName(r.getData()[0]) : "UNKNOWN";
    }

    private static String stateName(byte b) {
        return b == Config.STATE_PERSONALIZED ? "PERSONALIZED" : b == Config.STATE_BLANK ? "BLANK"
                : b == Config.STATE_LOCKED ? "LOCKED" : "UNKNOWN";
    }

    public synchronized BridgeResult publicKey() {
        if (activeSlot == null) return err(409, "Chưa có thẻ trong đầu đọc", "6985", null);
        return new BridgeResult(200,
                "{\"cardUid\":\"" + activeSlot.cardUid + "\"," +
                        "\"modulusHex\":\"" + activeSlot.modulusHex + "\"," +
                        "\"exponentHex\":\"" + activeSlot.exponentHex + "\"}");
    }

    /** "Nhà máy": sản xuất 1 thẻ trắng mới (file riêng) và cắm vào khe – dùng cho test tự động. */
    public synchronized BridgeResult createAndInsertNewCard() {
        CardSlot slot = taoTheMoi(null);
        activeSlot = slot;
        insertSeq++;
        statusListener.accept("THẺ MỚI: " + slot.cardUid);

        return new BridgeResult(200,
                "{\"cardUid\":\"" + slot.cardUid + "\",\"slot\":\"" + slot.cardUid + "\"," +
                        "\"modulusHex\":\"" + slot.modulusHex + "\",\"exponentHex\":\"" + slot.exponentHex + "\"}");
    }

    public synchronized BridgeResult insertSlot(String slotUid) {
        if (slotUid == null || slotUid.trim().isEmpty()) {
            return err(400, "Thiếu slot/cardUid", null, null);
        }
        String key = slotUid.trim().toUpperCase();
        CardSlot found = slots.get(key);
        if (found == null) {
            return err(409, "Không tìm thấy thẻ ảo slot " + key + " trong simulator", "6985", null);
        }
        found.simulator.reset();
        found.simulator.selectApplet(found.aid);
        activeSlot = found;
        insertSeq++;
        statusListener.accept("ĐÃ NẠP THẺ: " + key);
        return new BridgeResult(200, "{\"ok\":true,\"cardUid\":\"" + key + "\"}");
    }

    /** Rút thẻ khỏi đầu đọc (người dùng rút, hoặc máy quẹt đẩy thẻ ra). */
    public synchronized BridgeResult ejectCard() {
        boolean had = activeSlot != null;
        if (had) activeSlot.simulator.reset(); // xóa trạng thái phiên trên chip (PIN đã xác thực, nonce...)
        activeSlot = null;
        insertSeq++;
        if (had) statusListener.accept("ĐÃ RÚT THẺ");
        return new BridgeResult(200, "{\"ok\":true,\"insertSeq\":" + insertSeq + "}");
    }

    public synchronized BridgeResult resetReader() {
        if (activeSlot != null) {
            activeSlot.simulator.reset();
            activeSlot.simulator.selectApplet(activeSlot.aid);
        }
        return new BridgeResult(200, "{\"ok\":true}");
    }

    public synchronized BridgeResult verifyPin(String expectedUid, String pin) {
        requirePin(pin, "PIN");
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;

        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_VERIFY_PIN, 0, 0, pin.getBytes(StandardCharsets.UTF_8)));
        int tries = getTriesRemaining();
        if (res.getSW() == (Config.SW_CARD_LOCKED & 0xFFFF)) {
            return err(423, "Thẻ đã bị KHÓA – liên hệ admin để mở khóa", swHex(res.getSW()), null);
        }
        if (res.getSW() != 0x9000) {
            return err(422, tries == 0 ? "Thẻ đã bị khóa PIN" : "Sai mã PIN", swHex(res.getSW()), tries);
        }
        statusListener.accept("XÁC THỰC PIN OK (" + activeSlot.cardUid + ")");
        return new BridgeResult(200, "{\"ok\":true,\"pinTriesRemaining\":" + tries + "}");
    }

    public synchronized BridgeResult changePin(String expectedUid, String oldPin, String newPin) {
        requirePin(newPin, "PIN mới");
        BridgeResult v = verifyPin(expectedUid, oldPin);
        if (v.httpStatus != 200) return v;

        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_CHANGE_PIN, 0, 0, newPin.getBytes(StandardCharsets.UTF_8)));
        if (res.getSW() != 0x9000) {
            return err(422, "Đổi PIN thất bại", swHex(res.getSW()), getTriesRemaining());
        }
        statusListener.accept("ĐỔI PIN THÀNH CÔNG");
        return new BridgeResult(200, "{\"ok\":true}");
    }

    public synchronized BridgeResult adminPin(String expectedUid, String action, String adminPayloadHex) {
        byte ins;
        if ("RESET".equalsIgnoreCase(action)) ins = Config.INS_RESET_PIN;
        else if ("LOCK".equalsIgnoreCase(action)) ins = Config.INS_LOCK_CARD;
        else if ("UNBLOCK".equalsIgnoreCase(action)) ins = Config.INS_UNBLOCK_PIN;
        else throw new IllegalArgumentException("action phải là RESET, LOCK hoặc UNBLOCK");
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;
        ResponseAPDU res = tx(
                new CommandAPDU(CLA, ins, 0, 0, hexToBytes(adminPayloadHex)));
        if (res.getSW() != 0x9000) {
            return err(422, "Lệnh quản trị thẻ bị từ chối", swHex(res.getSW()), getTriesRemaining());
        }
        return new BridgeResult(200, "{\"ok\":true,\"pinTriesRemaining\":" + getTriesRemaining() + "}");
    }

    public synchronized BridgeResult writeInfo(String expectedUid, String adminPayloadHex, String infoText) {
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;

        ResponseAPDU auth = tx(
                new CommandAPDU(CLA, Config.INS_ADMIN_AUTH, 0, 0, hexToBytes(adminPayloadHex)));
        if (auth.getSW() != 0x9000) {
            return err(422, "Xác thực MAC Admin thất bại", swHex(auth.getSW()), null);
        }

        byte[] padded = padTo16(infoText.getBytes(StandardCharsets.UTF_8));
        if (padded.length > Config.INFO_MAX_SIZE) {
            return err(400, "Thông tin vượt quá " + Config.INFO_MAX_SIZE + " bytes", "6700", null);
        }
        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_UPDATE_INFO, 0, 0, padded));
        if (res.getSW() != 0x9000) {
            return err(422, "Ghi thông tin AES thất bại", swHex(res.getSW()), null);
        }
        statusListener.accept("ĐÃ GHI THÔNG TIN LÊN CHIP");
        return new BridgeResult(200, "{\"ok\":true}");
    }

    public synchronized BridgeResult writeImage(String expectedUid, String adminPayloadHex, String imageHex) {
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;

        ResponseAPDU auth = tx(
                new CommandAPDU(CLA, Config.INS_ADMIN_AUTH, 0, 0, hexToBytes(adminPayloadHex)));
        if (auth.getSW() != 0x9000) {
            return err(422, "Xác thực MAC Admin thất bại", swHex(auth.getSW()), null);
        }

        byte[] padded = padTo16(hexToBytes(imageHex));
        if (padded.length > Config.IMG_MAX_SIZE) {
            return err(400, "Ảnh vượt quá " + Config.IMG_MAX_SIZE + " bytes", "6700", null);
        }
        int offset = 0;
        while (offset < padded.length) {
            int len = Math.min(IMG_CHUNK_SIZE, padded.length - offset);
            byte[] chunk = Arrays.copyOfRange(padded, offset, offset + len);
            ResponseAPDU res = tx(
                    new CommandAPDU(CLA, Config.INS_UPDATE_IMG, (offset >> 8) & 0xFF, offset & 0xFF, chunk));
            if (res.getSW() != 0x9000) {
                return err(422, "Ghi ảnh AES thất bại", swHex(res.getSW()), null);
            }
            offset += len;
        }
        statusListener.accept("ĐÃ GHI ẢNH LÊN CHIP");
        return new BridgeResult(200, "{\"ok\":true}");
    }

    public synchronized BridgeResult readAll(String expectedUid, String pin, boolean includeImage) {
        BridgeResult v = verifyPin(expectedUid, pin);
        if (v.httpStatus != 200) return v;

        String infoText = "";
        ResponseAPDU resInfo = tx(
                new CommandAPDU(CLA, Config.INS_GET_INFO, 0, 0, 240));
        if (resInfo.getSW() == 0x9000) {
            infoText = new String(resInfo.getData(), StandardCharsets.UTF_8).replace("\0", "").trim();
        } else if (resInfo.getSW() == (Config.SW_DATA_CORRUPTED & 0xFFFF)) {
            return err(422, "Thông tin trên thẻ đã bị thay đổi trái phép (sai mã băm) – thẻ không còn tin cậy",
                    swHex(resInfo.getSW()), null);
        } else if (resInfo.getSW() != 0x6A83) {
            return err(422, "Đọc thông tin trên thẻ thất bại", swHex(resInfo.getSW()), null);
        }

        String imageHex = "";
        if (includeImage) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            int offset = 0;
            while (true) {
                ResponseAPDU resImg = tx(
                        new CommandAPDU(CLA, Config.INS_GET_IMG, (offset >> 8) & 0xFF, offset & 0xFF, IMG_CHUNK_SIZE));
                if (resImg.getSW() == 0x6A86 || resImg.getSW() == 0x6A83) break;
                if (resImg.getSW() != 0x9000) break;
                byte[] chunk = resImg.getData();
                if (chunk.length == 0) break;
                baos.write(chunk, 0, chunk.length);
                offset += chunk.length;
                if (chunk.length < IMG_CHUNK_SIZE) break;
            }
            imageHex = bytesToHex(baos.toByteArray());
        }

        int bal = 0;
        ResponseAPDU resBal = tx(
                new CommandAPDU(CLA, Config.INS_GET_BALANCE, 0, 0, 2));
        if (resBal.getSW() == 0x9000 && resBal.getData().length >= 2) {
            bal = ((resBal.getData()[0] & 0xFF) << 8) | (resBal.getData()[1] & 0xFF);
        }

        statusListener.accept("ĐÃ ĐỌC DỮ LIỆU CHIP (" + activeSlot.cardUid + ")");
        return new BridgeResult(200,
                "{\"infoText\":\"" + escapeJson(infoText) + "\"," +
                        "\"imageHex\":\"" + imageHex + "\"," +
                        "\"balance\":" + bal + "}");
    }

    public synchronized BridgeResult signChallenge(String expectedUid, String challengeHex) {
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;

        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_AUTH_DOOR, 0, 0, hexToBytes(challengeHex), 256));
        if (res.getSW() != 0x9000) {
            return err(422, "Ký thử thách RSA thất bại", swHex(res.getSW()), null);
        }
        statusListener.accept("ĐÃ KÝ RSA XÁC THỰC CỬA");
        return new BridgeResult(200, "{\"signatureHex\":\"" + bytesToHex(res.getData()) + "\"}");
    }

    /** Nạp tiền: PIN được kiểm TRÊN CHIP trước, rồi chip mới nhận lệnh nạp có chữ ký server. */
    /** Nạp: không cần PIN (chip chỉ cần lệnh có chữ ký server – server đã kiểm OTP người thuê). */
    public synchronized BridgeResult credit(String expectedUid, String pin, String payloadHex) {
        BridgeResult v = checkExpectedUid(expectedUid);
        if (v != null) return v;

        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_CREDIT, 0, 0, hexToBytes(payloadHex), 256));
        if (res.getSW() != 0x9000) {
            return err(422, walletError(res.getSW(), "Nạp tiền vào chip thất bại"), swHex(res.getSW()), null);
        }
        BridgeResult r = receipt(res.getData());
        statusListener.accept("NẠP VÍ CHIP (" + activeSlot.cardUid + ") THÀNH CÔNG");
        return r;
    }

    public synchronized BridgeResult debit(String expectedUid, String pin, String payloadHex) {
        BridgeResult v = verifyPin(expectedUid, pin);
        if (v.httpStatus != 200) return v;

        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_PAY_OFFLINE, 0, 0, hexToBytes(payloadHex), 256));
        if (res.getSW() != 0x9000) {
            return err(422, walletError(res.getSW(), "Thanh toán thất bại"), swHex(res.getSW()), null);
        }
        BridgeResult r = receipt(res.getData());
        statusListener.accept("THANH TOÁN VÍ CHIP (" + activeSlot.cardUid + ") THÀNH CÔNG");
        return r;
    }

    // =========================================================================
    // VÙNG DỮ LIỆU OFFLINE + TRẢ BẰNG PIN (máy quẹt dùng khi mất kết nối server)
    // =========================================================================
    /** Server ghi vùng offline (cờ trả bằng PIN, số tủ, hóa đơn chờ trả) – payload có chữ ký server. */
    public synchronized BridgeResult setOffline(String expectedUid, String adminPayloadHex) {
        BridgeResult chk = checkExpectedUid(expectedUid);
        if (chk != null) return chk;
        ResponseAPDU res = tx(new CommandAPDU(CLA, Config.INS_SET_OFFLINE, 0, 0, hexToBytes(adminPayloadHex)));
        if (res.getSW() != 0x9000) return err(422, "Ghi dữ liệu offline vào thẻ bị từ chối", swHex(res.getSW()), null);
        return new BridgeResult(200, "{\"ok\":true}");
    }

    /** Đọc vùng offline (chip kiểm PIN trước). */
    public synchronized BridgeResult getOffline(String expectedUid, String pin) {
        BridgeResult v = verifyPin(expectedUid, pin);
        if (v.httpStatus != 200) return v;
        ResponseAPDU res = tx(new CommandAPDU(CLA, Config.INS_GET_OFFLINE, 0, 0, Config.OFFLINE_MAX));
        if (res.getSW() != 0x9000) return err(422, "Đọc dữ liệu offline thất bại", swHex(res.getSW()), null);
        return new BridgeResult(200, "{\"offlineHex\":\"" + bytesToHex(res.getData()) + "\"}");
    }

    /** Trả bằng PIN không cần server: chip tự kiểm cờ "không OTP", trừ số dư, ký biên lai bằng nonce tự sinh. */
    public synchronized BridgeResult payPin(String expectedUid, String pin, int amount) {
        if (amount <= 0 || amount > Config.MAX_BALANCE) {
            throw new IllegalArgumentException("Số tiền phải từ 1 đến " + Config.MAX_BALANCE);
        }
        BridgeResult v = verifyPin(expectedUid, pin);
        if (v.httpStatus != 200) return v;
        byte[] a = {(byte) (amount >> 8), (byte) amount};
        ResponseAPDU res = tx(new CommandAPDU(CLA, Config.INS_PAY_PIN, 0, 0, a, 256));
        int sw = res.getSW();
        if (sw == (Config.SW_NOT_AUTHORIZED & 0xFFFF)) return err(403, "Thẻ bật OTP thanh toán – mất kết nối server nên không thanh toán được", swHex(sw), null);
        if (sw == 0x6985) return err(422, "Số dư trên chip không đủ", swHex(sw), null);
        if (sw != 0x9000) return err(422, "Thanh toán bằng PIN bị chip từ chối", swHex(sw), null);
        byte[] d = res.getData();
        int bal = ((d[0] & 0xFF) << 8) | (d[1] & 0xFF);
        int counter = ((d[2] & 0xFF) << 8) | (d[3] & 0xFF);
        String nonce = bytesToHex(Arrays.copyOfRange(d, 4, 4 + Config.NONCE_LEN));
        String sig = bytesToHex(Arrays.copyOfRange(d, 4 + Config.NONCE_LEN, d.length));
        statusListener.accept("TRẢ BẰNG PIN (OFFLINE) " + amount + " – " + activeSlot.cardUid);
        return new BridgeResult(200, "{\"balance\":" + bal + ",\"txCounter\":" + counter + ",\"nonceHex\":\"" + nonce
                + "\",\"receiptSignatureHex\":\"" + sig + "\"}");
    }

    public synchronized BridgeResult balance(String expectedUid, String pin) {
        BridgeResult v = verifyPin(expectedUid, pin);
        if (v.httpStatus != 200) return v;

        ResponseAPDU res = tx(
                new CommandAPDU(CLA, Config.INS_GET_BALANCE, 0, 0, 2));
        if (res.getSW() != 0x9000) {
            return err(422, "Đọc số dư thất bại", swHex(res.getSW()), null);
        }
        byte[] d = res.getData();
        short bal = (short) (((d[0] & 0xFF) << 8) | (d[1] & 0xFF));
        return new BridgeResult(200, "{\"balance\":" + bal + "}");
    }

    /** Biên lai chip: balance(2) || txCounter(2) || chữ ký RSA thẻ(128). Server tự kiểm chữ ký. */
    private static BridgeResult receipt(byte[] d) {
        int bal = ((d[0] & 0xFF) << 8) | (d[1] & 0xFF);
        int counter = ((d[2] & 0xFF) << 8) | (d[3] & 0xFF);
        String sig = bytesToHex(Arrays.copyOfRange(d, 4, d.length));
        return new BridgeResult(200, "{\"balance\":" + bal + ",\"txCounter\":" + counter +
                ",\"receiptSignatureHex\":\"" + sig + "\"}");
    }

    private static String walletError(int sw, String fallback) {
        switch (sw) {
            case 0x6985: return "Số dư trên thẻ không đủ";
            case 0x6A84: return "Vượt quá số dư tối đa trên thẻ (30.000)";
            case 0x6988: return "Chữ ký server không hợp lệ (lệnh giả hoặc phát lại)";
            case 0x6982: return "Chưa đủ quyền thực hiện lệnh này trên thẻ";
            case 0x6984: return "Thẻ đã bị KHÓA – liên hệ admin để mở khóa";
            case 0x6A80: return "Dữ liệu gửi xuống thẻ không hợp lệ (số tiền / PIN)";
            case 0x6A88: return "Thiếu nonce từ thẻ – hãy thử lại";
            case 0x6986: return "Chưa xác thực PIN";
            case 0x6A81: return "Thẻ chưa được cấp (chưa cá nhân hóa)";
            default: return fallback;
        }
    }

    // =========================================================================
    // HELPERS (Khớp 100% CardCrypto & CardGatewaySigner bên Spring Boot)
    // =========================================================================
    private BridgeResult checkExpectedUid(String expectedUid) {
        if (activeSlot == null) {
            return err(409, "Chưa có thẻ nào trên đầu đọc", "6985", null);
        }
        if (expectedUid != null && !expectedUid.trim().isEmpty()
                && !activeSlot.cardUid.equalsIgnoreCase(expectedUid.trim())) {
            return err(409, "Thẻ trên đầu đọc (" + activeSlot.cardUid + ") không khớp thẻ yêu cầu (" + expectedUid + ")",
                    "6985", null);
        }
        return null;
    }

    private int getTriesRemaining() {
        ResponseAPDU r = tx(new CommandAPDU(CLA, Config.INS_GET_TRIES, 0, 0, 1));
        return r.getSW() == 0x9000 ? (r.getData()[0] & 0xFF) : 0;
    }

    public static String signGateway(long ts, String method, String path, byte[] body) throws Exception {
        return sign(GATEWAY_SECRET, ts, method, path, body);
    }

    public static String sign(String secret, long ts, String method, String path, byte[] body) throws Exception {
        String canonical = ts + "\n" + method.toUpperCase() + "\n" + path + "\n" + sha256Hex(body);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
    }

    public static String sha256Hex(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return bytesToHex(md.digest(data == null ? new byte[0] : data));
    }

    private static String fingerprint(byte[] mod, byte[] exp) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(stripLeadingZero(mod));
            md.update(stripLeadingZero(exp));
            return bytesToHex(Arrays.copyOf(md.digest(), 8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] stripLeadingZero(byte[] b) {
        int i = 0;
        while (i < b.length - 1 && b[i] == 0) i++;
        return Arrays.copyOfRange(b, i, b.length);
    }

    private static byte[] padTo16(byte[] in) {
        int rem = in.length % 16;
        int pad = rem == 0 ? 0 : (16 - rem);
        byte[] out = new byte[in.length + pad];
        System.arraycopy(in, 0, out, 0, in.length);
        return out;
    }

    public static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02X", b));
        return sb.toString();
    }

    public static byte[] hexToBytes(String hex) {
        if (hex == null || hex.isEmpty()) return new byte[0];
        String s = hex.trim();
        if (s.length() % 2 != 0 || !s.matches("[0-9A-Fa-f]*")) {
            throw new IllegalArgumentException("Chuỗi hex không hợp lệ");
        }
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    /** PIN thẻ: 4–8 chữ số (khớp Config.PIN_MIN_LEN..PIN_MAX_LEN). Sai định dạng => 400, không gửi xuống chip (không mất lượt thử). */
    static String requirePin(String pin, String field) {
        if (pin == null || !pin.matches("[0-9]{" + Config.PIN_MIN_LEN + "," + Config.PIN_MAX_LEN + "}")) {
            throw new IllegalArgumentException(field + " phải gồm " + Config.PIN_MIN_LEN + "–" + Config.PIN_MAX_LEN + " chữ số");
        }
        return pin;
    }

    private static String swHex(int sw) {
        return String.format("%04X", sw);
    }

    private static BridgeResult err(int status, String msg, String sw, Integer tries) {
        StringBuilder sb = new StringBuilder("{\"message\":\"").append(escapeJson(msg)).append("\"");
        if (sw != null) sb.append(",\"sw\":\"").append(sw).append("\"");
        if (tries != null) sb.append(",\"pinTriesRemaining\":").append(tries);
        sb.append("}");
        return new BridgeResult(status, sb.toString());
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }
}