package com.example.QLPT.Funsion.landlady.Manage_User;

import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.Invoice;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.ContractRepository;
import com.example.QLPT.Repository.InvoiceRepository;
import com.example.QLPT.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder; // Thêm thư viện mã hóa
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class Manage_User_Service {

    private final UserRepository userRepository;
    private final ContractRepository contractRepository;
    private final InvoiceRepository invoiceRepository;
    private final PasswordEncoder passwordEncoder; // Thêm PasswordEncoder
    private final com.example.QLPT.Repository.TenantProfileRepository tenantProfileRepository;
    private final com.example.QLPT.Config.Media.MediaStorageService storage;
    private final com.example.QLPT.Security.KiemQuyenSoHuu soHuu; // mỗi chủ trọ chỉ thấy / sửa phần của mình
    private final com.example.QLPT.TheThongMinh.ChuTro.SmartCardService smartCardService;

    /**
     * TỐI ƯU (tránh N+1): trước đây mỗi người 1 query hợp đồng + mỗi hợp đồng 1 query hóa đơn
     * (700 người ~ 1.400 câu SQL, ~1,1 giây). Giờ cố định 3 câu: users + hợp đồng ACTIVE (join fetch phòng, khu)
     * + hóa đơn tháng này của các hợp đồng đó.
     */
    @Transactional(readOnly = true)
    public List<Manage_User_DTO> getAllUsers() {
        User me = soHuu.nguoiDangNhap();

        // Cùng quy tắc với khachCuaToi(): chỉ thấy khách ĐÃ/ĐANG thuê phòng của mình, hoặc đang TỰ DO
        // (chưa thuê ở đâu – để gán phòng). Khách đang thuê ở chủ trọ khác => không lộ họ tên/SĐT/CCCD.
        java.util.Set<Long> cuaToi = new java.util.HashSet<>(), dangThue = new java.util.HashSet<>();
        for (Enum.ContractStatus st : Enum.ContractStatus.values()) {
            for (Contract c : contractRepository.findAllByStatusFetchRoom(st)) {
                if (c.getTenant() == null) continue;
                if (com.example.QLPT.Security.KiemQuyenSoHuu.laChuCua(c.getRoom(), me)) cuaToi.add(c.getTenant().getId());
                if (st == Enum.ContractStatus.ACTIVE) dangThue.add(c.getTenant().getId());
            }
        }
        // Chỉ tài khoản khách thuê (không lộ tài khoản chủ trọ / admin khác)
        List<User> users = userRepository.findAll().stream()
                .filter(u -> u.getRole() == Enum.Role.TENANT)
                .filter(u -> cuaToi.contains(u.getId()) || !dangThue.contains(u.getId()))
                .collect(Collectors.toList());

        java.util.Map<Long, com.example.QLPT.Enity.TenantProfile> hoSoByUser = new java.util.HashMap<>();
        for (com.example.QLPT.Enity.TenantProfile p : tenantProfileRepository.findAll()) {
            if (p.getUser() != null) hoSoByUser.put(p.getUser().getId(), p);
        }

        java.util.Map<Long, List<Contract>> contractsByTenant = contractRepository
                .findAllByStatusFetchRoom(Enum.ContractStatus.ACTIVE).stream()
                .filter(c -> com.example.QLPT.Security.KiemQuyenSoHuu.laChuCua(c.getRoom(), me)) // chỉ phòng của mình
                .collect(Collectors.groupingBy(c -> c.getTenant().getId()));

        String currentMonthYear = String.format("%02d-%d", LocalDateTime.now().getMonthValue(), LocalDateTime.now().getYear());
        List<Long> contractIds = contractsByTenant.values().stream().flatMap(List::stream).map(Contract::getId).collect(Collectors.toList());
        java.util.Map<Long, Invoice> invoiceByContract = new java.util.HashMap<>();
        if (!contractIds.isEmpty()) {
            for (Invoice inv : invoiceRepository.findByContractIdsAndBillingCycle(contractIds, currentMonthYear)) {
                invoiceByContract.putIfAbsent(inv.getContract().getId(), inv);
            }
        }

        return users.stream()
                .map(u -> {
                    Manage_User_DTO d = mapToDTO(u, contractsByTenant.getOrDefault(u.getId(), List.of()), invoiceByContract);
                    var hs = hoSoByUser.get(u.getId());
                    if (hs != null) {
                        d.setDateOfBirth(hs.getDateOfBirth());
                        d.setHometown(hs.getHometown());
                    }
                    return d;
                })
                .collect(Collectors.toList());
    }

    private Manage_User_DTO mapToDTO(User user, List<Contract> activeContracts, java.util.Map<Long, Invoice> invoiceByContract) {
        List<Manage_User_DTO.RentedRoomInfo> rentedRoomsInfo = activeContracts.stream()
                .map(contract -> {
                    Invoice inv = invoiceByContract.get(contract.getId());
                    boolean isPaid = inv != null && inv.getStatus() == Enum.InvoiceStatus.PAID;
                    return Manage_User_DTO.RentedRoomInfo.builder()
                            .roomId(contract.getRoom().getId())
                            .propertyName(contract.getRoom().getProperty() != null ? contract.getRoom().getProperty().getName() : "Không xác định")
                            .roomNumber(contract.getRoom().getRoomNumber())
                            .price(contract.getRoom().getBasePrice())
                            .isPaidThisMonth(isPaid)
                            .build();
                })
                .collect(Collectors.toList());
        return buildDTO(user, rentedRoomsInfo);
    }

    public Manage_User_DTO getUserById(Long id) {
        return mapToDTO(khachCuaToi(id));
    }

    @Transactional
    public Manage_User_DTO createUser(Manage_User_DTO dto) {
        if (dto.getEmail() == null || dto.getEmail().isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        if (dto.getFullName() == null || dto.getFullName().isBlank()) {
            throw new IllegalArgumentException("Họ tên không được để trống");
        }
        if (userRepository.findByEmail(dto.getEmail()).isPresent()) {
            throw new RuntimeException("Email này đã tồn tại trong hệ thống!");
        }

        User user = mapToEntity(dto);
        // Mã hóa mật khẩu mặc định 123456
        user.setPassword(passwordEncoder.encode("123456"));
        user.setCreatedAt(LocalDateTime.now());

        user.setRole(Enum.Role.TENANT);
        if (user.getStatus() == null) user.setStatus(Enum.UserStatus.ACTIVE);

        // Thẻ thông minh cần: ngày sinh + ảnh chân dung => bắt buộc ngay khi tạo
        if (dto.getDateOfBirth() == null) throw new IllegalArgumentException("Ngày sinh không được để trống");
        if (dto.getHometown() == null || dto.getHometown().isBlank()) throw new IllegalArgumentException("Quê quán không được để trống");
        java.awt.image.BufferedImage portrait = storage.readBase64(dto.getPhotoBase64());
        User savedUser = userRepository.save(user);
        saveCardProfile(savedUser, dto.getDateOfBirth(), dto.getHometown(), portrait);
        return mapToDTO(savedUser);
    }

    @Transactional
    public Manage_User_DTO updateUser(Long id, Manage_User_DTO dto) {
        User existingUser = khachCuaToiDeSua(id);

        // Chỉ ghi trường được gửi lên – thiếu field không được xóa trắng họ tên / SĐT / CCCD đang có
        if (dto.getFullName() != null && !dto.getFullName().isBlank()) existingUser.setFullName(dto.getFullName().trim());
        if (dto.getPhoneNumber() != null) existingUser.setPhoneNumber(dto.getPhoneNumber());
        if (dto.getIdentityCard() != null) existingUser.setIdentityNumber(dto.getIdentityCard());
        existingUser.setUpdatedAt(LocalDateTime.now());

        // Vai trò KHÔNG đổi ở đây (chặn nâng khách thành chủ trọ / admin)
        if (dto.getStatus() != null) {
            existingUser.setStatus(Enum.UserStatus.valueOf(dto.getStatus()));
        }

        // Ảnh mới (nếu có) kiểm tra trước khi lưu bất cứ thứ gì
        java.awt.image.BufferedImage portrait = dto.getPhotoBase64() == null || dto.getPhotoBase64().isBlank()
                ? null : storage.readBase64(dto.getPhotoBase64());
        User updatedUser = userRepository.save(existingUser);
        saveCardProfile(updatedUser, dto.getDateOfBirth(), dto.getHometown(), portrait);

        // Hồ sơ đổi => ghi lại xuống thẻ đang dùng của người này (họ tên, ngày sinh, ảnh)
        var sync = smartCardService.syncTenant(updatedUser.getId(), portrait != null);
        Manage_User_DTO out = mapToDTO(updatedUser);
        if (sync.getSynced() + sync.getPending() > 0) out.setCardSyncMessage(sync.getMessage());
        return out;
    }

    /** Ngày sinh vào TenantProfile, ảnh chân dung vào storage/users/{id}/portrait.jpg (nguồn ghi lên thẻ). */
    private void saveCardProfile(User user, java.time.LocalDate dob, String hometown, java.awt.image.BufferedImage portrait) {
        boolean coQue = hometown != null && !hometown.isBlank();
        if (dob != null || coQue) {
            com.example.QLPT.Enity.TenantProfile p = tenantProfileRepository.findByUserId(user.getId())
                    .orElseGet(() -> com.example.QLPT.Enity.TenantProfile.builder().user(user).createdAt(LocalDateTime.now()).build());
            if (dob != null) p.setDateOfBirth(dob);
            if (coQue) p.setHometown(hometown.trim());
            p.setUpdatedAt(LocalDateTime.now());
            tenantProfileRepository.save(p);
        }
        if (portrait != null) {
            user.setAvatarUrl(storage.saveUserPortrait(user.getId(), portrait));
            userRepository.save(user);
        }
    }

    // ==========================================================
    // TÍNH NĂNG MỚI: XEM LỊCH SỬ THUÊ CỦA KHÁCH (THAY THẾ XÓA)
    // ==========================================================
    @Transactional(readOnly = true)
    public List<Manage_User_DTO.TenantHistory> getUserHistory(Long userId) {
        // Lấy tất cả hợp đồng của khách này (Bao gồm cả đang thuê và đã trả phòng)
        User me = soHuu.nguoiDangNhap();
        khachCuaToi(userId);
        List<Contract> allContracts = contractRepository.findByTenantId(userId).stream()
                .filter(c -> com.example.QLPT.Security.KiemQuyenSoHuu.laChuCua(c.getRoom(), me))
                .collect(Collectors.toList());

        return allContracts.stream().map(contract -> {
                    // Lấy tất cả hóa đơn của hợp đồng này
                    List<Invoice> invoices = invoiceRepository.findByContractId(contract.getId());

                    int totalInvoices = invoices.size();
                    int unpaidInvoices = 0;
                    BigDecimal totalPaid = BigDecimal.ZERO;
                    BigDecimal totalUnpaid = BigDecimal.ZERO;

                    for (Invoice inv : invoices) {
                        if (inv.getStatus() == Enum.InvoiceStatus.PAID) {
                            totalPaid = totalPaid.add(inv.getTotalAmount());
                        } else {
                            unpaidInvoices++;
                            totalUnpaid = totalUnpaid.add(inv.getTotalAmount());
                        }
                    }

                    return Manage_User_DTO.TenantHistory.builder()
                            .contractId(contract.getId())
                            .propertyName(contract.getRoom().getProperty().getName())
                            .roomNumber(contract.getRoom().getRoomNumber())
                            .startDate(contract.getStartDate())
                            .endDate(contract.getEndDate())
                            .contractStatus(contract.getStatus().name())
                            .depositAmount(contract.getDepositAmount())
                            .totalInvoices(totalInvoices)
                            .unpaidInvoices(unpaidInvoices)
                            .totalPaidAmount(totalPaid)
                            .totalUnpaidAmount(totalUnpaid)
                            .build();
                }).sorted((h1, h2) -> h2.getStartDate().compareTo(h1.getStartDate())) // Xếp cái mới nhất lên đầu
                .collect(Collectors.toList());
    }

    /**
     * Khách mà chủ trọ đang đăng nhập được xem / sửa: phải là tài khoản KHÁCH THUÊ, và
     * đã / đang thuê phòng của mình, hoặc đang tự do (chưa thuê ở đâu). Khách đang thuê ở chủ trọ khác => không.
     * So theo id tài khoản – 2 người trùng tên / SĐT / CCCD vẫn là 2 người độc lập.
     */
    private User khachCuaToi(Long id) {
        User u = userRepository.findById(id).orElseThrow(() -> new RuntimeException("Không tìm thấy người dùng với ID: " + id));
        if (u.getRole() != Enum.Role.TENANT) throw new RuntimeException("Chỉ quản lý được tài khoản khách thuê!");
        User me = soHuu.nguoiDangNhap();
        List<Contract> all = contractRepository.findByTenantId(id);
        boolean cuaToi = all.stream().anyMatch(c -> com.example.QLPT.Security.KiemQuyenSoHuu.laChuCua(c.getRoom(), me));
        boolean dangThueNoiKhac = all.stream().anyMatch(c -> c.getStatus() == Enum.ContractStatus.ACTIVE);
        if (!cuaToi && dangThueNoiKhac) throw new RuntimeException("Khách này đang thuê ở khu trọ khác – bạn không có quyền!");
        return u;
    }

    /**
     * Sửa thông tin (họ tên, SĐT, CCCD, ảnh – dữ liệu ghi lên thẻ): chặt hơn khachCuaToi().
     * Từng thuê của tôi nhưng NAY đang thuê ở chủ trọ khác => chỉ xem lịch sử, không được sửa.
     */
    private User khachCuaToiDeSua(Long id) {
        User u = khachCuaToi(id);
        User me = soHuu.nguoiDangNhap();
        boolean dangThueNoiKhac = contractRepository.findByTenantIdAndStatus(id, Enum.ContractStatus.ACTIVE).stream()
                .anyMatch(c -> !com.example.QLPT.Security.KiemQuyenSoHuu.laChuCua(c.getRoom(), me));
        if (dangThueNoiKhac) throw new RuntimeException("Khách này hiện đang thuê ở khu trọ khác – bạn chỉ xem được lịch sử, không sửa được!");
        return u;
    }

    private Manage_User_DTO mapToDTO(User user) {
        User me = soHuu.nguoiDangNhap();
        List<Contract> activeContracts = contractRepository.findByTenantIdAndStatus(user.getId(), Enum.ContractStatus.ACTIVE).stream()
                .filter(c -> com.example.QLPT.Security.KiemQuyenSoHuu.laChuCua(c.getRoom(), me))
                .collect(Collectors.toList());

        List<Manage_User_DTO.RentedRoomInfo> rentedRoomsInfo = activeContracts.stream()
                .map(contract -> {
                    String currentMonthYear = String.format("%02d-%d", LocalDateTime.now().getMonthValue(), LocalDateTime.now().getYear());
                    Optional<Invoice> invoiceOpt = invoiceRepository.findByContractIdAndBillingCycle(contract.getId(), currentMonthYear);

                    Boolean isPaid = false;
                    if (invoiceOpt.isPresent() && invoiceOpt.get().getStatus() == Enum.InvoiceStatus.PAID) {
                        isPaid = true;
                    }

                    return Manage_User_DTO.RentedRoomInfo.builder()
                            .roomId(contract.getRoom().getId())
                            .propertyName(contract.getRoom().getProperty() != null ? contract.getRoom().getProperty().getName() : "Không xác định")
                            .roomNumber(contract.getRoom().getRoomNumber())
                            .price(contract.getRoom().getBasePrice())
                            .isPaidThisMonth(isPaid)
                            .build();
                })
                .collect(Collectors.toList());

        Manage_User_DTO d = buildDTO(user, rentedRoomsInfo);
        tenantProfileRepository.findByUserId(user.getId()).ifPresent(p -> {
            d.setDateOfBirth(p.getDateOfBirth());
            d.setHometown(p.getHometown());
        });
        return d;
    }

    private Manage_User_DTO buildDTO(User user, List<Manage_User_DTO.RentedRoomInfo> rentedRoomsInfo) {
        return Manage_User_DTO.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phoneNumber(user.getPhoneNumber())
                .identityCard(user.getIdentityNumber())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .status(user.getStatus() != null ? user.getStatus().name() : null)
                .rentedRooms(rentedRoomsInfo)
                .hasPhoto(user.getId() != null && storage.hasUserPortrait(user.getId()))
                .build();
    }

    private User mapToEntity(Manage_User_DTO dto) {
        User user = new User();
        user.setFullName(dto.getFullName());
        user.setEmail(dto.getEmail());
        user.setPhoneNumber(dto.getPhoneNumber());
        user.setIdentityNumber(dto.getIdentityCard());

        if (dto.getRole() != null && !dto.getRole().isEmpty()) {
            try {
                user.setRole(Enum.Role.valueOf(dto.getRole()));
            } catch (IllegalArgumentException e) {
                user.setRole(Enum.Role.TENANT);
            }
        }

        if (dto.getStatus() != null && !dto.getStatus().isEmpty()) {
            try {
                user.setStatus(Enum.UserStatus.valueOf(dto.getStatus()));
            } catch (IllegalArgumentException e) {
                user.setStatus(Enum.UserStatus.ACTIVE);
            }
        }
        return user;
    }
}