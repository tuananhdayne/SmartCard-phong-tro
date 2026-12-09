package com.example.QLPT.Funsion.landlady.Demo;


import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.Enity.*;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DỮ LIỆU DEMO ĐỂ TEST HIỆU NĂNG (báo cáo / demo với giảng viên)
 *
 *  - seed():  sinh khu trọ, phòng, người thuê, hợp đồng, hóa đơn, thẻ, nhật ký quẹt thẻ, giao dịch ví
 *             cho CHÍNH chủ trọ đang đăng nhập. Gọi lại = xóa bộ demo cũ rồi sinh mới.
 *  - wipe():  xóa toàn bộ dữ liệu demo của chủ trọ này (không đụng dữ liệu thật).
 *  - feed():  danh sách "ảo" rất lớn (không đụng DB) để đo riêng phía app: phân trang vs tải hết,
 *             compute() vs parse trên UI thread, ETag...
 *  - image(): ảnh JPEG độ phân giải lớn (mặc định 1600x1200) để thấy rõ tác dụng memCacheWidth.
 *
 * Nhận diện dữ liệu demo: tên khu trọ bắt đầu "[DEMO] ", email người thuê "demo{landlordId}.xxx@demo.qlpt".
 * Tài khoản người thuê demo đăng nhập được, mật khẩu: 123456.
 */
@Service
@RequiredArgsConstructor
public class DemoDataService {

    public static final String PROPERTY_PREFIX = "[DEMO] ";
    public static final String DEMO_PASSWORD = "123456";

    private final UserRepository userRepository;
    private final PropertyRepository propertyRepository;
    private final RoomRepository roomRepository;
    private final ContractRepository contractRepository;
    private final SmartCardRepository smartCardRepository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    private static final String[] HO = {"Nguyễn", "Trần", "Lê", "Phạm", "Hoàng", "Huỳnh", "Phan", "Vũ", "Võ", "Đặng", "Bùi", "Đỗ", "Hồ", "Ngô", "Dương"};
    private static final String[] DEM = {"Văn", "Thị", "Minh", "Ngọc", "Đức", "Thanh", "Quốc", "Hải", "Gia", "Bảo", "Anh", "Thu"};
    private static final String[] TEN = {"An", "Bình", "Chi", "Dũng", "Giang", "Hà", "Hùng", "Khánh", "Linh", "Long", "Mai", "Nam", "Phúc", "Quân", "Sơn", "Tâm", "Trang", "Tú", "Vy", "Yến"};
    private static final String[] DUONG = {"Nguyễn Trãi", "Lê Lợi", "Trần Phú", "Hai Bà Trưng", "Cầu Giấy", "Xuân Thủy", "Láng Hạ", "Kim Mã", "Giải Phóng", "Tôn Đức Thắng"};
    private static final String[] TIEN_ICH = {"Điều hòa", "Nóng lạnh", "Máy giặt", "Tủ lạnh", "Ban công", "Gác xép", "Wifi", "Chỗ để xe"};

