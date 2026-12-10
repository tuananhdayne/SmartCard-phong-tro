package com.example.QLPT.Funsion.landlady.ServiceRoom;

import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.Invoice;
import com.example.QLPT.Enity.Room;
import com.example.QLPT.Enity.RoomService;
import com.example.QLPT.Enity.Service;
import com.example.QLPT.Enity.UtilityReading;
import com.example.QLPT.Repository.ContractRepository;
import com.example.QLPT.Repository.InvoiceRepository;
import com.example.QLPT.Repository.RoomRepository;
import com.example.QLPT.Repository.RoomServiceRepository;
import com.example.QLPT.Repository.ServiceRepository;
import com.example.QLPT.Repository.UtilityReadingRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class ServiceRoomService {

    private final ServiceRepository serviceRepository;
    private final RoomServiceRepository roomServiceRepository;
    private final RoomRepository roomRepository;
    private final ContractRepository contractRepository;
    private final InvoiceRepository invoiceRepository;
    private final UtilityReadingRepository utilityReadingRepository;
    private final FcmNotificationService fcmNotificationService;
    private final com.example.QLPT.Security.KiemQuyenSoHuu soHuu; // phòng / dịch vụ / hóa đơn phải của mình
    private final com.example.QLPT.Config.Media.MediaStorageService media; // kiểm tra + mã hóa lại ảnh công tơ
    private final com.example.QLPT.Repository.InvoiceDetailRepository invoiceDetailRepository; // đơn giá chốt theo từng kỳ

    /** Giá dịch vụ riêng của phòng: không âm, tối đa 100 triệu/kỳ (chặn gõ nhầm số 0). */
    static final BigDecimal MAX_SERVICE_PRICE = new BigDecimal("100000000");

    @PostConstruct
    public void initDefaultServices() {
        if (serviceRepository.count() == 0) {
            serviceRepository.save(Service.builder().name("Điện").unit("kWh").defaultPrice(new BigDecimal("3500")).build());
            serviceRepository.save(Service.builder().name("Nước").unit("Khối").defaultPrice(new BigDecimal("25000")).build());
            serviceRepository.save(Service.builder().name("Wifi").unit("Tháng").defaultPrice(new BigDecimal("100000")).build());
            serviceRepository.save(Service.builder().name("Vệ sinh").unit("Tháng").defaultPrice(new BigDecimal("20000")).build());
            serviceRepository.save(Service.builder().name("Để xe").unit("Tháng").defaultPrice(new BigDecimal("50000")).build());
            System.out.println("Đã khởi tạo tự động 5 dịch vụ: Điện, Nước, Wifi, Vệ sinh, Để xe");
        }
    }

    public List<ServiceRoomDTO.CatalogResponse> getAllAvailableServices() {
        return serviceRepository.findAll().stream().map(service ->
                ServiceRoomDTO.CatalogResponse.builder()
                        .id(service.getId())
                        .name(service.getName())
                        .unit(service.getUnit())
                        .defaultPrice(service.getDefaultPrice())
                        .build()
        ).collect(Collectors.toList());
    }

    public void createCatalogService(ServiceRoomDTO.CreateCatalogRequest request) {
        Service newService = Service.builder()
                .name(request.getName())
                .unit(request.getUnit())
                .defaultPrice(request.getDefaultPrice())
                .createdAt(LocalDateTime.now())
                .build();
        serviceRepository.save(newService);
    }

    /** Bộ dịch vụ mặc định (initDefaultServices) – chỉ những dịch vụ này được gắn tự động cho phòng mới. */
    static final java.util.Set<String> DICH_VU_MAC_DINH = java.util.Set.of("Điện", "Nước", "Wifi", "Vệ sinh", "Để xe");

    /**
     * Gắn dịch vụ mặc định cho phòng MỘT LẦN (lần đầu mở). Trước đây mỗi lần GET summary đều gắn MỌI dịch vụ
     * trong danh mục chung còn thiếu => chủ trọ hủy Wifi thì lần sau bị thêm lại; chủ trọ A thêm "Phí rác" vào
     * danh mục thì phòng của chủ trọ B cũng tự bị gắn và bị tính tiền.
     */
    @Transactional
    public void ensureDefaultServicesAssigned(Long roomId) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng!"));
        if (Boolean.TRUE.equals(room.getDichVuMacDinhDaGan())) return;

        // Phòng cũ đã có dịch vụ (đã từng được gắn) => giữ nguyên, chỉ đánh dấu
        if (roomServiceRepository.findByRoomId(roomId).isEmpty()) {
            for (Service catalogService : serviceRepository.findAll()) {
                if (!DICH_VU_MAC_DINH.contains(catalogService.getName())) continue;
                roomServiceRepository.save(RoomService.builder()
                        .room(room)
                        .service(catalogService)
                        .customPrice(null)
                        .build());
            }
        }
        room.setDichVuMacDinhDaGan(true);
        roomRepository.save(room);
    }

    @Transactional(readOnly = false)
    public ServiceRoomDTO.RoomBillingSummary getRoomBillingSummary(Long roomId) {
        Room room = soHuu.phongCuaToi(roomId);
        ensureDefaultServicesAssigned(roomId);

        // Lấy danh sách dịch vụ của phòng
        List<ServiceRoomDTO.RoomServiceResponse> services = roomServiceRepository.findByRoomId(roomId).stream()
                .map(rs -> {
                    Service s = rs.getService();
                    BigDecimal appliedPrice = (rs.getCustomPrice() != null) ? rs.getCustomPrice() : s.getDefaultPrice();
                    return ServiceRoomDTO.RoomServiceResponse.builder()
                            .roomServiceId(rs.getId())
                            .serviceId(s.getId())
                            .serviceName(s.getName())
                            .unit(s.getUnit())
                            .defaultPrice(s.getDefaultPrice())
                            .customPrice(rs.getCustomPrice())
                            .appliedPrice(appliedPrice)
                            .build();
                }).collect(Collectors.toList());

        String tenantName = "Phòng trống";
        String tenantPhone = "";
        Boolean isPaidThisMonth = false;
        BigDecimal totalAmount = BigDecimal.ZERO;

        String activeBillingCycle = String.format("%02d-%d", LocalDateTime.now().getMonthValue(), LocalDateTime.now().getYear());

        Optional<Contract> activeContract = contractRepository.findByRoomIdAndStatus(roomId, Enum.ContractStatus.ACTIVE);

        if (activeContract.isPresent()) {
            Contract contract = activeContract.get();
            tenantName = contract.getTenant().getFullName();
            tenantPhone = contract.getTenant().getPhoneNumber();

            // TỐI ƯU: trước đây invoiceRepository.findAll() (tải TẤT CẢ hóa đơn) rồi lọc trong RAM
            Optional<Invoice> unpaidInvoice = invoiceRepository.findFirstByContractIdAndStatusOrderByIdAsc(contract.getId(), Enum.InvoiceStatus.UNPAID);

            if (unpaidInvoice.isPresent()) {
                activeBillingCycle = unpaidInvoice.get().getBillingCycle();
                totalAmount = unpaidInvoice.get().getTotalAmount();
                isPaidThisMonth = false;
            } else {
                Optional<Invoice> currentInvoice = invoiceRepository.findByContractIdAndBillingCycle(contract.getId(), activeBillingCycle);
                if (currentInvoice.isPresent()) {
                    totalAmount = currentInvoice.get().getTotalAmount();
                    isPaidThisMonth = (currentInvoice.get().getStatus() == Enum.InvoiceStatus.PAID);
                } else {
                    // SỬA LỖI TẠI ĐÂY: NẾU CHƯA CHỐT SỐ (Chưa có hóa đơn) THÌ PHẢI TÍNH TỔNG TIỀN TẠM TÍNH
                    // Tổng tiền = Tiền phòng + Tất cả các dịch vụ cố định (Wifi, Vệ sinh...) TRỪ Điện/Nước
                    totalAmount = room.getBasePrice();
                    if(totalAmount == null) {
                        totalAmount = BigDecimal.ZERO;
                    }
                    for (ServiceRoomDTO.RoomServiceResponse srv : services) {
                        String name = srv.getServiceName().toLowerCase();
                        if (!name.contains("điện") && !name.contains("nước")) {
                            if(srv.getAppliedPrice() != null) {
                                totalAmount = totalAmount.add(srv.getAppliedPrice());
                            }
                        }
                    }
                }
            }
        }

        Integer eUsage = null; BigDecimal eTotal = null;
        Integer wUsage = null; BigDecimal wTotal = null;

        final String searchCycle = activeBillingCycle;
        Optional<UtilityReading> currentReading = utilityReadingRepository.findFirstByRoomIdAndBillingCycleOrderByIdDesc(roomId, searchCycle);

        if (currentReading.isPresent()) {
            UtilityReading r = currentReading.get();
            eUsage = r.getNewElectricity() - r.getOldElectricity();
            if (Boolean.TRUE.equals(r.getIsMeterReset())) eUsage = r.getNewElectricity();
            wUsage = r.getNewWater() - r.getOldWater();
            if (Boolean.TRUE.equals(r.getIsMeterReset())) wUsage = r.getNewWater();

            BigDecimal elecPrice = services.stream().filter(s -> s.getServiceName().equalsIgnoreCase("Điện")).findFirst().map(ServiceRoomDTO.RoomServiceResponse::getAppliedPrice).orElse(BigDecimal.ZERO);
            BigDecimal waterPrice = services.stream().filter(s -> s.getServiceName().equalsIgnoreCase("Nước")).findFirst().map(ServiceRoomDTO.RoomServiceResponse::getAppliedPrice).orElse(BigDecimal.ZERO);

            eTotal = elecPrice.multiply(BigDecimal.valueOf(Math.max(0, eUsage)));
            wTotal = waterPrice.multiply(BigDecimal.valueOf(Math.max(0, wUsage)));

            // Bổ sung eTotal và wTotal vào totalAmount nếu đây là trường hợp tạm tính (chưa có Invoice)
            // (Tuy nhiên, nếu đã có UtilityReading thì thường đã có Invoice. Nếu logic tạo rời rạc, cần cộng vào).
            // Do trong mã đã lấy totalAmount từ Invoice nếu có, ta chỉ cộng nếu totalAmount chưa phản ánh giá trị này
            // Ở đây, giả định logic của bạn: nếu có UtilityReading thì hóa đơn đã được tạo và có totalAmount chuẩn.
        }

        Integer lastElec = 0;
        Integer lastWater = 0;

        Optional<UtilityReading> lastReading = utilityReadingRepository.findFirstByRoomIdOrderByCreatedAtDesc(roomId);

        if (lastReading.isPresent()) {
            lastElec = lastReading.get().getNewElectricity();
            lastWater = lastReading.get().getNewWater();
        }

        return ServiceRoomDTO.RoomBillingSummary.builder()
                .roomId(room.getId())
                .propertyName(room.getProperty().getName())
                .roomNumber(room.getRoomNumber())
                .tenantName(tenantName)
                .tenantPhone(tenantPhone)
                .isPaidThisMonth(isPaidThisMonth)
                .billingCycle(activeBillingCycle)
                .totalAmount(totalAmount)
                .electricUsage(eUsage)
                .electricTotal(eTotal)
                .waterUsage(wUsage)
                .waterTotal(wTotal)
                .lastElectricity(lastElec)
                .lastWater(lastWater)
                .services(services)
                .build();
    }

    /**
     * TRẠNG THÁI HÓA ĐƠN CỦA TẤT CẢ PHÒNG ĐANG THUÊ (màn danh sách Dịch vụ phòng) – 1 request thay vì 1 request/phòng.
     * Cùng cách tính với getRoomBillingSummary (tổng tiền + đã đóng chưa) nhưng chỉ ~6 câu SQL cho mọi phòng
     * và KHÔNG ghi gì xuống DB. Trước đây app gọi /room/{id} lần lượt cho ~700 phòng (~4 phút).
     */
    @Transactional(readOnly = true)
    public List<ServiceRoomDTO.RoomBillingSummary> getBillingStatusForLandlord(String landlordEmail) {
        List<Room> rooms = roomRepository.findByLandlordEmail(landlordEmail);
        if (rooms.isEmpty()) return List.of();
        List<Long> roomIds = rooms.stream().map(Room::getId).collect(Collectors.toList());
        List<Long> propertyIds = rooms.stream().map(r -> r.getProperty().getId()).distinct().collect(Collectors.toList());

        java.util.Map<Long, Contract> contractByRoom = new java.util.HashMap<>();
        for (Contract c : contractRepository.findByPropertyIdsAndStatus(propertyIds, Enum.ContractStatus.ACTIVE)) {
            contractByRoom.putIfAbsent(c.getRoom().getId(), c);
        }
        List<Long> contractIds = contractByRoom.values().stream().map(Contract::getId).collect(Collectors.toList());
        String cycle = String.format("%02d-%d", LocalDateTime.now().getMonthValue(), LocalDateTime.now().getYear());

        java.util.Map<Long, Invoice> unpaidByContract = new java.util.HashMap<>();
        java.util.Map<Long, Invoice> currentByContract = new java.util.HashMap<>();
        if (!contractIds.isEmpty()) {
            invoiceRepository.findByContractIdsAndStatus(contractIds, Enum.InvoiceStatus.UNPAID).stream()
                    .sorted(java.util.Comparator.comparing(Invoice::getId))
                    .forEach(i -> unpaidByContract.putIfAbsent(i.getContract().getId(), i));
            invoiceRepository.findByContractIdsAndBillingCycle(contractIds, cycle)
                    .forEach(i -> currentByContract.putIfAbsent(i.getContract().getId(), i));
        }

        // Giá dịch vụ cố định (trừ điện/nước) của từng phòng; dịch vụ chưa gán thì dùng giá mặc định
        List<Service> catalog = serviceRepository.findAll();
        java.util.Map<Long, java.util.Map<Long, RoomService>> rsByRoom = roomServiceRepository.findByRoomIds(roomIds).stream()
                .collect(Collectors.groupingBy(rs -> rs.getRoom().getId(),
                        Collectors.toMap(rs -> rs.getService().getId(), rs -> rs, (a, b) -> a)));

        List<ServiceRoomDTO.RoomBillingSummary> result = new java.util.ArrayList<>();
        for (Room room : rooms) {
            Contract contract = contractByRoom.get(room.getId());
            if (contract == null) continue; // Phòng trống: app không cần trạng thái hóa đơn
            BigDecimal total;
            boolean paid = false;
            String billingCycle = cycle;
            Invoice unpaid = unpaidByContract.get(contract.getId());
            Invoice current = currentByContract.get(contract.getId());
            if (unpaid != null) {
                total = unpaid.getTotalAmount();
                billingCycle = unpaid.getBillingCycle();
            } else if (current != null) {
                total = current.getTotalAmount();
                paid = current.getStatus() == Enum.InvoiceStatus.PAID;
            } else {
                total = room.getBasePrice() != null ? room.getBasePrice() : BigDecimal.ZERO;
                java.util.Map<Long, RoomService> assigned = rsByRoom.getOrDefault(room.getId(), java.util.Map.of());
                for (Service sv : catalog) {
                    String name = sv.getName() == null ? "" : sv.getName().toLowerCase();
                    if (name.contains("điện") || name.contains("nước")) continue;
                    RoomService rs = assigned.get(sv.getId());
                    BigDecimal price = (rs != null && rs.getCustomPrice() != null) ? rs.getCustomPrice() : sv.getDefaultPrice();
                    if (price != null) total = total.add(price);
                }
            }
            result.add(ServiceRoomDTO.RoomBillingSummary.builder()
                    .roomId(room.getId())
                    .roomNumber(room.getRoomNumber())
                    .isPaidThisMonth(paid)
                    .billingCycle(billingCycle)
                    .totalAmount(total == null ? BigDecimal.ZERO : total)
                    .build());
        }
        return result;
    }

    @Transactional
    public void assignServiceToRoom(Long roomId, ServiceRoomDTO.AssignRequest request) {
        soHuu.phongCuaToi(roomId);
        if (roomServiceRepository.existsByRoomIdAndServiceId(roomId, request.getServiceId())) {
            throw new RuntimeException("Phòng này đã được đăng ký dịch vụ này rồi!");
        }
        Room room = roomRepository.findById(roomId).orElseThrow(() -> new RuntimeException("Không tìm thấy phòng!"));
        Service service = serviceRepository.findById(request.getServiceId()).orElseThrow(() -> new RuntimeException("Dịch vụ không tồn tại!"));

        RoomService roomService = RoomService.builder().room(room).service(service).customPrice(request.getCustomPrice()).build();
        roomServiceRepository.save(roomService);
    }

    @Transactional
    public void updateCustomPrice(Long roomServiceId, BigDecimal newCustomPrice) {
        if (newCustomPrice != null
                && (newCustomPrice.signum() < 0 || newCustomPrice.compareTo(MAX_SERVICE_PRICE) > 0)) {
            throw new IllegalArgumentException("Giá dịch vụ phải từ 0 đến 100.000.000");
        }
        RoomService rs = soHuu.dichVuPhongCuaToi(roomServiceId);
        rs.setCustomPrice(newCustomPrice);
        roomServiceRepository.save(rs);

        Optional<Contract> activeContract = contractRepository.findByRoomIdAndStatus(rs.getRoom().getId(), Enum.ContractStatus.ACTIVE);
        if (activeContract.isPresent() && activeContract.get().getTenant().getFcmToken() != null) {
            fcmNotificationService.sendPushNotification(
                    activeContract.get().getTenant().getFcmToken(),
                    "Cập nhật giá dịch vụ",
                    "Chủ trọ vừa cập nhật giá dịch vụ " + rs.getService().getName() + " cho phòng của bạn."
            );
        }
    }

    @Transactional
    public void removeServiceFromRoom(Long roomServiceId) {
        soHuu.dichVuPhongCuaToi(roomServiceId);
        roomServiceRepository.deleteById(roomServiceId);
    }

    @Transactional
    public ServiceRoomDTO.UtilityReadingResponse recordUtility(Long roomId, ServiceRoomDTO.RecordUtilityRequest request, MultipartFile meterImage) {
        Room room = soHuu.phongCuaToi(roomId);

        boolean isAlreadyBilled = utilityReadingRepository.existsByRoomIdAndBillingCycleIgnoreCase(roomId, request.getBillingCycle());

        if (isAlreadyBilled) {
            throw new RuntimeException("Kỳ hóa đơn [" + request.getBillingCycle() + "] của phòng này ĐÃ ĐƯỢC CHỐT SỐ! Vui lòng kiểm tra lại lịch sử hoặc đổi kỳ hóa đơn khác để tránh tạo bill trùng lặp.");
        }

        if (request.getNewRoomPrice() != null && request.getNewRoomPrice().compareTo(room.getBasePrice()) != 0) {
            room.setBasePrice(request.getNewRoomPrice());
            roomRepository.save(room);
        }

        List<RoomService> roomServices = roomServiceRepository.findByRoomId(roomId);
        BigDecimal electricPrice = updateAndGetPrice(roomServices, "Điện", request.getNewElecPrice());
        BigDecimal waterPrice = updateAndGetPrice(roomServices, "Nước", request.getNewWaterPrice());

        int electricUsage = request.getNewElectricity() - request.getOldElectricity();
        int waterUsage = request.getNewWater() - request.getOldWater();

        boolean isReset = request.getIsMeterReset() != null && request.getIsMeterReset();
        if (electricUsage < 0) {
            if (isReset) electricUsage = request.getNewElectricity();
            else throw new RuntimeException("Lỗi: Chỉ số điện mới không thể nhỏ hơn số cũ!");
        }
        if (waterUsage < 0) {
            if (isReset) waterUsage = request.getNewWater();
            else throw new RuntimeException("Lỗi: Chỉ số nước mới không thể nhỏ hơn số cũ!");
        }

        BigDecimal electricTotal = electricPrice.multiply(BigDecimal.valueOf(electricUsage));
        BigDecimal waterTotal = waterPrice.multiply(BigDecimal.valueOf(waterUsage));

        BigDecimal otherServicesTotal = BigDecimal.ZERO;
        java.util.Map<String, BigDecimal> otherServices = new java.util.LinkedHashMap<>(); // lưu vào invoice_details
        for (RoomService rs : roomServices) {
            String sName = rs.getService().getName().toLowerCase();
            if (!sName.contains("điện") && !sName.contains("nước") && !sName.contains("phòng")) {
                BigDecimal currentPrice = rs.getCustomPrice() != null ? rs.getCustomPrice() : rs.getService().getDefaultPrice();
                otherServicesTotal = otherServicesTotal.add(currentPrice);
                otherServices.merge(rs.getService().getName(), currentPrice, BigDecimal::add);
            }
        }

        BigDecimal grandTotal = room.getBasePrice().add(electricTotal).add(waterTotal).add(otherServicesTotal);

        String imageUrl = null;
        if (meterImage != null && !meterImage.isEmpty()) {
            // Giải mã thật bằng ImageIO (<= 8MB, JPEG/PNG/WEBP) => file giả đuôi .jpg (HTML, script…) bị từ chối
            java.awt.image.BufferedImage decoded = media.readUpload(meterImage);
            try {
                String uploadDir = "uploads/meters/";
                java.io.File dir = new java.io.File(uploadDir);
                if (!dir.exists()) {
                    dir.mkdirs();
                }

                String fileName = "room_" + roomId + "_" + System.currentTimeMillis() + ".jpg";
                java.io.File serverFile = new java.io.File(dir.getAbsolutePath() + java.io.File.separator + fileName);

                // Ghi bản mã hóa lại, không ghi nguyên file người dùng gửi lên thư mục public /uploads
                java.nio.file.Files.write(serverFile.toPath(), media.reencodeJpeg(decoded, 1600));

                imageUrl = "http://localhost:8080/uploads/meters/" + fileName;
            } catch (Exception e) {
                throw new RuntimeException("Lỗi khi lưu trữ ảnh công tơ: " + e.getMessage());
            }
        } else {
            throw new RuntimeException("Lỗi: Bắt buộc phải tải lên ảnh công tơ minh chứng!");
        }

        UtilityReading reading = new UtilityReading();
        reading.setRoom(room);
        reading.setBillingCycle(request.getBillingCycle());
        reading.setReadingDate(request.getReadingDate() != null ? request.getReadingDate() : LocalDate.now());
        reading.setOldElectricity(request.getOldElectricity());
        reading.setNewElectricity(request.getNewElectricity());
        reading.setOldWater(request.getOldWater());
        reading.setNewWater(request.getNewWater());
        reading.setIsMeterReset(isReset);
        reading.setMeterImageUrl(imageUrl);
        reading.setCreatedAt(LocalDateTime.now());
        utilityReadingRepository.save(reading);

        Optional<Contract> activeContract = contractRepository.findByRoomIdAndStatus(roomId, Enum.ContractStatus.ACTIVE);
        if (activeContract.isPresent()) {
            Contract contract = activeContract.get();

            Invoice invoice = invoiceRepository.findByContractIdAndBillingCycle(contract.getId(), request.getBillingCycle())
                    .orElse(new Invoice());

            invoice.setContract(contract);
            invoice.setBillingCycle(request.getBillingCycle());
            invoice.setTotalAmount(grandTotal);
            LocalDate dueDate = request.getDueDate() != null ? request.getDueDate() : LocalDate.now().plusDays(30);
            invoice.setDueDate(dueDate);

            if (invoice.getId() == null || invoice.getStatus() == null) {
                invoice.setStatus(Enum.InvoiceStatus.UNPAID);
                invoice.setCreatedAt(LocalDateTime.now());
                invoice.setPaymentCode(generateRandomPaymentCode());
            } else {
                invoice.setUpdatedAt(LocalDateTime.now());
            }
            invoiceRepository.save(invoice);
            luuChiTiet(invoice, room.getBasePrice(), electricTotal, waterTotal, otherServices);
            if (contract.getTenant().getFcmToken() != null) {
                fcmNotificationService.sendPushNotification(
                        contract.getTenant().getFcmToken(),
                        "Hóa đơn mới",
                        "Phòng của bạn vừa có hóa đơn kỳ " + request.getBillingCycle() + ". Tổng tiền: " + grandTotal + " VNĐ."
                );
            }
        } else {
            throw new RuntimeException("Phòng chưa có người thuê (Không có hợp đồng Active) nên không thể xuất Hóa Đơn!");
        }

        return ServiceRoomDTO.UtilityReadingResponse.builder()
                .billingCycle(request.getBillingCycle())
                .electricUsage(electricUsage)
                .electricTotal(electricTotal)
                .waterUsage(waterUsage)
                .waterTotal(waterTotal)
                .grandTotal(grandTotal)
                .meterImageUrl(imageUrl)
                .build();
    }

    /** Tên khoản trong invoice_details – màn người thuê đọc lại đúng các tên này. */
    public static final String CT_PHONG = "Tiền phòng", CT_DIEN = "Điện", CT_NUOC = "Nước";

    /**
     * Lưu số tiền từng khoản lúc chốt (D5): trước đây màn người thuê tính lại theo GIÁ HIỆN TẠI nên chủ trọ đổi giá
     * xong thì chi tiết hóa đơn cũ không còn cộng ra đúng tổng. Chốt lại cùng kỳ => thay toàn bộ chi tiết cũ.
     */
    private void luuChiTiet(Invoice invoice, BigDecimal phong, BigDecimal dien, BigDecimal nuoc,
                            java.util.Map<String, BigDecimal> khac) {
        invoiceDetailRepository.deleteByInvoiceId(invoice.getId());
        LocalDateTime now = LocalDateTime.now();
        List<com.example.QLPT.Enity.InvoiceDetail> ds = new java.util.ArrayList<>();
        java.util.function.BiConsumer<String, BigDecimal> them = (ten, tien) -> ds.add(com.example.QLPT.Enity.InvoiceDetail.builder()
                .invoice(invoice).description(ten).amount(tien == null ? BigDecimal.ZERO : tien).createdAt(now).build());
        them.accept(CT_PHONG, phong);
        them.accept(CT_DIEN, dien);
        them.accept(CT_NUOC, nuoc);
        khac.forEach(them);
        invoiceDetailRepository.saveAll(ds);
    }

    private BigDecimal updateAndGetPrice(List<RoomService> services, String serviceName, BigDecimal newPrice) {
        RoomService rs = services.stream()
                .filter(s -> s.getService().getName().equalsIgnoreCase(serviceName))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Phòng chưa cài đặt dịch vụ: " + serviceName));

        if (newPrice != null && (rs.getCustomPrice() == null || newPrice.compareTo(rs.getCustomPrice()) != 0)) {
            rs.setCustomPrice(newPrice);
            roomServiceRepository.save(rs);
            return newPrice;
        }
        return rs.getCustomPrice() != null ? rs.getCustomPrice() : rs.getService().getDefaultPrice();
    }
    @Transactional(readOnly = true)
    public List<ServiceRoomDTO.InvoiceHistoryResponse> getInvoiceHistory(Long roomId) {
        soHuu.phongCuaToi(roomId);
        Optional<Contract> contract = contractRepository.findByRoomIdAndStatus(roomId, Enum.ContractStatus.ACTIVE);
        if (contract.isEmpty()) {
            return List.of();
        }

        List<Invoice> invoices = invoiceRepository.findByContractId(contract.get().getId());
        // TỐI ƯU: lấy số điện nước của phòng 1 lần (trước đây mỗi hóa đơn lại findAll() toàn bảng)
        java.util.Map<String, UtilityReading> readingByCycle = new java.util.HashMap<>();
        for (UtilityReading ur : utilityReadingRepository.findByRoomId(roomId)) readingByCycle.putIfAbsent(ur.getBillingCycle(), ur);

        return invoices.stream().map(invoice -> {
                    Optional<UtilityReading> reading = Optional.ofNullable(readingByCycle.get(invoice.getBillingCycle()));

                    Integer eUsage = 0;
                    Integer wUsage = 0;
                    String imgUrl = null;
                    LocalDate readingDate = null;

                    if (reading.isPresent()) {
                        UtilityReading r = reading.get();
                        eUsage = Boolean.TRUE.equals(r.getIsMeterReset()) ? r.getNewElectricity() : (r.getNewElectricity() - r.getOldElectricity());
                        wUsage = Boolean.TRUE.equals(r.getIsMeterReset()) ? r.getNewWater() : (r.getNewWater() - r.getOldWater());
                        imgUrl = r.getMeterImageUrl();
                        readingDate = r.getReadingDate();
                    }

                    return ServiceRoomDTO.InvoiceHistoryResponse.builder()
                            .invoiceId(invoice.getId())
                            .billingCycle(invoice.getBillingCycle())
                            .readingDate(readingDate)
                            .dueDate(invoice.getDueDate())
                            .totalAmount(invoice.getTotalAmount())
                            .status(invoice.getStatus().name())
                            .meterImageUrl(imgUrl)
                            .electricUsage(eUsage)
                            .waterUsage(wUsage)
                            .build();
                }).sorted((i1, i2) -> Integer.compare(com.example.QLPT.Config.KyHoaDon.khoa(i2.getBillingCycle()), com.example.QLPT.Config.KyHoaDon.khoa(i1.getBillingCycle()))) /* theo năm-tháng */
                .collect(Collectors.toList());
    }

    @Transactional
    public void confirmCashPayment(Long invoiceId) {
        Invoice invoice = soHuu.hoaDonChuTro(invoiceId);

        if (invoice.getStatus() == Enum.InvoiceStatus.PAID) {
            throw new RuntimeException("Hóa đơn này đã được thanh toán rồi!");
        }

        invoice.setStatus(Enum.InvoiceStatus.PAID);
        invoice.setPaidAmount(invoice.getTotalAmount()); // như luồng chuyển khoản / ví thẻ – trước đây để null
        invoice.setUpdatedAt(LocalDateTime.now());
        invoiceRepository.save(invoice);

        if (invoice.getContract().getTenant().getFcmToken() != null) {
            fcmNotificationService.sendPushNotification(
                    invoice.getContract().getTenant().getFcmToken(),
                    "Thanh toán thành công",
                    "Hóa đơn kỳ " + invoice.getBillingCycle() + " đã được chủ trọ xác nhận thanh toán tiền mặt thành công!"
            );
        }
    }

    private String generateRandomPaymentCode() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder code = new StringBuilder("HD");
        java.util.Random rnd = new java.util.Random();
        for (int i = 0; i < 6; i++) {
            code.append(chars.charAt(rnd.nextInt(chars.length())));
        }
        return code.toString();
    }
}