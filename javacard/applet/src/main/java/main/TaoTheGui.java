package main;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/**
 * MÀN TẠO THẺ (the/tao_the.bat): "sản xuất" 1 thẻ cứng mới = 1 file chip (the/chip/TEN.the, cặp khóa RSA riêng
 * sinh trên chip) + 1 file TEN_UID.bat (vd the_1_186210191C96CA27.bat) để mở đúng thẻ đó. Thẻ ra lò là thẻ TRẮNG: cắm vào cây quẹt để chủ trọ cấp.
 * Màn này KHÔNG nói chuyện với server.
 */
public class TaoTheGui extends JFrame {

    private final Path khoThe;
    private final Path thuMucBat;
    private final JTextField txtTen = new JTextField();
    private final DefaultTableModel bang = new DefaultTableModel(new Object[] {"Thẻ", "UID", "Trạng thái", "File chạy"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable tbl = new JTable(bang);

    public TaoTheGui(Path khoThe, Path thuMucBat) {
        this.khoThe = khoThe;
        this.thuMucBat = thuMucBat;
        setTitle("TẠO THẺ CỨNG – kho " + khoThe);
        setSize(640, 420);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JButton btnTao = new JButton("TẠO THẺ");
        btnTao.setFont(new Font("Arial", Font.BOLD, 14));
        btnTao.setBackground(new Color(0, 150, 90));
        btnTao.setForeground(Color.WHITE);
        btnTao.setOpaque(true);
        btnTao.setBorderPainted(false);
        btnTao.addActionListener(e -> tao());
        txtTen.addActionListener(e -> tao());
        txtTen.setFont(new Font("Consolas", Font.BOLD, 15));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.add(new JLabel("Tên thẻ:"), BorderLayout.WEST);
        top.add(txtTen, BorderLayout.CENTER);
        top.add(btnTao, BorderLayout.EAST);

        JButton btnMo = new JButton("Mở thẻ đã chọn");
        btnMo.addActionListener(e -> moThe());
        JLabel goiY = new JLabel("<html>Thẻ mới là thẻ <b>TRẮNG</b> (PIN sản xuất 2703). Mở thẻ → <b>Cắm vào cây</b> → chủ trọ bấm "
                + "<b>Cấp thẻ</b> trên app.</html>");
        JPanel bot = new JPanel(new BorderLayout(8, 0));
        bot.add(goiY, BorderLayout.CENTER);
        bot.add(btnMo, BorderLayout.EAST);

        tbl.setRowHeight(24);
        tbl.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) moThe();
            }
        });

        JPanel root = new JPanel(new BorderLayout(8, 10));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));
        root.add(top, BorderLayout.NORTH);
        root.add(new JScrollPane(tbl), BorderLayout.CENTER);
        root.add(bot, BorderLayout.SOUTH);
        add(root);
        napDanhSach();
    }

    /** Tên gợi ý tiếp theo: the_4, the_5… */
    private String tenTiepTheo() {
        for (int i = 1; ; i++) {
            if (!Files.exists(khoThe.resolve("the_" + i + ".the"))) return "the_" + i;
        }
    }

    private void napDanhSach() {
        bang.setRowCount(0);
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(khoThe)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(khoThe, "*.the")) {
                ds.forEach(files::add);
            } catch (IOException ignored) {
                // thư mục chưa đọc được
            }
        }
        files.sort(null);
        for (Path f : files) {
            String ten = KhoThe.ten(f);
            String uid, st;
            try {
                String[] n = KhoThe.docNhan(f);
                uid = n[0];
                st = "PERSONALIZED".equals(n[1]) ? "Đã cấp" : "BLANK".equals(n[1]) ? "Trắng" : "LOCKED".equals(n[1]) ? "BỊ KHÓA" : n[1];
            } catch (Exception e) {
                uid = "(hỏng)";
                st = "";
            }
            Path bat = uid.startsWith("(") ? thuMucBat.resolve(ten + ".bat") : doiTenBatCu(ten, uid);
            bang.addRow(new Object[] {ten, uid, st, Files.exists(bat) ? bat.getFileName().toString() : "(chưa có)"});
        }
        txtTen.setText(tenTiepTheo());
        txtTen.selectAll();
    }

    private void tao() {
        String ten = txtTen.getText().trim();
        if (!ten.matches("[A-Za-z0-9_-]{1,30}")) {
            JOptionPane.showMessageDialog(this, "Tên thẻ chỉ gồm chữ không dấu, số, _ hoặc - (tối đa 30 ký tự)");
            return;
        }
        Path f = khoThe.resolve(ten + ".the");
        if (Files.exists(f)) {
            JOptionPane.showMessageDialog(this, "Đã có thẻ " + ten + " – chọn tên khác");
            return;
        }
        try {
            String uid = CardService.sanXuatThe(f);
            Path bat = taoBat(ten, uid);
            napDanhSach();
            int chon = JOptionPane.showConfirmDialog(this, "Đã tạo thẻ " + ten + "\nUID: " + uid + "\nFile chạy: " + bat
                    + "\n\nMở thẻ này luôn?", "Tạo thẻ", JOptionPane.YES_NO_OPTION);
            if (chon == JOptionPane.YES_OPTION) moThe(ten);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Không tạo được thẻ: " + e.getMessage());
        }
    }

    /** Tên file chạy thẻ: TEN_UID.bat (vd the_1_186210191C96CA27.bat). Thẻ đặt tên đúng bằng UID thì chỉ UID.bat. */
    static String tenBat(String ten, String uid) {
        return (ten.equalsIgnoreCase(uid) ? uid : ten + "_" + uid) + ".bat";
    }

    /** Thẻ còn file chạy kiểu cũ TEN.bat => tạo TEN_UID.bat thay thế rồi xóa file cũ. Trả về file chạy hiện tại. */
    private Path doiTenBatCu(String ten, String uid) {
        Path moi = thuMucBat.resolve(tenBat(ten, uid));
        Path cu = thuMucBat.resolve(ten + ".bat");
        if (!Files.exists(moi) && Files.exists(cu) && !cu.equals(moi)) {
            try {
                taoBat(ten, uid);
                Files.delete(cu);
            } catch (IOException e) {
                return cu;
            }
        }
        return moi;
    }

    /** File TEN_UID.bat cạnh tao_the.bat (thư mục the/): chạy đúng thẻ này qua he_thong/mo_the.bat. */
    private Path taoBat(String ten, String uid) throws IOException {
        Path bat = thuMucBat.resolve(tenBat(ten, uid));
        String noiDung = "@echo off\r\n"
                + "rem THE CUNG " + ten + " - UID " + uid + ". Chip luu tai the/chip/" + ten + ".the\r\n"
                + "call \"%~dp0he_thong\\mo_the.bat\" " + ten + "\r\n";
        Files.write(bat, noiDung.getBytes(StandardCharsets.US_ASCII));
        return bat;
    }

    private void moThe() {
        int r = tbl.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Chọn 1 thẻ trong danh sách");
            return;
        }
        moThe(bang.getValueAt(r, 0).toString());
    }

    /** Mở cửa sổ thẻ cứng (cùng tiến trình – đóng màn tạo thẻ thì thẻ vẫn mở riêng qua file .bat). */
    private void moThe(String ten) {
        Path f = khoThe.resolve(ten + ".the");
        TheCung w = new TheCung(f);
        w.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        w.setLocationByPlatform(true);
        w.setVisible(true);
    }

    public static void main(String[] args) {
        Path kho = Paths.get(System.getProperty("bridge.card.dir", "the_ao")).toAbsolutePath();
        Path bat = Paths.get(System.getProperty("bridge.bat.dir", ".")).toAbsolutePath();
        SwingUtilities.invokeLater(() -> new TaoTheGui(kho, bat).setVisible(true));
    }
}
