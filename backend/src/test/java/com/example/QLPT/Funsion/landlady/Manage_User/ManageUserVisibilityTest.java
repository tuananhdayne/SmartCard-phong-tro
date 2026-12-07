package com.example.QLPT.Funsion.landlady.Manage_User;

import com.example.QLPT.Config.Media.MediaStorageService;
import com.example.QLPT.Enity.*;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Repository.*;
import com.example.QLPT.Security.KiemQuyenSoHuu;
import com.example.QLPT.TheThongMinh.ChuTro.SmartCardService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Chủ trọ chỉ thấy khách của mình + khách tự do; không thấy khách đang thuê ở chủ trọ khác. */
class ManageUserVisibilityTest {

    private static User user(long id, Enum.Role role) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setFullName("U" + id);
        return u;
    }

    private static Contract contract(User tenant, User landlord, Enum.ContractStatus st) {
        Property p = new Property();
        p.setLandlord(landlord);
        Room r = new Room();
        r.setProperty(p);
        Contract c = new Contract();
        c.setTenant(tenant);
        c.setRoom(r);
        c.setStatus(st);
        return c;
    }

    @Test
    void landlordSeesOwnAndFreeTenantsOnly() {
        User me = user(1, Enum.Role.LANDLORD), other = user(2, Enum.Role.LANDLORD);
        User mine = user(10, Enum.Role.TENANT);        // đang thuê phòng của tôi
        User pastMine = user(11, Enum.Role.TENANT);    // từng thuê của tôi, nay tự do
        User free = user(12, Enum.Role.TENANT);        // chưa thuê ở đâu
        User others = user(13, Enum.Role.TENANT);      // đang thuê ở chủ trọ khác
        User exOthers = user(14, Enum.Role.TENANT);    // từng thuê nơi khác, nay tự do

        UserRepository users = mock(UserRepository.class);
        ContractRepository contracts = mock(ContractRepository.class);
        KiemQuyenSoHuu soHuu = mock(KiemQuyenSoHuu.class);
        when(soHuu.nguoiDangNhap()).thenReturn(me);
        when(users.findAll()).thenReturn(List.of(me, other, mine, pastMine, free, others, exOthers));
        when(contracts.findAllByStatusFetchRoom(Enum.ContractStatus.ACTIVE)).thenReturn(List.of(
                contract(mine, me, Enum.ContractStatus.ACTIVE), contract(others, other, Enum.ContractStatus.ACTIVE)));
        when(contracts.findAllByStatusFetchRoom(Enum.ContractStatus.EXPIRED)).thenReturn(List.of(
                contract(pastMine, me, Enum.ContractStatus.EXPIRED), contract(exOthers, other, Enum.ContractStatus.EXPIRED)));
        when(contracts.findAllByStatusFetchRoom(Enum.ContractStatus.TERMINATED)).thenReturn(List.of());

        InvoiceRepository invoices = mock(InvoiceRepository.class);
        when(invoices.findByContractIdsAndBillingCycle(any(), any())).thenReturn(List.of());
        TenantProfileRepository profiles = mock(TenantProfileRepository.class);
        Manage_User_Service svc = new Manage_User_Service(users, contracts, invoices, mock(PasswordEncoder.class),
                profiles, mock(MediaStorageService.class), soHuu, mock(SmartCardService.class));

        List<Long> seen = svc.getAllUsers().stream().map(Manage_User_DTO::getId).sorted().collect(Collectors.toList());
        assertEquals(List.of(10L, 11L, 12L, 14L), seen);
    }
}
