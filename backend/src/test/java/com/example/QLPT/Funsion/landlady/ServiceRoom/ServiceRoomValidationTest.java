package com.example.QLPT.Funsion.landlady.ServiceRoom;

import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Config.Media.MediaStorageService;
import com.example.QLPT.Repository.*;
import com.example.QLPT.Security.KiemQuyenSoHuu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Giá dịch vụ không âm / không quá trần; ảnh công tơ phải là ảnh thật. */
class ServiceRoomValidationTest {

    private KiemQuyenSoHuu soHuu;
    private ServiceRoomService svc;
    private MediaStorageService media;

    @BeforeEach
    void setUp() {
        soHuu = mock(KiemQuyenSoHuu.class);
        media = new MediaStorageService(Path.of(System.getProperty("java.io.tmpdir"), "qlpt-test-media").toString());
        svc = new ServiceRoomService(mock(ServiceRepository.class), mock(RoomServiceRepository.class),
                mock(RoomRepository.class), mock(ContractRepository.class), mock(InvoiceRepository.class),
                mock(UtilityReadingRepository.class), mock(FcmNotificationService.class), soHuu, media,
                mock(com.example.QLPT.Repository.InvoiceDetailRepository.class));
    }

    @Test
    void negativeCustomPriceRejected() {
        assertThrows(IllegalArgumentException.class, () -> svc.updateCustomPrice(1L, new BigDecimal("-1")));
        verifyNoInteractions(soHuu); // chặn trước khi chạm DB
    }

    @Test
    void customPriceAboveCeilingRejected() {
        assertThrows(IllegalArgumentException.class, () -> svc.updateCustomPrice(1L, new BigDecimal("100000001")));
        verifyNoInteractions(soHuu);
    }

    @Test
    void fakeImageRejectedByMeterUploadCheck() {
        MockMultipartFile html = new MockMultipartFile("image", "x.jpg", "image/jpeg",
                "<html><script>alert(1)</script></html>".getBytes());
        assertThrows(IllegalArgumentException.class, () -> media.readUpload(html));
        MockMultipartFile pdf = new MockMultipartFile("image", "x.pdf", "application/pdf", new byte[]{1, 2, 3});
        assertThrows(IllegalArgumentException.class, () -> media.readUpload(pdf));
    }
}
