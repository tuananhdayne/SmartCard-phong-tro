package main;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * THẺ CỨNG – 1 cửa sổ = 1 thẻ vật lý (file the_N.the). Chạy: the_1_<UID>.bat, the_2_<UID>.bat, the_3_<UID>.bat.
 *
 * Thẻ KHÔNG nói chuyện với server. Thẻ chỉ có 2 việc giống thẻ thật: CẮM vào khe đầu đọc của cây quẹt,
 * và RÚT ra. Mọi thứ còn lại (nhập PIN, cấp thẻ, mở cổng, nạp tiền…) đều do cây quẹt + server làm
 * qua đầu đọc. Dữ liệu chip nằm trong file của thẻ, đầu đọc ghi lại sau mỗi lệnh => tắt mở vẫn còn.
 */
public class TheCung extends JFrame {

    private static final String READER = System.getProperty("bridge.reader.url", "http://localhost:8088");

    private final Path file;
    private final String ten;
    private String uid = "";
    private String trangThai = "";      // BLANK / PERSONALIZED
    private boolean trongCay;           // thẻ này đang nằm trong khe đầu đọc
    private String khe = "";            // mô tả khe đầu đọc
    private boolean cayBat;
    private final JButton btnCam = nut("CẮM VÀO CÂY", new Color(0, 150, 90));
    private final JButton btnRut = nut("RÚT THẺ RA", new Color(170, 60, 60));
    private final JPanel ve;