    // =====================================================================
    // SEED
    // =====================================================================
    @Transactional
    public Map<String, Object> seed(int properties, int roomsPerProperty, int months, int logsPerCard) {
        long t0 = System.currentTimeMillis();
        properties = clamp(properties, 1, 100);
        roomsPerProperty = clamp(roomsPerProperty, 1, 100);
        months = clamp(months, 1, 24);
        logsPerCard = clamp(logsPerCard, 0, 300);

        User landlord = currentLandlord();
        Map<String, Object> removed = wipe(landlord);

        Random rnd = new Random(20261120L);
        LocalDateTime now = LocalDateTime.now();
        String hashed = passwordEncoder.encode(DEMO_PASSWORD); // Mã hóa 1 lần dùng chung (BCrypt chậm)

        // 1. Khu trọ
        List<Property> props = new ArrayList<>();
        for (int p = 1; p <= properties; p++) {
            props.add(Property.builder()
                    .landlord(landlord)
                    .name(PROPERTY_PREFIX + "Khu trọ số " + p)
                    .address((10 + rnd.nextInt(400)) + " " + pick(DUONG, rnd) + ", Hà Nội")
                    .description("Khu trọ demo phục vụ đo hiệu năng")
                    .billingDay(5).paymentDeadlineDay(10)
                    .createdAt(now).updatedAt(now)
                    .build());
        }
        props = propertyRepository.saveAll(props);

        // 2. Phòng (~70% đang cho thuê)
        List<Room> rooms = new ArrayList<>();
        for (Property prop : props) {
            for (int r = 0; r < roomsPerProperty; r++) {
                int floor = r / 10 + 1;
                rooms.add(Room.builder()
                        .property(prop)
                        .roomNumber("P" + floor + String.format("%02d", r % 10 + 1))
                        .area(BigDecimal.valueOf(15 + rnd.nextInt(26)))
                        .maxCapacity(1 + rnd.nextInt(4))
                        .basePrice(BigDecimal.valueOf((15 + rnd.nextInt(46)) * 100_000L))
                        .amenities("[\"" + pick(TIEN_ICH, rnd) + "\",\"" + pick(TIEN_ICH, rnd) + "\"]")
                        .status(rnd.nextDouble() < 0.7 ? Enum.RoomStatus.RENTED
                                : (rnd.nextDouble() < 0.1 ? Enum.RoomStatus.MAINTENANCE : Enum.RoomStatus.AVAILABLE))
                        .build());
            }
        }
        rooms = roomRepository.saveAll(rooms);
        List<Room> rented = rooms.stream().filter(r -> r.getStatus() == Enum.RoomStatus.RENTED).toList();

        // 3. Người thuê (qua JPA để họ tên/SĐT/CCCD được mã hóa AES như dữ liệu thật)
        List<User> tenants = new ArrayList<>();
        for (int i = 0; i < rented.size(); i++) {
            tenants.add(User.builder()
                    .email(emailPrefix(landlord) + String.format("t%04d", i + 1) + "@demo.qlpt")
                    .password(hashed)
                    .fullName(pick(HO, rnd) + " " + pick(DEM, rnd) + " " + pick(TEN, rnd))
                    .phoneNumber("09" + String.format("%08d", rnd.nextInt(100_000_000)))
                    .identityNumber("0" + String.format("%011d", Math.abs(rnd.nextLong()) % 100_000_000_000L))
                    .role(Enum.Role.TENANT).status(Enum.UserStatus.ACTIVE)
                    .createdAt(now).updatedAt(now)
                    .build());
        }
        tenants = userRepository.saveAll(tenants);

        // 4. Hợp đồng
        List<Contract> contracts = new ArrayList<>();
        for (int i = 0; i < rented.size(); i++) {
            Room room = rented.get(i);
            LocalDate start = LocalDate.now().minusMonths(months).withDayOfMonth(1);
            contracts.add(Contract.builder()
                    .room(room).tenant(tenants.get(i))
                    .startDate(start).endDate(start.plusYears(2))
                    .depositAmount(room.getBasePrice())
                    .depositStatus(Enum.DepositStatus.PAID)
                    .status(Enum.ContractStatus.ACTIVE)
                    .createdAt(now).updatedAt(now)
                    .build());
        }
        contracts = contractRepository.saveAll(contracts);

        // 5. Thẻ thông minh (khóa công khai giả – chỉ để hiển thị danh sách)
        List<SmartCard> cards = new ArrayList<>();
        for (int i = 0; i < contracts.size(); i++) {
            Contract c = contracts.get(i);
            cards.add(SmartCard.builder()
                    .cardUid(UUID.randomUUID().toString().replace("-", ""))
                    .tenant(c.getTenant()).room(c.getRoom()).contract(c)
                    .holderName(c.getTenant().getFullName())
                    .roomNumber(c.getRoom().getRoomNumber())
                    .issuedDate(c.getStartDate()).expiryDate(c.getEndDate())
                    .publicKeyModulus("00").publicKeyExponent("010001")
                    .status(rnd.nextDouble() < 0.06 ? Enum.CardStatus.LOCKED : Enum.CardStatus.ACTIVE)
                    .lastKnownBalance(rnd.nextInt(500) * 1000)
                    .lastSeenAt(now.minusMinutes(rnd.nextInt(60 * 24 * 7)))
                    .build());
        }
        cards = smartCardRepository.saveAll(cards);

        // 6. Hóa đơn: JDBC batch (nhanh hơn JPA hàng chục lần với IDENTITY)
        List<Object[]> invoiceRows = new ArrayList<>();
        for (Contract c : contracts) {
            BigDecimal base = c.getRoom().getBasePrice();
            for (int m = months; m >= 1; m--) {
                LocalDate cycle = LocalDate.now().minusMonths(m - 1);
                BigDecimal service = BigDecimal.valueOf((200 + rnd.nextInt(600)) * 1000L);
                BigDecimal total = base.add(service);
                boolean paid = m > 1 || rnd.nextDouble() < 0.5;
                invoiceRows.add(new Object[]{
                        c.getId(), String.format("%02d-%d", cycle.getMonthValue(), cycle.getYear()),
                        base, service, BigDecimal.ZERO, BigDecimal.ZERO, total, paid ? total : BigDecimal.ZERO,
                        java.sql.Date.valueOf(cycle.withDayOfMonth(10)),
                        "DM" + landlord.getId() + "C" + c.getId() + "M" + m,
                        paid ? "PAID" : "UNPAID", Timestamp.valueOf(now), Timestamp.valueOf(now)});
            }
        }
        jdbc.batchUpdate("INSERT INTO invoices(contract_id, billing_cycle, room_amount, service_amount, discount_amount, "
                + "surcharge_amount, total_amount, paid_amount, due_date, payment_code, status, created_at, updated_at) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)", invoiceRows);

        // 7. Nhật ký quẹt thẻ + giao dịch ví
        Enum.CardAccessAction[] actions = Enum.CardAccessAction.values();
        List<Object[]> logRows = new ArrayList<>();
        List<Object[]> txRows = new ArrayList<>();
        for (SmartCard card : cards) {
            Long tenantId = card.getTenant().getId();
            for (int k = 0; k < logsPerCard; k++) {
                boolean granted = rnd.nextDouble() > 0.04;
                logRows.add(new Object[]{card.getId(), tenantId, actions[rnd.nextInt(actions.length)].name(),
                        "GATE-" + (1 + rnd.nextInt(4)), granted, granted ? null : "PIN sai", null,
                        Timestamp.valueOf(now.minusMinutes(rnd.nextInt(60 * 24 * 30 * months)))});
            }
            int balance = 0;
            for (int k = 0; k < logsPerCard / 3; k++) {
                boolean credit = balance < 50_000 || rnd.nextBoolean();
                int amount = (1 + rnd.nextInt(20)) * 5_000;
                if (!credit) amount = Math.min(amount, balance);
                balance += credit ? amount : -amount;
                txRows.add(new Object[]{card.getId(), tenantId, credit ? "CREDIT" : "DEBIT", amount, balance,
                        String.format("%032x", rnd.nextLong() & Long.MAX_VALUE), true,
                        credit ? "Nạp tiền (demo)" : "Thanh toán dịch vụ (demo)", landlord.getEmail(),
                        Timestamp.valueOf(now.minusMinutes(rnd.nextInt(60 * 24 * 30 * months)))});
            }
        }
        jdbc.batchUpdate("INSERT INTO card_access_logs(card_id, tenant_id, action, device_id, granted, reason, note, created_at) "
                + "VALUES (?,?,?,?,?,?,?,?)", logRows);
        jdbc.batchUpdate("INSERT INTO card_transactions(card_id, tenant_id, type, amount, balance_after, receipt_mac, mac_valid, "
                + "description, performed_by, created_at) VALUES (?,?,?,?,?,?,?,?,?,?)", txRows);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("properties", props.size());
        res.put("rooms", rooms.size());
        res.put("tenants", tenants.size());
        res.put("contracts", contracts.size());
        res.put("invoices", invoiceRows.size());
        res.put("cards", cards.size());
        res.put("accessLogs", logRows.size());
        res.put("transactions", txRows.size());
        res.put("removedBefore", removed);
        res.put("tenantLoginExample", tenants.isEmpty() ? null : tenants.get(0).getEmail());
        res.put("tenantPassword", DEMO_PASSWORD);
        res.put("elapsedMs", System.currentTimeMillis() - t0);
        return res;
    }

