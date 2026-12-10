package com.example.QLPT.Funsion.landlady.ServiceRoom;

import com.example.QLPT.Enity.Room;
import com.example.QLPT.Enity.RoomService;
import com.example.QLPT.Enity.Service;
import com.example.QLPT.Repository.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Dịch vụ mặc định gắn 1 lần; dịch vụ lạ trong danh mục chung (chủ trọ khác tạo) không tự gắn. */
class DefaultServicesOnceTest {

    private final ServiceRepository services = mock(ServiceRepository.class);
    private final RoomServiceRepository roomServices = mock(RoomServiceRepository.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final ServiceRoomService svc = new ServiceRoomService(services, roomServices, rooms,
            mock(ContractRepository.class), mock(InvoiceRepository.class), mock(UtilityReadingRepository.class),
            null, null, null, null);
    private final Room room = new Room();

    DefaultServicesOnceTest() {
        room.setId(1L);
        when(rooms.findById(1L)).thenReturn(Optional.of(room));
        when(services.findAll()).thenReturn(List.of(
                Service.builder().id(1L).name("Điện").defaultPrice(BigDecimal.ONE).build(),
                Service.builder().id(2L).name("Nước").defaultPrice(BigDecimal.ONE).build(),
                Service.builder().id(9L).name("Phí rác (chủ trọ khác)").defaultPrice(BigDecimal.TEN).build()));
    }

    @Test
    void newRoomGetsOnlyBuiltInDefaultsOnce() {
        when(roomServices.findByRoomId(1L)).thenReturn(List.of());
        svc.ensureDefaultServicesAssigned(1L);
        verify(roomServices, times(2)).save(any(RoomService.class)); // Điện, Nước – không có "Phí rác"
        assertTrue(room.getDichVuMacDinhDaGan());

        svc.ensureDefaultServicesAssigned(1L); // lần sau (chủ trọ đã hủy bớt) => không gắn lại
        verify(roomServices, times(2)).save(any(RoomService.class));
    }

    @Test
    void legacyRoomWithServicesIsOnlyMarked() {
        when(roomServices.findByRoomId(1L)).thenReturn(List.of(new RoomService()));
        svc.ensureDefaultServicesAssigned(1L);
        verify(roomServices, never()).save(any());
        assertTrue(room.getDichVuMacDinhDaGan());
    }
}
