package com.example.QLPT.Config.Media;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;

/**
 * LƯU TRỮ ẢNH THẺ (tối ưu bộ nhớ server + băng thông app)
 *  - Ảnh gốc upload bị thu nhỏ về tối đa 800px, JPEG q=0.8 trước khi lưu (vài chục KB thay vì vài MB).
 *  - Ảnh lưu ở thư mục RIÊNG "storage/" (KHÔNG nằm trong /uploads/** public) => chỉ trả qua API có JWT.
 *  - Bản ghi lên chip: nén còn <= 3056 byte (giới hạn 3072 của applet, chừa đệm AES 16 byte).
 */
@Service
public class MediaStorageService {

    public static final int CARD_IMAGE_MAX_BYTES = 3056;
    private static final int SERVER_MAX_EDGE = 800;
    private static final long MAX_UPLOAD_BYTES = 8L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/jpg");

    private final Path root;

    public MediaStorageService(@Value("${app.media.storage-dir:storage}") String storageDir) {
        this.root = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    /** Đọc + kiểm tra ảnh upload (giải mã thật bằng ImageIO, không tin Content-Type). */
    public BufferedImage readUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Bắt buộc phải có ảnh chân dung để ghi lên thẻ");
        if (file.getSize() > MAX_UPLOAD_BYTES) throw new IllegalArgumentException("Ảnh tối đa 8MB");
        if (!loaiChoPhep(file.getContentType())) {
            throw new IllegalArgumentException("Chỉ nhận ảnh JPEG/PNG/WEBP");
        }
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(file.getBytes()));
            if (img == null) throw new IllegalArgumentException("File không phải ảnh hợp lệ");
            return toRgb(img);
        } catch (IOException e) {
            throw new IllegalArgumentException("Không đọc được ảnh: " + e.getMessage());
        }
    }

    /**
     * Content-Type do client tự khai, chỉ dùng để loại sớm file rõ ràng không phải ảnh (vd application/pdf).
     * Rỗng / application/octet-stream = client không biết loại (Dart http MultipartFile.fromBytes mặc định
     * gửi octet-stream) => cho qua, ImageIO giải mã thật sẽ quyết định.
     */
    static boolean loaiChoPhep(String contentType) {
        if (contentType == null || contentType.isBlank()) return true;
        String t = contentType.toLowerCase().split(";")[0].trim();
        return t.equals("application/octet-stream") || ALLOWED_TYPES.contains(t);
    }

    /** Mã hóa lại thành JPEG (cạnh dài <= maxEdge): bỏ mọi dữ liệu lạ nhét trong file gốc, chỉ giữ điểm ảnh. */
    public byte[] reencodeJpeg(BufferedImage img, int maxEdge) {
        return jpeg(scale(img, maxEdge), 0.85f);
    }

    /** Lưu bản server (<= 800px). Trả về đường dẫn tương đối để lưu DB. */
    public String saveCardPhoto(Long cardId, int version, BufferedImage img) {
        try {
            Path dir = root.resolve("cards").resolve(String.valueOf(cardId));
            Files.createDirectories(dir);
            Path file = dir.resolve("v" + version + ".jpg");
            Files.write(file, jpeg(scale(img, SERVER_MAX_EDGE), 0.8f));
            // Xóa các phiên bản cũ => mỗi thẻ chỉ giữ 1 file
            try (var files = Files.list(dir)) {
                files.filter(p -> !p.equals(file)).forEach(this::deleteQuietly);
            }
            return root.relativize(file).toString().replace('\\', '/');
        } catch (IOException e) {
            throw new IllegalStateException("Không lưu được ảnh: " + e.getMessage());
        }
    }

    /** Ảnh gửi dạng Base64 (form thêm/sửa người thuê). Cho phép tiền tố "data:image/...;base64,". */
    public BufferedImage readBase64(String base64) {
        if (base64 == null || base64.isBlank()) throw new IllegalArgumentException("Bắt buộc phải có ảnh chân dung (ảnh này được ghi lên thẻ)");
        String b64 = base64.contains(",") ? base64.substring(base64.indexOf(',') + 1) : base64;
        byte[] bytes;
        try {
            bytes = java.util.Base64.getMimeDecoder().decode(b64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Ảnh chân dung không hợp lệ");
        }
        if (bytes.length > MAX_UPLOAD_BYTES) throw new IllegalArgumentException("Ảnh tối đa 8MB");
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img == null) throw new IllegalArgumentException("File không phải ảnh hợp lệ");
            return toRgb(img);
        } catch (IOException e) {
            throw new IllegalArgumentException("Không đọc được ảnh: " + e.getMessage());
        }
    }

    /** Ảnh chân dung của người dùng (nguồn để ghi lên thẻ khi cấp). Mỗi người 1 file. */
    public String saveUserPortrait(Long userId, BufferedImage img) {
        try {
            Path dir = root.resolve("users").resolve(String.valueOf(userId));
            Files.createDirectories(dir);
            Path file = dir.resolve("portrait.jpg");
            Files.write(file, jpeg(scale(img, SERVER_MAX_EDGE), 0.85f));
            return root.relativize(file).toString().replace('\\', '/');
        } catch (IOException e) {
            throw new IllegalStateException("Không lưu được ảnh: " + e.getMessage());
        }
    }

    /** Đường dẫn CỐ ĐỊNH theo userId (không tin avatarUrl do người dùng tự sửa). */
    public static String userPortraitPath(Long userId) {
        return "users/" + userId + "/portrait.jpg";
    }

    public BufferedImage loadUserPortrait(Long userId) {
        return loadImage(userPortraitPath(userId));
    }

    public boolean hasUserPortrait(Long userId) {
        return Files.exists(resolveSafe(userPortraitPath(userId)));
    }

    /** Đọc lại ảnh đã lưu thành BufferedImage (null nếu không có). */
    public BufferedImage loadImage(String relativePath) {
        byte[] b = load(relativePath);
        if (b == null) return null;
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(b));
            return img == null ? null : toRgb(img);
        } catch (IOException e) {
            return null;
        }
    }

    public byte[] load(String relativePath) {
        if (relativePath == null) return null;
        Path p = resolveSafe(relativePath);
        try {
            return Files.exists(p) ? Files.readAllBytes(p) : null;
        } catch (IOException e) {
            return null;
        }
    }

    public void delete(String relativePath) {
        if (relativePath != null) deleteQuietly(resolveSafe(relativePath));
    }

    /** Nén ảnh để vừa chip (giống thuật toán GUI tạm: thử kích thước + chất lượng giảm dần). */
    public byte[] compressForCard(BufferedImage img) {
        int[] sizes = {128, 100, 80, 64, 48};
        float[] qualities = {0.8f, 0.6f, 0.45f, 0.3f, 0.2f};
        for (int size : sizes) {
            BufferedImage s = scale(img, size);
            for (float q : qualities) {
                byte[] out = jpeg(s, q);
                if (out.length <= CARD_IMAGE_MAX_BYTES) return out;
            }
        }
        throw new IllegalArgumentException("Không nén được ảnh xuống dưới " + CARD_IMAGE_MAX_BYTES + " byte");
    }

    // ============================ helpers ============================
    private Path resolveSafe(String relativePath) {
        Path p = root.resolve(relativePath).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Đường dẫn không hợp lệ");
        return p;
    }

    private void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException ignored) {
        }
    }

    private static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, src.getWidth(), src.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private static BufferedImage scale(BufferedImage src, int maxEdge) {
        int w = src.getWidth(), h = src.getHeight();
        double ratio = Math.min(1.0, (double) maxEdge / Math.max(w, h));
        if (ratio >= 1.0) return src;
        int nw = Math.max(1, (int) Math.round(w * ratio)), nh = Math.max(1, (int) Math.round(h * ratio));
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        return out;
    }

    private static byte[] jpeg(BufferedImage img, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(bos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(img, null, null), param);
            ios.flush();
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Lỗi nén JPEG", e);
        } finally {
            writer.dispose();
        }
    }
}