    // =====================================================================
    // WIPE
    // =====================================================================
    @Transactional
    public Map<String, Object> wipe() {
        return wipe(currentLandlord());
    }

    private Map<String, Object> wipe(User landlord) {
        String rooms = "SELECT r.id FROM rooms r JOIN properties p ON p.id = r.property_id "
                + "WHERE p.landlord_id = ? AND p.name LIKE '[DEMO] %'";
        String contracts = "SELECT id FROM contracts WHERE room_id IN (" + rooms + ")";
        String invoices = "SELECT id FROM invoices WHERE contract_id IN (" + contracts + ")";
        String cards = "SELECT id FROM smart_cards WHERE room_id IN (" + rooms + ")";
        String users = demoUserIds(landlord); // email đã mã hóa => không LIKE trong SQL được, lọc trong Java
        Long id = landlord.getId();

        Map<String, Object> out = new LinkedHashMap<>();
        // Thứ tự: bảng con trước, bảng cha sau
        // Bảng thêm sau (đồ dùng chung, tủ đồ): SharedItemService.list() tự tạo đồ cho MỌI khu khi mở màn
        // "Đồ dùng chung" => thiếu các dòng này thì xóa khu/thẻ demo lỗi khóa ngoại.
        String demoProps = "SELECT id FROM properties WHERE landlord_id = ? AND name LIKE '[DEMO] %'";
        jdbc.update("DELETE FROM item_loans WHERE card_id IN (" + cards + ")", id);
        jdbc.update("DELETE FROM item_loans WHERE item_id IN (SELECT id FROM shared_items WHERE property_id IN (" + demoProps + "))", id);
        jdbc.update("DELETE FROM shared_items WHERE property_id IN (" + demoProps + ")", id);
        jdbc.update("DELETE FROM parcel_lockers WHERE property_id IN (" + demoProps + ")", id);
        out.put("accessLogs", jdbc.update("DELETE FROM card_access_logs WHERE card_id IN (" + cards + ")", id));
        out.put("transactions", jdbc.update("DELETE FROM card_transactions WHERE card_id IN (" + cards + ")", id));
        out.put("cards", jdbc.update("DELETE FROM smart_cards WHERE room_id IN (" + rooms + ")", id));
        jdbc.update("DELETE FROM payments WHERE invoice_id IN (" + invoices + ")", id);
        jdbc.update("DELETE FROM invoice_details WHERE invoice_id IN (" + invoices + ")", id);
        out.put("invoices", jdbc.update("DELETE FROM invoices WHERE contract_id IN (" + contracts + ")", id));
        jdbc.update("DELETE FROM roommates WHERE contract_id IN (" + contracts + ")", id);
        jdbc.update("DELETE FROM contract_histories WHERE contract_id IN (" + contracts + ")", id);
        out.put("contracts", jdbc.update("DELETE FROM contracts WHERE room_id IN (" + rooms + ")", id));
        jdbc.update("DELETE FROM utility_readings WHERE room_id IN (" + rooms + ")", id);
        jdbc.update("DELETE FROM room_services WHERE room_id IN (" + rooms + ")", id);
        jdbc.update("DELETE FROM room_status_histories WHERE room_id IN (" + rooms + ")", id);
        jdbc.update("DELETE FROM tenant_histories WHERE room_id IN (" + rooms + ")", id);
        jdbc.update("DELETE FROM incidents WHERE room_id IN (" + rooms + ")", id);
        out.put("rooms", jdbc.update("DELETE FROM rooms WHERE id IN (" + rooms + ")", id));
        out.put("properties", jdbc.update("DELETE FROM properties WHERE landlord_id = ? AND name LIKE '[DEMO] %'", id));
        jdbc.update("DELETE FROM parcel_lockers WHERE tenant_id IN (" + users + ")");
        jdbc.update("DELETE FROM notifications WHERE user_id IN (" + users + ")");
        jdbc.update("DELETE FROM tenant_profiles WHERE user_id IN (" + users + ")");
        jdbc.update("DELETE FROM system_audit_logs WHERE user_id IN (" + users + ")");
        out.put("tenants", jdbc.update("DELETE FROM users WHERE id IN (" + users + ")"));
        return out;
    }

