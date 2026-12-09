package com.example.QLPT.Funsion.landlady.Property;

import com.example.QLPT.Enity.*;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Repository.*;
import com.example.QLPT.Security.KiemQuyenSoHuu;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Khách đang có hợp đồng ACTIVE ở phòng khác => không được ký hợp đồng thứ 2. */
class AssignTenantActiveContractTest {

    private final RoomRepository rooms = mock(RoomRepository.class);
    private final ContractRepository contracts = mock(ContractRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final KiemQuyenSoHuu soHuu = mock(KiemQuyenSoHuu.class);
    private final LandlordPropertyService service = new LandlordPropertyService();

    private final Room room = new Room();
    private final User tenant = new User();

    AssignTenantActiveContractTest() {
        ReflectionTestUtils.setField(service, "roomRepository", rooms);
        ReflectionTestUtils.setField(service, "contractRepository", contracts);
        ReflectionTestUtils.setField(service, "userRepository", users);
        ReflectionTestUtils.setField(service, "soHuu", soHuu);
        room.setId(5L);
        room.setStatus(Enum.RoomStatus.AVAILABLE);
        tenant.setId(10L);
        tenant.setRole(Enum.Role.TENANT);
        when(soHuu.phongCuaToi(5L)).thenReturn(room);
        when(users.findById(10L)).thenReturn(Optional.of(tenant));
    }

    private static AssignTenantRequestDTO req() {
        AssignTenantRequestDTO r = new AssignTenantRequestDTO();
        r.setTenantId(10L);
        return r;
    }

    @Test
    void rejectsTenantWithActiveContractElsewhere() {
        when(contracts.findByTenantIdAndStatus(10L, Enum.ContractStatus.ACTIVE)).thenReturn(List.of(new Contract()));
        var e = assertThrows(IllegalArgumentException.class, () -> service.assignTenantToRoom(5L, req()));
        assertTrue(e.getMessage().contains("hợp đồng"));
        verify(contracts, never()).save(any());
        assertEquals(Enum.RoomStatus.AVAILABLE, room.getStatus()); // phòng không bị đổi sang RENTED
    }

    @Test
    void assignsFreeTenant() {
        when(contracts.findByTenantIdAndStatus(10L, Enum.ContractStatus.ACTIVE)).thenReturn(List.of());
        service.assignTenantToRoom(5L, req());
        verify(contracts).save(any(Contract.class));
        assertEquals(Enum.RoomStatus.RENTED, room.getStatus());
    }

    @Test
    void renamingRoomToExistingNumberIsRejected() {
        com.example.QLPT.Enity.Property p = new com.example.QLPT.Enity.Property();
        p.setId(3L);
        room.setProperty(p);
        room.setRoomNumber("101");
        when(rooms.existsByPropertyIdAndRoomNumber(3L, "102")).thenReturn(true);
        RoomRequestDTO r = new RoomRequestDTO();
        r.setRoomNumber("102");
        r.setBasePrice(java.math.BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> service.updateRoom(5L, r));
        verify(rooms, never()).save(any());
        assertEquals("101", room.getRoomNumber());
    }
}