    public TheCung(Path file) {
        this.file = file;
        this.ten = KhoThe.ten(file);
        setTitle("Thẻ cứng " + ten.toUpperCase());
        setSize(430, 330);
        setResizable(false);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        docFile();

        ve = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                veThe((Graphics2D) g.create(), getWidth(), getHeight());
            }
        };
        ve.setOpaque(false);

        JPanel nuts = new JPanel(new GridLayout(1, 2, 10, 0));
        nuts.setOpaque(false);
        nuts.add(btnCam);
        nuts.add(btnRut);
        btnCam.addActionListener(e -> cam());
        btnRut.addActionListener(e -> rut());

        JPanel root = new JPanel(new BorderLayout(10, 12));
        root.setBackground(new Color(24, 26, 32));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));
        root.add(ve, BorderLayout.CENTER);
        root.add(nuts, BorderLayout.SOUTH);
        add(root);

        new Timer(1000, e -> capNhat()).start();
        capNhat();
    }

    private void docFile() {
        try {
            String[] t = KhoThe.docNhan(file);
            uid = t[0];
            trangThai = t[1];
        } catch (Exception e) {
            uid = "(file thẻ hỏng: " + e.getMessage() + ")";
        }
    }

    /** Hỏi đầu đọc của cây: khe đang có thẻ nào. */
    private void capNhat() {
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return goi("/bridge/status", "{}");
            }

            @Override
            protected void done() {
                try {
                    String r = get();
                    cayBat = true;
                    boolean coThe = r.contains("\"cardPresent\":true");
                    String dangCam = CardBridgeServer.getStr(r, "cardUid");
                    trongCay = coThe && dangCam.equals(uid);
                    khe = !coThe ? "Khe đầu đọc trống"
                            : trongCay ? "ĐANG NẰM TRONG CÂY QUẸT"
                            : "Khe đang có thẻ khác (" + CardBridgeServer.getStr(r, "cardName") + ")";
                    if (trongCay) docFile();   // đầu đọc vừa ghi lại chip => đọc trạng thái mới
                } catch (Exception ex) {
                    cayBat = false;
                    trongCay = false;
                    khe = "Cây quẹt chưa bật (đầu đọc :8088) – chạy chay_may_quet.bat";
                }
                btnCam.setEnabled(cayBat && !trongCay);
                btnRut.setEnabled(trongCay);
                ve.repaint();
            }
        }.execute();
    }

    private void cam() {
        String body = "{\"file\":\"" + file.toAbsolutePath().toString().replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
        hanhDong(() -> goi("/bridge/reader/insert-file", body));
    }

    private void rut() {
        hanhDong(() -> goi("/bridge/reader/eject", "{}"));
    }

    private interface Goi { String chay() throws Exception; }

    private void hanhDong(Goi g) {
        btnCam.setEnabled(false);
        btnRut.setEnabled(false);
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception { return g.chay(); }

            @Override
            protected void done() {
                try {
                    get();
                } catch (Exception ex) {
                    String m = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
                    JOptionPane.showMessageDialog(TheCung.this, m, "Thẻ " + ten, JOptionPane.WARNING_MESSAGE);
                }
                capNhat();
            }
        }.execute();
    }

    /** POST tới đầu đọc của cây, ký HMAC như mọi lệnh tới đầu đọc. */
    private static String goi(String path, String json) throws Exception {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        long ts = System.currentTimeMillis();
        HttpURLConnection c = (HttpURLConnection) new URL(READER + path).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(1500);
        c.setReadTimeout(5000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        c.setRequestProperty("X-Gateway-Id", "THE-CUNG");
        c.setRequestProperty("X-Gateway-Timestamp", String.valueOf(ts));
        c.setRequestProperty("X-Gateway-Signature", CardService.signGateway(ts, "POST", path, body));
        try (OutputStream os = c.getOutputStream()) { os.write(body); }
        int code = c.getResponseCode();
        InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while (is != null && (n = is.read(buf)) > 0) b.write(buf, 0, n);
        String r = new String(b.toByteArray(), StandardCharsets.UTF_8);
        if (code >= 400) {
            String m = CardBridgeServer.getStr(r, "message");
            throw new IllegalStateException(m.isEmpty() ? r : m);
        }
        return r;
    }

    private void veThe(Graphics2D g2, int w, int h) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setPaint(new GradientPaint(0, 0, new Color(30, 58, 110), w, h, new Color(15, 28, 56)));
        g2.fill(new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 26, 26));
        g2.setStroke(new BasicStroke(trongCay ? 3.5f : 1.5f));
        g2.setColor(trongCay ? new Color(60, 255, 150) : new Color(90, 130, 200, 140));
        g2.draw(new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 26, 26));

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Arial", Font.BOLD, 15));
        g2.drawString("SMART CARD KHU TRỌ", 20, 32);
        g2.setColor(new Color(255, 215, 120));
        g2.setFont(new Font("Arial", Font.BOLD, 30));
        String nhan = ten.toUpperCase().replace('_', ' ');
        g2.drawString(nhan, w - 24 - g2.getFontMetrics().stringWidth(nhan), 40);

        g2.setColor(new Color(225, 185, 75));
        g2.fillRoundRect(22, 58, 52, 38, 8, 8);
        g2.setColor(new Color(140, 105, 30));
        g2.drawRoundRect(22, 58, 52, 38, 8, 8);
        g2.drawLine(22, 71, 74, 71);
        g2.drawLine(22, 83, 74, 83);
        g2.drawLine(40, 58, 40, 96);
        g2.drawLine(56, 58, 56, 96);

        g2.setColor(new Color(210, 225, 250));
        g2.setFont(new Font("Consolas", Font.BOLD, 14));
        g2.drawString("UID: " + uid, 22, 126);
        g2.setFont(new Font("Arial", Font.PLAIN, 13));
        g2.drawString("PERSONALIZED".equals(trangThai) ? "Đã được server cấp (đã cá nhân hóa)"
                : "BLANK".equals(trangThai) ? "Thẻ TRẮNG – cắm vào cây để chủ trọ cấp"
                : "LOCKED".equals(trangThai) ? "THẺ BỊ KHÓA (ghi trong chip) – chỉ admin mở được" : "", 22, 148);

        g2.setColor(trongCay ? new Color(60, 255, 150) : cayBat ? new Color(0, 190, 255) : new Color(255, 120, 120));
        g2.fillOval(22, h - 30, 11, 11);
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Arial", Font.BOLD, 12));
        g2.drawString(khe, 40, h - 20);
        g2.dispose();
    }

    private static JButton nut(String text, Color bg) {
        JButton b = new JButton(text);
        b.setFont(new Font("Arial", Font.BOLD, 14));
        b.setPreferredSize(new Dimension(0, 44));
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setOpaque(true);
        return b;
    }

    public static void main(String[] args) throws Exception {
        String f = args.length > 0 ? args[0] : System.getProperty("bridge.card.file", "");
        if (f.isEmpty()) throw new IllegalArgumentException("Thiếu file thẻ: -Dbridge.card.file=...\\the_1.the");
        Path p = Paths.get(f).toAbsolutePath();
        if (!java.nio.file.Files.exists(p)) {
            System.out.println("Chưa có thẻ " + p + " – sản xuất thẻ trắng mới: UID " + CardService.sanXuatThe(p));
        }
        SwingUtilities.invokeLater(() -> new TheCung(p).setVisible(true));
    }
}