    public Map<String, Object> stats() {
        User landlord = currentLandlord();
        String rooms = "SELECT r.id FROM rooms r JOIN properties p ON p.id = r.property_id "
                + "WHERE p.landlord_id = ? AND p.name LIKE '[DEMO] %'";
        Long id = landlord.getId();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("properties", count("SELECT COUNT(*) FROM properties WHERE landlord_id = ? AND name LIKE '[DEMO] %'", id));
        out.put("rooms", count("SELECT COUNT(*) FROM (" + rooms + ") x", id));
        out.put("tenants", (long) demoUserIdList(landlord).size());
        out.put("invoices", count("SELECT COUNT(*) FROM invoices WHERE contract_id IN (SELECT id FROM contracts WHERE room_id IN (" + rooms + "))", id));
        out.put("cards", count("SELECT COUNT(*) FROM smart_cards WHERE room_id IN (" + rooms + ")", id));
        out.put("accessLogs", count("SELECT COUNT(*) FROM card_access_logs WHERE card_id IN (SELECT id FROM smart_cards WHERE room_id IN (" + rooms + "))", id));
        out.put("transactions", count("SELECT COUNT(*) FROM card_transactions WHERE card_id IN (SELECT id FROM smart_cards WHERE room_id IN (" + rooms + "))", id));
        return out;
    }

