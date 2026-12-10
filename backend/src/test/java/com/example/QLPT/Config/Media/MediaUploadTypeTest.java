package com.example.QLPT.Config.Media;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class MediaUploadTypeTest {

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void realImageSentAsOctetStreamIsAccepted() throws Exception {
        MediaStorageService s = new MediaStorageService("target/test-storage");
        // Dart http MultipartFile.fromBytes không đặt contentType => application/octet-stream
        assertNotNull(s.readUpload(new MockMultipartFile("image", "congto.png", "application/octet-stream", png())));
        assertNotNull(s.readUpload(new MockMultipartFile("image", "congto.png", "image/png; charset=binary", png())));
    }

    @Test
    void declaredNonImageTypeOrFakeImageIsRejected() throws Exception {
        MediaStorageService s = new MediaStorageService("target/test-storage");
        assertThrows(IllegalArgumentException.class,
                () -> s.readUpload(new MockMultipartFile("image", "a.pdf", "application/pdf", png())));
        assertThrows(IllegalArgumentException.class,
                () -> s.readUpload(new MockMultipartFile("image", "a.png", "application/octet-stream", "not an image".getBytes())));
    }
}