    // =====================================================================
    // FEED "ẢO" (không đụng DB) – đo riêng hiệu năng phía app
    // =====================================================================
    public Map<String, Object> feed(int page, int size, int total) {
        total = clamp(total, 1, 50_000);
        boolean all = size <= 0;
        if (all) { page = 0; size = total; }
        size = clamp(size, 1, 50_000);
        int from = (int) Math.min((long) Math.max(0, page) * size, total); // long: tránh tràn số khi page lớn
        int to = Math.min(from + size, total);

        List<Map<String, Object>> items = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) items.add(feedItem(i));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("items", items);
        res.put("page", page);
        res.put("hasNext", to < total);
        res.put("total", total);
        return res;
    }

    private Map<String, Object> feedItem(int i) {
        Random r = new Random(i * 7919L);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i + 1);
        m.put("title", pick(HO, r) + " " + pick(DEM, r) + " " + pick(TEN, r));
        m.put("room", "Khu " + (i / 50 + 1) + " · P" + (i % 50 + 101));
        m.put("amount", (15 + r.nextInt(46)) * 100_000L);
        m.put("status", r.nextDouble() < 0.7 ? "PAID" : "UNPAID");
        m.put("area", 15 + r.nextInt(26));
        m.put("createdAt", LocalDateTime.now().minusMinutes(i * 13L).withNano(0).toString());
        m.put("imageUrl", "/api/landlord/demo/img/" + (i + 1));
        m.put("tags", List.of(pick(TIEN_ICH, r), pick(TIEN_ICH, r), pick(TIEN_ICH, r)));
        m.put("description", "Phòng " + (15 + r.nextInt(26)) + "m², " + pick(TIEN_ICH, r).toLowerCase()
                + ", gần đường " + pick(DUONG, r) + ". Dữ liệu demo dùng để đo FPS, RAM và thời gian parse JSON.");
        return m;
    }

    // =====================================================================
    // ẢNH LỚN (JPEG) – mỗi id 1 URL riêng, nội dung lấy từ 24 mẫu đã vẽ sẵn
    // =====================================================================
    private final Map<Integer, byte[]> imageCache = new ConcurrentHashMap<>();

    public byte[] image(int id, int width) {
        // Làm tròn về bội 200 => cache tối đa 24 mẫu x 12 cỡ = 288 ảnh (trước: ~52.000 key, quét width là đầy RAM)
        width = clamp(Math.round(width / 200f) * 200, 200, 2400);
        int w = width, h = width * 3 / 4, variant = Math.floorMod(id, 24);
        return imageCache.computeIfAbsent(variant * 10_000 + width, k -> render(variant, w, h));
    }

    private byte[] render(int variant, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        float hue = variant / 24f;
        g.setPaint(new GradientPaint(0, 0, Color.getHSBColor(hue, 0.55f, 0.95f), w, h, Color.getHSBColor(hue + 0.3f, 0.7f, 0.55f)));
        g.fillRect(0, 0, w, h);
        Random r = new Random(variant);
        for (int i = 0; i < 40; i++) { // Nhiều chi tiết -> JPEG nặng như ảnh chụp thật
            g.setColor(new Color(r.nextInt(256), r.nextInt(256), r.nextInt(256), 90));
            int s = 40 + r.nextInt(w / 4);
            g.fillOval(r.nextInt(w), r.nextInt(h), s, s);
        }
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, w / 10));
        g.drawString("DEMO " + (variant + 1), w / 12, h / 2);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, w / 30));
        g.drawString(w + " x " + h + " px", w / 12, h / 2 + w / 14);
        g.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "jpg", out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Không tạo được ảnh demo", e);
        }
    }

    // =====================================================================
    private User currentLandlord() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Không xác định được chủ trọ"));
    }

    private static String emailPrefix(User landlord) {
        return "demo" + landlord.getId() + ".";
    }

    /** Id khách demo của chủ trọ: email dạng {prefix}tNNNN@demo.qlpt (email mã hóa => lọc sau khi giải mã). */
    private List<Long> demoUserIdList(User landlord) {
        String prefix = emailPrefix(landlord);
        return userRepository.findAll().stream()
                .filter(u -> u.getEmail() != null && u.getEmail().startsWith(prefix) && u.getEmail().endsWith("@demo.qlpt"))
                .map(User::getId).collect(java.util.stream.Collectors.toList());
    }

    private String demoUserIds(User landlord) {
        List<Long> ids = demoUserIdList(landlord);
        return ids.isEmpty() ? "-1" : ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    private long count(String sql, Object arg) {
        Long n = jdbc.queryForObject(sql, Long.class, arg);
        return n == null ? 0 : n;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static String pick(String[] arr, Random r) {
        return arr[r.nextInt(arr.length)];
    }
}
