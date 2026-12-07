# Rà soát validate input – backend

> Bảng kê do agent `agy` lập (đọc code, chưa chạy); các mục mức CAO đã được kiểm chứng lại trên code trước khi sửa.
>
> **Trạng thái mức CAO (2026-12-07):**
> | # | Mục | Trạng thái |
> |---|---|---|
> | 1 | Webhook SePay không xác thực | ✅ Đã sửa – `dfa7bcb` |
> | 2 | Giá dịch vụ phòng nhận số âm | ✅ Đã sửa – `0ef259c` |
> | 3 | Upload ảnh công tơ không kiểm loại/kích thước | ✅ Đã sửa – `0ef259c` |
> | 4a | Kiosk không kiểm định dạng PIN | ✅ Đã sửa – `187aa2b` (kiểm tập trung ở CardBridgeClient) |
> | 4b | `/api/kiosk/**` public, gọi được nạp tiền không cần xác thực máy | ✅ Đã sửa – kiosk ký HMAC khóa riêng của máy `cd99aa3` |
> | 5 | Chủ trọ đọc thẻ / kiểm PIN không kiểm định dạng | ✅ Đã sửa – `187aa2b` |
> | 6 | Chủ trọ thấy toàn bộ khách thuê của chủ trọ khác | ✅ Đã sửa – `4d6606a` |
> | 7 | Đồng bộ offline: mượn đồ khác khu, ghi giao dịch số âm | ✅ Đã sửa – `216fa27` |
> | 8 | Biên lai ví không kiểm ngưỡng số dư | ✅ Đã sửa – `216fa27` |
>
> Card Bridge và chip (ngoài phạm vi bảng này) cũng đã được validate: `099d689`, `d53c6b4`.
>
> **Trạng thái mức TRUNG BÌNH / THẤP:**
> | Nhóm | Trạng thái |
> |---|---|
> | SĐT, CCCD, họ tên, ngày sinh `@Past`, PIN, URL ảnh (quản lý khách, hồ sơ, thẻ, quên PIN) | ✅ `55c27ec` |
> | `@Size` cho mọi chuỗi (147 trường DTO thẻ, mô tả/nội quy/tiện ích, ảnh base64), FCM token, `@Valid` cho 38 body API thẻ | ✅ `ce9ec75` |
> | Ngày kết thúc > bắt đầu, hạn thanh toán ≥ ngày chốt, số công tơ mới ≥ cũ, trần tiền/diện tích/số người | ✅ `27addbc` |
> | Enum trạng thái user (`@Pattern`) / phòng (đổi trạng thái phải khớp hợp đồng); body `offlineSync` sai kiểu | ✅ `55c27ec`, `7fe89cd` |
> | Cache ảnh demo không giới hạn; tràn số phân trang demo | ✅ `c5e2379` |
> | Tủ bưu kiện trên khu trọ đã xóa | ✅ `b222c47` |
> | Trùng số phòng khi sửa; phân trang thẻ; mã cửa yếu; `SharedItem` Map; `cancelOtp` | ✔ Kiểm lại: code đã xử lý sẵn (`existsByPropertyIdAndRoomNumber`, `Math.min(50,…)`, `SecureRandom`, service tự kiểm tên/số lượng, tra map + kiểm chủ) – không cần sửa |
> | `@Positive` cho path id | Bỏ qua: id âm chỉ dẫn tới “không tìm thấy” (400/404), không có tác hại |

# Kiểm toán Validation & Đầu vào API (Backend QLPT)

Tài liệu rà soát validation cho toàn bộ endpoint trong 20 class `@RestController` thuộc `backend/src/main/java/com/example/QLPT`.

> **Ghi chú quy tắc:**
> - **Validate hiện có**: liệt kê annotation `jakarta.validation` trên trường DTO kèm trạng thái kích hoạt (`@Valid` ở controller) và/hoặc kiểm tra thủ công trong controller/service (`file:line`).
> - Các controller không có `@Valid` hoặc nhận `Map` / `String` rồi tự parse JSON khiến bean validation không chạy được ghi rõ.

---

## 1. LandlordManageController (`/api/landlord/manage`)

File: `backend/src/main/java/com/example/QLPT/Funsion/landlady/AddBoardingHouse/LandlordManageController.java`  
DTO: `LandlordManageDTOs.java` | Service: `LandlordManageService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `POST /api/landlord/manage/properties` (`LandlordManageController.java:16-17`) | `@Valid @RequestBody CreatePropertyDTO` | `name` | `@NotBlank`, `@Size(max=255)` + `@Valid` (`LandlordManageDTOs.java:13`) | Không giới hạn min length / không trim trước khi lưu (`LandlordManageService.java:47`) |
| `POST /api/landlord/manage/properties` | `@Valid @RequestBody CreatePropertyDTO` | `address` | `@NotBlank`, `@Size(max=255)` + `@Valid` (`LandlordManageDTOs.java:15`) | Không trim trước khi lưu |
| `POST /api/landlord/manage/properties` | `@Valid @RequestBody CreatePropertyDTO` | `description` | Không có (`LandlordManageDTOs.java:17`) | Chuỗi không giới hạn độ dài (`@Size`) |
| `POST /api/landlord/manage/properties` | `@Valid @RequestBody CreatePropertyDTO` | `rules` | Không có (`LandlordManageDTOs.java:18`) | Chuỗi không giới hạn độ dài (`@Size`) |
| `POST /api/landlord/manage/properties` | `@Valid @RequestBody CreatePropertyDTO` | `billingDay` | `@Min(1)`, `@Max(31)` + `@Valid` (`LandlordManageDTOs.java:19`) | Cho phép `null` (thiếu `@NotNull` nếu bắt buộc) |
| `POST /api/landlord/manage/properties` | `@Valid @RequestBody CreatePropertyDTO` | `paymentDeadlineDay` | `@Min(1)`, `@Max(31)` + `@Valid` (`LandlordManageDTOs.java:21`) | Không kiểm logic ngày hạn thanh toán so với `billingDay` |
| `POST /api/landlord/manage/rooms` (`LandlordManageController.java:26-27`) | `@Valid @RequestBody CreateRoomDTO` | `propertyId` | `@NotNull`, `@Positive` + `@Valid` (`LandlordManageDTOs.java:28`); `createRoom()` kiểm tồn tại & quyền chủ trọ (`LandlordManageService.java:66-71`) | Không |
| `POST /api/landlord/manage/rooms` | `@Valid @RequestBody CreateRoomDTO` | `roomNumber` | `@NotBlank`, `@Size(max=255)` + `@Valid` (`LandlordManageDTOs.java:30`); `createRoom()` kiểm trùng (`LandlordManageService.java:73-75`) | Độ dài max 255 quá lớn so với UI/chip thẻ; không trim |
| `POST /api/landlord/manage/rooms` | `@Valid @RequestBody CreateRoomDTO` | `area` | `@Positive` + `@Valid` (`LandlordManageDTOs.java:32`) | Không chặn giá trị quá lớn (`@DecimalMax`) |
| `POST /api/landlord/manage/rooms` | `@Valid @RequestBody CreateRoomDTO` | `maxCapacity` | `@Positive` + `@Valid` (`LandlordManageDTOs.java:34`) | Không chặn số người tối đa quá lớn (`@Max`) |
| `POST /api/landlord/manage/rooms` | `@Valid @RequestBody CreateRoomDTO` | `basePrice` | `@NotNull`, `@PositiveOrZero` + `@Valid` (`LandlordManageDTOs.java:36`) | Cho phép giá phòng `= 0` và không chặn giá quá lớn (`@DecimalMax`) |
| `POST /api/landlord/manage/rooms` | `@Valid @RequestBody CreateRoomDTO` | `amenities` | Không có (`LandlordManageDTOs.java:38`) | Chuỗi không giới hạn độ dài (`@Size`) |
| `POST /api/landlord/manage/assign-tenant` (`LandlordManageController.java:36-37`) | `@Valid @RequestBody AssignTenantDTO` | `roomId` | `@NotNull`, `@Positive` + `@Valid` (`LandlordManageDTOs.java:44`); `assignTenantToRoom()` kiểm quyền & `AVAILABLE` (`LandlordManageService.java:99-107`) | Không |
| `POST /api/landlord/manage/assign-tenant` | `@Valid @RequestBody AssignTenantDTO` | `tenantEmail` | `@NotBlank`, `@Email`, `@Size(max=255)` + `@Valid` (`LandlordManageDTOs.java:46`); `assignTenantToRoom()` kiểm tồn tại & `Role.TENANT` (`LandlordManageService.java:109-114`) | Không kiểm trạng thái tài khoản (`ACTIVE`) và có đang thuê phòng khác không |
| `POST /api/landlord/manage/assign-tenant` | `@Valid @RequestBody AssignTenantDTO` | `startDate` | Không có; fallback `LocalDate.now()` nếu null (`LandlordManageService.java:119`) | Không kiểm logic ngày bắt đầu hợp lệ |
| `POST /api/landlord/manage/assign-tenant` | `@Valid @RequestBody AssignTenantDTO` | `endDate` | Không có (`LandlordManageDTOs.java:49`, `LandlordManageService.java:120`) | Không kiểm `endDate` phải sau `startDate` (có thể gán `endDate < startDate`) |
| `POST /api/landlord/manage/assign-tenant` | `@Valid @RequestBody AssignTenantDTO` | `deposit` | `@PositiveOrZero` + `@Valid` (`LandlordManageDTOs.java:50`); fallback `0` nếu null (`LandlordManageService.java:121`) | Không chặn tiền cọc quá lớn (`@DecimalMax`) |
| `POST /api/landlord/manage/rooms/bulk` (`LandlordManageController.java:45-46`) | `@Valid @RequestBody CreateMultipleRoomsDTO` | `propertyId` | `@NotNull`, `@Positive` + `@Valid` (`LandlordManageDTOs.java:56`); `createMultipleRooms()` kiểm tồn tại & quyền (`LandlordManageService.java:141-146`) | Không |
| `POST /api/landlord/manage/rooms/bulk` | `@Valid @RequestBody CreateMultipleRoomsDTO` | `numberOfFloors` | `@NotNull`, `@Min(1)`, `@Max(100)` + `@Valid` (`LandlordManageDTOs.java:58`) | Kết hợp với `roomsPerFloor` tối đa 9.900 phòng/request (nguy cơ nặng DB) |
| `POST /api/landlord/manage/rooms/bulk` | `@Valid @RequestBody CreateMultipleRoomsDTO` | `roomsPerFloor` | `@NotNull`, `@Min(1)`, `@Max(99)` + `@Valid` (`LandlordManageDTOs.java:60`) | Không |
| `POST /api/landlord/manage/rooms/bulk` | `@Valid @RequestBody CreateMultipleRoomsDTO` | `area`, `maxCapacity` | `@Positive` + `@Valid` (`LandlordManageDTOs.java:64-67`) | Không chặn quá lớn (`@DecimalMax` / `@Max`) |
| `POST /api/landlord/manage/rooms/bulk` | `@Valid @RequestBody CreateMultipleRoomsDTO` | `basePrice` | `@NotNull`, `@PositiveOrZero` + `@Valid` (`LandlordManageDTOs.java:68`) | Cho phép `0` và không chặn quá lớn (`@DecimalMax`) |
| `POST /api/landlord/manage/rooms/bulk` | `@Valid @RequestBody CreateMultipleRoomsDTO` | `amenities` | Không có (`LandlordManageDTOs.java:70`) | Chuỗi không giới hạn độ dài (`@Size`) |
| `PUT /api/landlord/manage/rooms/{id}` (`LandlordManageController.java:54-55`) | `@PathVariable Long id`, `@Valid @RequestBody UpdateRoomDTO` | `id` (`PathVariable`) | `updateRoom()` kiểm tồn tại & quyền (`LandlordManageService.java:184-189`) | Thiếu `@Positive` trên `@PathVariable` |
| `PUT /api/landlord/manage/rooms/{id}` | `@Valid @RequestBody UpdateRoomDTO` | `roomNumber` | `@Size(max=255)` + `@Valid` (`LandlordManageDTOs.java:74`); `updateRoom()` kiểm trùng nếu khác cũ (`LandlordManageService.java:191-196`) | Nếu gửi `""` hoặc `"   "` vẫn ghi đè tên phòng thành rỗng (thiếu kiểm blank) |
| `PUT /api/landlord/manage/rooms/{id}` | `@Valid @RequestBody UpdateRoomDTO` | `area`, `maxCapacity`, `basePrice` | `@Positive` / `@PositiveOrZero` + `@Valid` (`LandlordManageDTOs.java:76-81`) | Không chặn quá lớn |
| `PUT /api/landlord/manage/rooms/{id}` | `@Valid @RequestBody UpdateRoomDTO` | `amenities` | Không có (`LandlordManageDTOs.java:82`) | Chuỗi không giới hạn độ dài (`@Size`) |
| `PUT /api/landlord/manage/rooms/{id}` | `@Valid @RequestBody UpdateRoomDTO` | `status` | `updateRoom()` parse `Enum.RoomStatus.valueOf(dto.getStatus())` (`LandlordManageService.java:203-209`) | Không trim/uppercase; cho phép đổi trạng thái phòng tự do kể cả khi đang có hợp đồng ACTIVE |
| `PUT /api/landlord/manage/rooms/{roomId}/checkout` (`LandlordManageController.java:64-65`) | `@PathVariable Long roomId` | `roomId` | `checkoutTenant()` kiểm quyền, hợp đồng ACTIVE, hóa đơn chưa trả (`LandlordManageService.java:224-240`) | Thiếu `@Positive` trên `@PathVariable` |

---

## 2. DemoDataController (`/api/landlord/demo`)

File: `backend/src/main/java/com/example/QLPT/Funsion/landlady/Demo/DemoDataController.java`  
Service: `DemoDataService.java` (Lưu ý: `/api/landlord/demo/img/**` nằm trong `PUBLIC_ENDPOINTS` tại `EndpointConstants.java:16`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `POST /api/landlord/demo/seed` (`DemoDataController.java:21-26`) | `@RequestParam` `properties`, `roomsPerProperty`, `months`, `logsPerCard` | Tất cả params | `DemoDataService.seed()` gọi `clamp()` (`properties` 1..100, `roomsPerProperty` 1..100, `months` 1..24, `logsPerCard` 0..300) (`DemoDataService.java:68-71`) | Không báo lỗi 400 nếu truyền số âm/quá lớn (tự clamp); ngưỡng tối đa 10.000 phòng × 24 tháng dễ gây OOM/timeout |
| `DELETE /api/landlord/demo/seed` (`DemoDataController.java:30`) | Không có | — | Lấy chủ trọ từ SecurityContext (`DemoDataService.java:233-235`) | Không |
| `GET /api/landlord/demo/stats` (`DemoDataController.java:35`) | Không có | — | Lấy chủ trọ từ SecurityContext (`DemoDataService.java:272`) | Không |
| `GET /api/landlord/demo/feed` (`DemoDataController.java:41-45`) | `@RequestParam` `page`, `size`, `total` | `page` | Không có (`DemoDataService.java:290-296`) | **Không chặn `page < 0`**: nếu `page < 0` và `size > 0` thì `from = page * size` âm, tạo id và tên khu trọ âm |
| `GET /api/landlord/demo/feed` | `@RequestParam` `page`, `size`, `total` | `size`, `total` | `feed()` gọi `clamp(total, 1, 50_000)` và `clamp(size, 1, 50_000)` (nếu `size <= 0` trả tất cả `total`) (`DemoDataService.java:291-294`) | Không báo lỗi 400 khi âm/vượt ngưỡng; cho phép trả tới 50.000 bản ghi/request |
| `GET /api/landlord/demo/img/{id}` (`DemoDataController.java:49-50`) | `@PathVariable int id`, `@RequestParam int w` | `id`, `w` | `image()` gọi `clamp(width, 200, 2400)` và `Math.floorMod(id, 24)` (`DemoDataService.java:332-333`) | Endpoint public (`EndpointConstants.java:16`), cache `imageCache` (`ConcurrentHashMap` không giới hạn tại `DemoDataService.java:329`) lưu mọi giá trị `w` từ 200..2400 × 24 biến thể -> nguy cơ tràn RAM nếu quét nhiều giá trị `w` |

---

## 3. Manage_User_Controller (`/api/landlady/users`)

File: `backend/src/main/java/com/example/QLPT/Funsion/landlady/Manage_User/Manage_User_Controller.java`  
DTO: `Manage_User_DTO.java` | Service: `Manage_User_Service.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlady/users` (`Manage_User_Controller.java:18`) | Không có | — | `getAllUsers()` lọc `Role.TENANT` (`Manage_User_Service.java:43-44`) | Chủ trọ thấy danh sách toàn bộ tài khoản TENANT trên hệ thống kể cả khách chưa thuê của mình |
| `GET /api/landlady/users/{id}` (`Manage_User_Controller.java:23-24`) | `@PathVariable Long id` | `id` | `khachCuaToi(id)` kiểm `Role.TENANT` & không đang thuê ở khu trọ khác (`Manage_User_Service.java:221-230`) | Thiếu `@Positive` trên `@PathVariable` |
| `POST /api/landlady/users` (`Manage_User_Controller.java:28-29`) | `@Valid @RequestBody Manage_User_DTO` | `fullName` | `@Size(max=255)` + `@Valid` (`Manage_User_DTO.java:16`) | Thiếu `@NotBlank`, không kiểm ký tự hợp lệ (`@Pattern` như `RegisterDTO`), max=255 dài hơn 100 |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `email` | `@Email`, `@Size(max=255)` + `@Valid` (`Manage_User_DTO.java:18`); `createUser()` kiểm `null/isBlank` và trùng email (`Manage_User_Service.java:101-106`) | Thiếu `@NotBlank` trên DTO |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `phoneNumber` | `@Size(max=255)` + `@Valid` (`Manage_User_DTO.java:20`) | **Không kiểm định dạng SĐT** (`^0\d{9}$`), không `@NotBlank`, max 255 quá lớn |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `identityCard` | `@Size(max=255)` + `@Valid` (`Manage_User_DTO.java:22`) | **Không kiểm định dạng CCCD/CMND** (`^(\d{9}\|\d{12})$`), không `@NotBlank`, max 255 quá lớn |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `role` | `createUser()` ép cứng `Enum.Role.TENANT` (`Manage_User_Service.java:113`) | `mapToEntity()` nhận chuỗi bất kỳ, sai enum thì âm thầm rơi về `TENANT` (`Manage_User_Service.java:287-293`) |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `status` | `mapToEntity()` parse `Enum.UserStatus.valueOf`, lỗi thì gán `ACTIVE` (`Manage_User_Service.java:295-301`) | Enum nhận chuỗi tùy ý (chuỗi rác âm thầm thành `ACTIVE` thay vì báo lỗi) |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `dateOfBirth` | `@Past` + `@Valid` (`Manage_User_DTO.java:28`); `createUser()` kiểm `null` (`Manage_User_Service.java:117`) | Không kiểm giới hạn tuổi hợp lý |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `hometown` | `@Size(max=100)` + `@Valid` (`Manage_User_DTO.java:30`); `createUser()` kiểm `null/isBlank` (`Manage_User_Service.java:118`) | Không |
| `POST /api/landlady/users` | `@Valid @RequestBody Manage_User_DTO` | `photoBase64` | `createUser()` gọi `storage.readBase64()` kiểm non-blank, giải mã Base64, `<= 8MB`, `ImageIO.read` (`Manage_User_Service.java:119`, `MediaStorageService.java:77-94`) | Không giới hạn độ dài chuỗi Base64 trên DTO trước khi đọc/decode |
| `PUT /api/landlady/users/{id}` (`Manage_User_Controller.java:38-39`) | `@PathVariable Long id`, `@Valid @RequestBody Manage_User_DTO` | `id` (`PathVariable`) | `khachCuaToi(id)` kiểm quyền (`Manage_User_Service.java:127`) | Thiếu `@Positive` |
| `PUT /api/landlady/users/{id}` | `@Valid @RequestBody Manage_User_DTO` | `fullName`, `phoneNumber`, `identityCard` | `@Size(max=255)` + `@Valid` (`Manage_User_DTO.java:16,20,22`) | `updateUser()` gán trực tiếp kể cả khi `null` làm mất dữ liệu cũ (`Manage_User_Service.java:129-131`); **không kiểm định dạng SĐT/CCCD** |
| `PUT /api/landlady/users/{id}` | `@Valid @RequestBody Manage_User_DTO` | `status` | `updateUser()` gọi `Enum.UserStatus.valueOf(dto.getStatus())` (`Manage_User_Service.java:135-137`) | Chuỗi sai gây exception thô; không trim/uppercase |
| `PUT /api/landlady/users/{id}` | `@Valid @RequestBody Manage_User_DTO` | `dateOfBirth`, `hometown`, `photoBase64` | `@Past` (`dateOfBirth`), `@Size(max=100)` (`hometown`) + `@Valid`; `photoBase64` nếu có sẽ qua `storage.readBase64()` (`Manage_User_Service.java:140-141`) | Chưa giới hạn size chuỗi Base64 trên DTO; chưa kiểm tuổi hợp lý |
| `GET /api/landlady/users/{id}/history` (`Manage_User_Controller.java:49-50`) | `@PathVariable Long id` | `id` | `khachCuaToi(userId)` (`Manage_User_Service.java:176`) | Thiếu `@Positive` trên `@PathVariable` |

---

## 4. LandlordPropertyController (`/api/landlord/properties`)

File: `backend/src/main/java/com/example/QLPT/Funsion/landlady/Property/LandlordPropertyController.java`  
DTOs: `RoomRequestDTO.java`, `AssignTenantRequestDTO.java` | Service: `LandlordPropertyService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlord/properties/dashboard` (`LandlordPropertyController.java:18`) | Không có | — | Lấy landlord từ SecurityContext (`LandlordPropertyService.java:43-45`) | Không |
| `PUT /api/landlord/properties/rooms/{roomId}` (`LandlordPropertyController.java:24-27`) | `@PathVariable Long roomId`, `@Valid @RequestBody RoomRequestDTO` | `roomId` (`PathVariable`) | `soHuu.phongCuaToi(roomId)` (`LandlordPropertyService.java:103`) | Thiếu `@Positive` trên `@PathVariable` |
| `PUT /api/landlord/properties/rooms/{roomId}` | `@Valid @RequestBody RoomRequestDTO` | `roomNumber` | `@NotBlank`, `@Size(max=255)` + `@Valid` (`RoomRequestDTO.java:9-10`) | `updateRoom()` **không kiểm trùng `roomNumber`** trong cùng khu trọ (`LandlordPropertyService.java:105`); max 255 quá lớn |
| `PUT /api/landlord/properties/rooms/{roomId}` | `@Valid @RequestBody RoomRequestDTO` | `basePrice` | `@NotNull`, `@PositiveOrZero` + `@Valid` (`RoomRequestDTO.java:11-12`) | Cho phép `0`, không chặn quá lớn (`@DecimalMax`) |
| `DELETE /api/landlord/properties/rooms/{roomId}` (`LandlordPropertyController.java:32-33`) | `@PathVariable Long roomId` | `roomId` | `soHuu.phongCuaToi(roomId)` & chặn xóa khi `RENTED` (`LandlordPropertyService.java:122-126`) | Thiếu `@Positive` trên `@PathVariable` |
| `POST /api/landlord/properties/rooms/{roomId}/assign-tenant` (`LandlordPropertyController.java:39-42`) | `@PathVariable Long roomId`, `@Valid @RequestBody AssignTenantRequestDTO` | `roomId` (`PathVariable`) | `soHuu.phongCuaToi(roomId)` & kiểm `AVAILABLE` (`LandlordPropertyService.java:133-137`) | Thiếu `@Positive` trên `@PathVariable` |
| `POST /api/landlord/properties/rooms/{roomId}/assign-tenant` | `@Valid @RequestBody AssignTenantRequestDTO` | `tenantId` | `@NotNull`, `@Positive` + `@Valid` (`AssignTenantRequestDTO.java:10`); kiểm tồn tại & `Role.TENANT` (`LandlordPropertyService.java:139-145`) | Không kiểm trạng thái `ACTIVE` của tài khoản khách |
| `POST /api/landlord/properties/rooms/{roomId}/assign-tenant` | `@Valid @RequestBody AssignTenantRequestDTO` | `depositAmount` | `@PositiveOrZero` + `@Valid` (`AssignTenantRequestDTO.java:12`); null -> `0` (`LandlordPropertyService.java:153`) | Không chặn tiền cọc quá lớn (`@DecimalMax`) |
| `POST /api/landlord/properties/rooms/{roomId}/assign-tenant` | `@Valid @RequestBody AssignTenantRequestDTO` | `startDate` | Không có; null -> `LocalDate.now()` (`LandlordPropertyService.java:155`) | Không kiểm logic ngày bắt đầu |
| `POST /api/landlord/properties/rooms/{roomId}/remove-tenant` (`LandlordPropertyController.java:48-49`) | `@PathVariable Long roomId` | `roomId` | `soHuu.phongCuaToi(roomId)`, kiểm `RENTED`, hợp đồng `ACTIVE` & hóa đơn chưa thanh toán (`LandlordPropertyService.java:164-178`) | Thiếu `@Positive` trên `@PathVariable` |

---

## 5. ServiceRoomController (`/api/landlord/room-services`)

File: `backend/src/main/java/com/example/QLPT/Funsion/landlady/ServiceRoom/ServiceRoomController.java`  
DTO: `ServiceRoomDTO.java` | Service: `ServiceRoomService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlord/room-services/catalog` (`ServiceRoomController.java:19`) | Không có | — | — | Không |
| `POST /api/landlord/room-services/catalog` (`ServiceRoomController.java:24-25`) | `@Valid @RequestBody CreateCatalogRequest` | `name` | `@NotBlank`, `@Size(max=255)` + `@Valid` (`ServiceRoomDTO.java:20`) | `createCatalogService()` không kiểm trùng tên dịch vụ (`ServiceRoomService.java:65-73`) |
| `POST /api/landlord/room-services/catalog` | `@Valid @RequestBody CreateCatalogRequest` | `unit` | `@NotBlank`, `@Size(max=255)` + `@Valid` (`ServiceRoomDTO.java:22`) | Không |
| `POST /api/landlord/room-services/catalog` | `@Valid @RequestBody CreateCatalogRequest` | `defaultPrice` | `@NotNull`, `@PositiveOrZero` + `@Valid` (`ServiceRoomDTO.java:24`) | Không chặn giá quá lớn (`@DecimalMax`) |
| `GET /api/landlord/room-services/billing-status` (`ServiceRoomController.java:31`) | Không có | — | Lấy email từ SecurityContext (`ServiceRoomController.java:33`) | Không |
| `GET /api/landlord/room-services/room/{roomId}` (`ServiceRoomController.java:37-38`) | `@PathVariable Long roomId` | `roomId` | `soHuu.phongCuaToi(roomId)` (`ServiceRoomService.java:100`) | Thiếu `@Positive` |
| `POST /api/landlord/room-services/room/{roomId}` (`ServiceRoomController.java:42-43`) | `@PathVariable Long roomId`, `@Valid @RequestBody AssignRequest` | `roomId` (`PathVariable`) | `soHuu.phongCuaToi(roomId)` (`ServiceRoomService.java:292`) | Thiếu `@Positive` |
| `POST /api/landlord/room-services/room/{roomId}` | `@Valid @RequestBody AssignRequest` | `serviceId` | `@NotNull`, `@Positive` + `@Valid` (`ServiceRoomDTO.java:65`); kiểm tồn tại & trùng (`ServiceRoomService.java:293-297`) | Không |
| `POST /api/landlord/room-services/room/{roomId}` | `@Valid @RequestBody AssignRequest` | `customPrice` | `@PositiveOrZero` + `@Valid` (`ServiceRoomDTO.java:67`) | Không chặn giá quá lớn (`@DecimalMax`) |
| `PUT /api/landlord/room-services/{roomServiceId}/price` (`ServiceRoomController.java:52-53`) | `@PathVariable Long roomServiceId`, `@RequestParam BigDecimal customPrice` | `roomServiceId` (`PathVariable`) | `soHuu.dichVuPhongCuaToi(roomServiceId)` (`ServiceRoomService.java:305`) | Thiếu `@Positive` |
| `PUT /api/landlord/room-services/{roomServiceId}/price` | `@RequestParam(required=false) BigDecimal customPrice` | `customPrice` | Không có (`ServiceRoomController.java:53`, `ServiceRoomService.java:304-317`) | **KHÔNG chặn số âm (`customPrice < 0`) hoặc quá lớn** (dùng trực tiếp để cộng vào hóa đơn!) |
| `DELETE /api/landlord/room-services/{roomServiceId}` (`ServiceRoomController.java:62-63`) | `@PathVariable Long roomServiceId` | `roomServiceId` | `soHuu.dichVuPhongCuaToi(roomServiceId)` (`ServiceRoomService.java:321`) | Thiếu `@Positive` |
| `POST /api/landlord/room-services/room/{roomId}/record-utility` (`ServiceRoomController.java:72-76`) | `@PathVariable Long roomId`, `@Valid @RequestPart("data") RecordUtilityRequest`, `@RequestPart("image") MultipartFile` | `roomId` (`PathVariable`) | `soHuu.phongCuaToi(roomId)` (`ServiceRoomService.java:327`) | Thiếu `@Positive` |
| `POST /api/landlord/room-services/room/{roomId}/record-utility` | `@Valid @RequestPart("data") RecordUtilityRequest` | `billingCycle` | `@NotBlank`, `@Pattern(regexp="(0[1-9]\|1[0-2])-[0-9]{4}")` + `@Valid` (`ServiceRoomDTO.java:73`); `recordUtility()` kiểm trùng kỳ (`ServiceRoomService.java:329-333`) | Không |
| `POST /api/landlord/room-services/room/{roomId}/record-utility` | `@Valid @RequestPart("data") RecordUtilityRequest` | `readingDate`, `dueDate` | Không có; fallback `now()` và `now().plusDays(30)` (`ServiceRoomService.java:396, 416`) | **Không kiểm logic ngày**: cho phép `dueDate` trước `readingDate`/hiện tại |
| `POST /api/landlord/room-services/room/{roomId}/record-utility` | `@Valid @RequestPart("data") RecordUtilityRequest` | `newRoomPrice`, `newElecPrice`, `newWaterPrice` | `@PositiveOrZero` + `@Valid` (`ServiceRoomDTO.java:77-82`) | Không chặn đơn giá quá lớn (`@DecimalMax`) |
| `POST /api/landlord/room-services/room/{roomId}/record-utility` | `@Valid @RequestPart("data") RecordUtilityRequest` | `oldElectricity`, `newElectricity`, `oldWater`, `newWater`, `isMeterReset` | `@NotNull`, `@PositiveOrZero` + `@Valid` (`ServiceRoomDTO.java:83-91`); `recordUtility()` chặn `new < old` nếu `isMeterReset != true` (`ServiceRoomService.java:348-355`) | Không chặn số đo quá lớn (`@Max`); không đối chiếu `old*` với chỉ số kỳ trước |
| `POST /api/landlord/room-services/room/{roomId}/record-utility` | `@RequestPart("image") MultipartFile meterImage` | `meterImage` | `recordUtility()` kiểm `meterImage != null && !meterImage.isEmpty()` (`ServiceRoomService.java:372, 390`) | **File upload không kiểm kích thước tối đa trong service, không kiểm loại/MIME/ImageIO** — ghi thẳng mọi bytes thành `.jpg` vào thư mục public `/uploads/meters/` (`ServiceRoomService.java:380-385`) |
| `GET /api/landlord/room-services/room/{roomId}/history` (`ServiceRoomController.java:85-86`) | `@PathVariable Long roomId` | `roomId` | `soHuu.phongCuaToi(roomId)` (`ServiceRoomService.java:464`) | Thiếu `@Positive` |
| `PUT /api/landlord/room-services/invoice/{invoiceId}/pay-cash` (`ServiceRoomController.java:91-92`) | `@PathVariable Long invoiceId` | `invoiceId` | `soHuu.hoaDonChuTro(invoiceId)` & kiểm chưa `PAID` (`ServiceRoomService.java:508-512`) | Thiếu `@Positive` |

---

## 6. LoginController (`/api/auth`)

File: `backend/src/main/java/com/example/QLPT/Funsion/Login/Login/LoginController.java`  
DTO: `LoginDTO.java` | Service: `LoginService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `POST /api/auth/login` (`LoginController.java:20-21`) | `@Valid @RequestBody LoginDTO` | `email` | `@NotBlank`, `@Email`, `@Size(max=255)` + `@Valid` (`LoginDTO.java:12-15`) | Không |
| `POST /api/auth/login` | `@Valid @RequestBody LoginDTO` | `password` | `@NotBlank`, `@Size(min=6, max=72)` + `@Valid` (`LoginDTO.java:17-19`) | Không |
| `POST /api/auth/login` | `@Valid @RequestBody LoginDTO` | `fcmToken` | `@Size(max=4096)`, `@Pattern(regexp="^[a-zA-Z0-9\\-_:]*$")` + `@Valid` (`LoginDTO.java:23-25`) | Không |
| `POST /api/auth/logout-fcm` (`LoginController.java:36-37`) | `Principal` | — | Kiểm `principal != null` (`LoginController.java:38`) | Không |

---

## 7. RegisterController (`/api/auth`)

File: `backend/src/main/java/com/example/QLPT/Funsion/Login/Register/RegisterController.java`  
DTO: `RegisterDTO.java` | Service: `RegisterService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `POST /api/auth/register` (`RegisterController.java:15-16`) | `@Valid @RequestBody RegisterDTO` | `email` | `@NotBlank`, `@Email`, `@Size(max=255)` + `@Valid` (`RegisterDTO.java:9-12`); `registerUser()` kiểm trùng email (`RegisterService.java:31-33`) | Không |
| `POST /api/auth/register` | `@Valid @RequestBody RegisterDTO` | `password` | `@NotBlank`, `@Size(min=6, max=72)` + `@Valid` (`RegisterDTO.java:15-17`) | Không kiểm độ mạnh mật khẩu |
| `POST /api/auth/register` | `@Valid @RequestBody RegisterDTO` | `fullName` | `@NotBlank`, `@Size(max=100)`, `@Pattern(regexp="^[\\p{L}\\s]+$")` + `@Valid` (`RegisterDTO.java:19-23`) | Không |
| `POST /api/auth/register` | `@Valid @RequestBody RegisterDTO` | `phoneNumber` | `@NotBlank`, `@Pattern(regexp="^0\\d{9}$")` + `@Valid` (`RegisterDTO.java:25-28`) | Không kiểm trùng SĐT |
| `POST /api/auth/register` | `@Valid @RequestBody RegisterDTO` | `identityNumber` | `@NotBlank`, `@Pattern(regexp="^(\\d{9}\|\\d{12})$")` + `@Valid` (`RegisterDTO.java:30-33`) | Không kiểm trùng CCCD |
| `POST /api/auth/register` | `@Valid @RequestBody RegisterDTO` | `dateOfBirth` | `@NotNull`, `@Past` + `@Valid` (`RegisterDTO.java:36-38`) | Không kiểm tuổi tối thiểu/tối đa |
| `POST /api/auth/register` | `@Valid @RequestBody RegisterDTO` | `hometown` | `@NotBlank`, `@Size(max=100)` + `@Valid` (`RegisterDTO.java:40-42`) | Không |
| `POST /api/auth/register` | `@Valid @RequestBody RegisterDTO` | `photoBase64` | `@NotBlank` + `@Valid` (`RegisterDTO.java:45`); `registerUser()` -> `storage.readBase64()` kiểm Base64, `<= 8MB`, `ImageIO.read` (`RegisterService.java:55`, `MediaStorageService.java:77-94`) | Không giới hạn `@Size` trên chuỗi Base64 ở DTO trước khi decode |

---

## 8. UpdateInforController (`/api/tenant`)

File: `backend/src/main/java/com/example/QLPT/Funsion/Login/UpdateInfor/UpdateInforController.java`  
DTO: `UpdateInforDTO.java` | Service: `UpdateInforService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `PUT /api/tenant/update-profile` (`UpdateInforController.java:15-16`) | `@Valid @RequestBody UpdateInforDTO` | `fullName` | `@Size(max=255)` + `@Valid` (`UpdateInforDTO.java:10`) | Cho phép chuỗi rỗng `""`, không `@Pattern` như `RegisterDTO`, max 255 dài hơn 100 |
| `PUT /api/tenant/update-profile` | `@Valid @RequestBody UpdateInforDTO` | `phoneNumber` | `@Size(max=255)` + `@Valid` (`UpdateInforDTO.java:12`) | **Không kiểm định dạng SĐT** (`^0\d{9}$`), cho phép chuỗi rỗng/ký tự lạ |
| `PUT /api/tenant/update-profile` | `@Valid @RequestBody UpdateInforDTO` | `identityNumber` | `@Size(max=255)` + `@Valid` (`UpdateInforDTO.java:14`) | **Không kiểm định dạng CCCD/CMND** (`^(\d{9}\|\d{12})$`); cho phép tự đổi CCCD bất kỳ |
| `PUT /api/tenant/update-profile` | `@Valid @RequestBody UpdateInforDTO` | `avatarUrl` | `@Size(max=255)` + `@Valid` (`UpdateInforDTO.java:16`) | Không kiểm định dạng URL/path an toàn |
| `PUT /api/tenant/update-profile` | `@Valid @RequestBody UpdateInforDTO` | `dateOfBirth` | Không có (`UpdateInforDTO.java:20`, `UpdateInforService.java:52`) | **Thiếu `@Past`**: cho phép nhập ngày sinh trong tương lai |
| `PUT /api/tenant/update-profile` | `@Valid @RequestBody UpdateInforDTO` | `hometown` | `@Size(max=255)` + `@Valid` (`UpdateInforDTO.java:21`) | Max 255 dài hơn giới hạn 100 ở `RegisterDTO`/`Manage_User_DTO` |
| `PUT /api/tenant/update-profile` | `@Valid @RequestBody UpdateInforDTO` | `occupation` | `@Size(max=255)` + `@Valid` (`UpdateInforDTO.java:23`) | Không |

---

## 9. PayController (`/api/pay`)

File: `backend/src/main/java/com/example/QLPT/Funsion/User/Pay/PayController.java`  
DTO: `PayDTO.java` | Service: `PayService.java` (Lưu ý: `/api/pay/sepay-webhook` nằm trong `PUBLIC_ENDPOINTS` tại `EndpointConstants.java:13` và miễn `HandshakeFilter` tại `HandshakeFilter.java:26`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/pay/vietqr/{invoiceId}` (`PayController.java:19-20`) | `@PathVariable Long invoiceId` | `invoiceId` | `soHuu.hoaDonNguoiThue(invoiceId)` & kiểm chưa `PAID` (`PayService.java:38-42`) | Thiếu `@Positive` trên `@PathVariable` |
| `POST /api/pay/sepay-webhook` (`PayController.java:29-31`) | `@Valid @RequestBody SePayWebhookRequest` | Toàn bộ webhook / xác thực | Không kiểm chữ ký / API Key của SePay | **Lỗ hổng quyền nghiêm trọng**: endpoint public, ai cũng có thể gửi payload giả để tự gạch nợ hóa đơn |
| `POST /api/pay/sepay-webhook` | `@Valid @RequestBody SePayWebhookRequest` | `amountIn` | `processSePayWebhook()` kiểm `null || <= 0` (`PayService.java:75`) và so sánh `>= totalAmount` (`PayService.java:103-106`) | Không chặn số quá lớn; không kiểm hóa đơn đã `PAID` hay `deletedAt != null` |
| `POST /api/pay/sepay-webhook` | `@Valid @RequestBody SePayWebhookRequest` | `transactionContent` | `processSePayWebhook()` tách regex `(HD[A-Z0-9]{6})` (`PayService.java:87-88`) | Không giới hạn độ dài chuỗi |
| `POST /api/pay/sepay-webhook` | `@Valid @RequestBody SePayWebhookRequest` | `accountNumber`, `referenceCode`, `gateway`, `transactionDate`, `subAccount`, `amountOut`, `accumulated`, `code`, `description` | Không có (`PayDTO.java:20-38`, `PayService.java:68-134`) | Không kiểm `accountNumber` đích, không kiểm trùng `referenceCode` (idempotency), không giới hạn độ dài các chuỗi |

---

## 10. ProfileController (`/api/profile`)

File: `backend/src/main/java/com/example/QLPT/Funsion/User/prf/ProfileController.java`  
DTO: `ProfileDTO.java` | Service: `ProfileService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/profile/me` (`ProfileController.java:18`) | Không có | — | Lấy email từ SecurityContext (`ProfileService.java:17`) | Không |

---

## 11. UserController (`/api/tenant`)

File: `backend/src/main/java/com/example/QLPT/Funsion/User/total/UserController.java`  
DTO: `UserDTO.java` | Service: `UserService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/tenant/my-room` (`UserController.java:22`) | Không có | — | Lấy user từ SecurityContext (`UserService.java:37-41`) | Không |
| `GET /api/tenant/my-invoices` (`UserController.java:32`) | Không có | — | Lấy user từ SecurityContext (`UserService.java:67`) | Không |
| `PUT /api/tenant/fcm-token` (`UserController.java:39-40`) | `@Valid @RequestBody FcmTokenRequest` | `fcmToken` | Không có annotation trên `UserDTO.FcmTokenRequest` (`UserDTO.java:52-54`), không kiểm trong `UserService.updateFcmToken()` (`UserService.java:160-164`) | Thiếu `@NotBlank`, `@Size(max=4096)`, `@Pattern(regexp="^[a-zA-Z0-9\\-_:]*$")` (khác với `LoginDTO.fcmToken`) |

---

## 12. KiemTraChuKyController (`/api/landlady/kiem-tra-du-lieu`)

File: `backend/src/main/java/com/example/QLPT/security_ATBM/ChuKySo/KiemTraChuKyController.java`  
Service: `KiemTraChuKy.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlady/kiem-tra-du-lieu` (`KiemTraChuKyController.java:20`) | Không có | — | Thuộc `/api/landlady/**` (chỉ `ROLE_LANDLORD`) | Không |

---

## 13. SmartCardController (`/api/landlady/cards`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/ChuTro/SmartCardController.java`  
DTO: `SmartCardDTO.java` | Service: `SmartCardService.java` (`SmartCardController` **không** dùng `@Valid`; `SmartCardDTO` **không** có annotation `jakarta.validation`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlady/cards` (`SmartCardController.java:30-33`) | `@RequestParam` `status`, `page`, `size` | `status`, `page`, `size` | `list()` gọi `parseStatus()` (`SmartCardService.java:70,607-613`); `pageable()` clamp `page >= 0`, `size 1..50` (`SmartCardService.java:615-617`) | Không báo lỗi validation khi `page`/`size` âm hoặc quá lớn; `status` là chuỗi thô |
| `GET /api/landlady/cards/{id}` (`SmartCardController.java:37-38`) | `@PathVariable Long id` | `id` | `owned(id)` (`SmartCardService.java:77,595-601`) | Thiếu `@Positive` |
| `GET /api/landlady/cards/{id}/logs` (`SmartCardController.java:42-44`) | `@PathVariable Long id`, `@RequestParam` `page`, `size` | `id`, `page`, `size` | `owned(id)`, `pageable(page, size)` (`SmartCardService.java:83-84`) | Thiếu `@Positive` cho `id`; `page`/`size` tự clamp |
| `GET /api/landlady/cards/{id}/transactions` (`SmartCardController.java:48-50`) | `@PathVariable Long id`, `@RequestParam` `page`, `size` | `id`, `page`, `size` | `owned(id)`, `pageable(page, size)` (`SmartCardService.java:89-90`) | Thiếu `@Positive` cho `id`; `page`/`size` tự clamp |
| `GET /api/landlady/cards/{id}/photo` (`SmartCardController.java:55-57`) | `@PathVariable Long id`, `@RequestHeader` `If-None-Match` | `id`, `If-None-Match` | `owned(id)` (`SmartCardService.java:96`) | Thiếu `@Positive` cho `id` |
| `GET /api/landlady/cards/reader` (`SmartCardController.java:74`) | Không có | — | — | Không |
| `GET /api/landlady/cards/reader/inspect` (`SmartCardController.java:79`) | Không có | — | — | Không |
| `GET /api/landlady/cards/issue/candidates` (`SmartCardController.java:88`) | Không có | — | Lọc theo `currentEmail()` (`SmartCardService.java:135-136`) | Không |
| `GET /api/landlady/cards/tenant-photo/{tenantId}` (`SmartCardController.java:93-94`) | `@PathVariable Long tenantId` | `tenantId` | `tenantPhoto()` kiểm hợp đồng ACTIVE thuộc chủ trọ (`SmartCardService.java:169-174`) | Thiếu `@Positive` |
| `POST /api/landlady/cards/issue/auto` (`SmartCardController.java:106-107`) | `@RequestBody IssueRequest` (không `@Valid`) | `roomId` | `doIssue()` kiểm `req == null \|\| roomId == null`, quyền sở hữu & hợp đồng ACTIVE (`SmartCardService.java:184-192`) | Không chặn `roomId <= 0` |
| `POST /api/landlady/cards/{id}/sync` (`SmartCardController.java:115-116`) | `@PathVariable Long id`, `@RequestBody(required=false) PinRequest` (không `@Valid`) | `id`, `pin` | `owned(id)`; `requireTenantPin()` kiểm `pin` khớp `[0-9]{4,8}` (`SmartCardService.java:579-585`) | Thiếu `@Positive` cho `id` |
| `POST /api/landlady/cards/issue` (`SmartCardController.java:121-123`) | Multipart: `@RequestPart("data") String`, `@RequestPart(required=false) MultipartFile photo` | `roomId`, `holderName`, `dateOfBirth`, `issuedDate`, `expiryDate` | Parse JSON thủ công (không `@Valid`); `doIssue()` kiểm `roomId`, quyền, hợp đồng, `holderName` non-blank, `infoText()` <= 240B, `expiry >= issued` (`SmartCardService.java:184-223,549-560`) | Không chặn `roomId <= 0`; **không kiểm `dateOfBirth` là `@Past`**; không giới hạn độ dài/ký tự `holderName` trên DTO |
| `POST /api/landlady/cards/issue` | `@RequestPart(required=false) MultipartFile photo` | `photo` | Nếu có file: `storage.readUpload(photo)` kiểm non-empty, `<= 8MB`, MIME JPEG/PNG/WEBP, `ImageIO.read` (`SmartCardService.java:195`, `MediaStorageService.java:44-57`) | Không |
| `PUT /api/landlady/cards/{id}/info` (`SmartCardController.java:127-128`) | `@PathVariable Long id`, `@RequestBody UpdateInfoRequest` (không `@Valid`) | `id`, `holderName`, `dateOfBirth`, `expiryDate`, `pin` | `owned(id)`; `requireTenantPin()` kiểm `[0-9]{4,8}`; `expiryDate >= issuedDate` (`SmartCardService.java:279-286`) | Thiếu `@Positive` cho `id`; **không kiểm `dateOfBirth` `@Past`**; không giới hạn độ dài `holderName` trên DTO |
| `POST /api/landlady/cards/{id}/photo` (`SmartCardController.java:132-135`) | `@PathVariable Long id`, `@RequestPart photo`, `@RequestParam pin` | `id`, `photo`, `pin` | `owned(id)`; `requireTenantPin()` kiểm `[0-9]{4,8}`; `storage.readUpload(photo)` kiểm `<= 8MB`, MIME & `ImageIO.read` (`SmartCardService.java:296-299`) | Thiếu `@Positive` cho `id` |
| `PUT /api/landlady/cards/{id}/status` (`SmartCardController.java:138-139`) | `@PathVariable Long id`, `@RequestBody StatusRequest` (không `@Valid`) | `id`, `status`, `pin` | `owned(id)`; `parseStatus()` parse enum `CardStatus` & chặn kích hoạt lại thẻ `REVOKED` (`SmartCardService.java:363-371`) | Thiếu `@Positive` cho `id`; nếu body `null` gây NPE tại `req.getStatus()` (`SmartCardController.java:140`) |
| `POST /api/landlady/cards/{id}/read` (`SmartCardController.java:144-145`) | `@PathVariable Long id`, `@RequestBody PinRequest` (không `@Valid`) | `id`, `pin`, `includeImage` | `owned(id)` (`SmartCardService.java:385`) | **PIN không kiểm 4-8 chữ số ở server** (truyền thẳng sang `bridge.readAll` tại `SmartCardService.java:386`); body `null` gây NPE tại `SmartCardController.java:146`; thiếu `@Positive` cho `id` |
| `POST /api/landlady/cards/{id}/pin/verify` (`SmartCardController.java:149-150`) | `@PathVariable Long id`, `@RequestBody PinRequest` (không `@Valid`) | `id`, `pin` | `owned(id)` (`SmartCardService.java:419`) | **PIN không kiểm 4-8 chữ số ở server** (truyền thẳng sang `bridge.verifyPin` tại `SmartCardService.java:419`); body `null` gây NPE tại `SmartCardController.java:151`; thiếu `@Positive` cho `id` |
| `POST /api/landlady/cards/{id}/pin/reset/request` (`SmartCardController.java:155-156`) | `@PathVariable Long id` | `id` | `owned(id)`; `requestAdminReset()` kiểm chưa `REVOKED` & cooldown 15s (`CardPinService.java:133-143`) | Thiếu `@Positive` cho `id` |
| `POST /api/landlady/cards/{id}/pin/reset/confirm` (`SmartCardController.java:161-162`) | `@PathVariable Long id`, `@RequestBody PinResetConfirm` (không `@Valid`) | `id`, `requestId`, `code` | `owned(id)`; `confirmAdminReset()` kiểm `requestId`, `constantEquals`, tối đa 5 lần sai (`CardPinService.java:161-175`) | Thiếu `@Positive` cho `id`; không kiểm `code` đúng `\d{6}` trước khi đếm sai |
| `POST /api/landlady/cards/{id}/wallet/otp` (`SmartCardController.java:168-169`) | `@PathVariable Long id`, `@RequestBody WalletOtpRequest` (không `@Valid`) | `id`, `type`, `amount` | `owned(id)`; `walletOtp()` bắt buộc `"CREDIT"` (`SmartCardService.java:445`); `CardOtpService.validateAmount()` kiểm `1..30_000` (`CardOtpService.java:248-253`) | Thiếu `@Positive` cho `id` |
| `POST /api/landlady/cards/{id}/credit` (`SmartCardController.java:173-174`) | `@PathVariable Long id`, `@RequestBody AmountRequest` (không `@Valid`) | `id`, `amount`, `requestId`, `otp`, `description` | `owned(id)`; `validateAmount()` kiểm `1..30_000`; `wallet()` kiểm `requestId` & `otp` non-blank (`SmartCardService.java:460-462`); `record()` cắt `description` 255 ký tự (`CardWalletService.java:144`) | Thiếu `@Positive` cho `id`; không kiểm `otp` đúng `\d{6}` và giới hạn độ dài `description` trên DTO |

---

## 14. SharedItemController (`/api/landlady/shared-items`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/DoDung/SharedItemController.java`  
Service: `SharedItemService.java` (Nhận `Map<String, Object>`, không DTO / `@Valid`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlady/shared-items` (`SharedItemController.java:19`) | Không có | — | Lọc theo `landlord().getId()` (`SharedItemService.java:55`) | Không |
| `POST /api/landlady/shared-items` (`SharedItemController.java:25-26`) | `@RequestBody Map<String, Object>` | `propertyId`, `name`, `quantity` | `create()` kiểm quyền khu trọ (`SharedItemService.java:88-90`), `ten()` kiểm non-blank & `<= 80` (`SharedItemService.java:139-144`), `soLuong()` kiểm `1..999` (`SharedItemService.java:146-149`) | Controller dùng `num()` (`int`) cho `Long propertyId` gây tràn/lỗi với ID lớn (`SharedItemController.java:65-68`); body `null` gây NPE |
| `PUT /api/landlady/shared-items/{id}` (`SharedItemController.java:31-32`) | `@PathVariable Long id`, `@RequestBody Map<String, Object>` | `id`, `name`, `quantity` | `owned(id)`; `ten()` kiểm `<= 80` & trùng tên; `soLuong()` kiểm `1..999` & `>= countOpenOf` (`SharedItemService.java:106-120`) | Thiếu `@Positive` cho `id`; body `null` gây NPE tại `b.get(...)` (`SharedItemController.java:33`) |
| `DELETE /api/landlady/shared-items/{id}` (`SharedItemController.java:36-37`) | `@PathVariable Long id` | `id` | `owned(id)` & kiểm chưa có ai đang mượn (`SharedItemService.java:127-129`) | Thiếu `@Positive` |

---

## 15. KioskController (`/api/kiosk`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/Kiosk/KioskController.java`  
DTO: `KioskDTO.java` | Service: `KioskService.java`  
(Lưu ý: `/api/kiosk/**` thuộc `PUBLIC_ENDPOINTS` tại `EndpointConstants.java:11`, **không** yêu cầu JWT/HMAC; controller **không** dùng `@Valid` và `KioskDTO` **không** có annotation `jakarta.validation`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/kiosk/poll` (`KioskController.java:20-21`) | `@RequestParam long afterTapId` | `afterTapId` | Không có (`KioskService.java:53-58`) | Không chặn `afterTapId < 0` |
| `GET /api/kiosk/scan` (`KioskController.java:25`) | Không có | — | `scan()` kiểm đầu đọc có thẻ (`KioskService.java:75-80`) | Endpoint public |
| `POST /api/kiosk/read-chip` (`KioskController.java:30-31`) | `@RequestBody ReadChipRequest` (không `@Valid`) | `cardUid`, `pin` | `requireCard()` kiểm `cardUid` non-blank & tồn tại (`KioskService.java:171-177`); `readChip()` kiểm `pin` non-blank (`KioskService.java:87-89`) | **PIN không kiểm 4-8 chữ số**; không kiểm định dạng hex `cardUid`; endpoint public dễ bị lợi dụng thử PIN sai làm khóa thẻ |
| `POST /api/kiosk/access` (`KioskController.java:35-36`) | `@RequestBody AccessRequest` (không `@Valid`) | `cardUid`, `pin`, `action`, `deviceId`, `note` | `requireCard()`, `swipeViaBridge()` kiểm `pin` non-blank (`CardGatewayService.java:93`), `parseAction()` parse `CardAccessAction`, `trim()` `deviceId` (64) & `note` (200) | **PIN không kiểm 4-8 chữ số**; nhận mọi enum `CardAccessAction` (kể cả `ITEM_BORROW`/`ITEM_RETURN` bỏ qua kiểm tra kho đồ); không giới hạn `cardUid` |
| `POST /api/kiosk/wallet/otp` (`KioskController.java:40-41`) | `@RequestBody WalletOtpRequest` (không `@Valid`) | `cardUid`, `type`, `amount`, `deviceId` | `requireCard()`; `parseType()` (`CREDIT`/`DEBIT`); `validateAmount()` kiểm `1..30_000` (`CardWalletService.java:33-34`) | **Endpoint public cho phép yêu cầu OTP `CREDIT` (nạp tiền)** dù nghiệp vụ chỉ cho phép ở phía chủ trọ; không giới hạn độ dài `deviceId` |
| `POST /api/kiosk/wallet/execute` (`KioskController.java:45-46`) | `@RequestBody WalletExecuteRequest` (không `@Valid`) | `cardUid`, `type`, `amount`, `requestId`, `otp`, `pin`, `description` | `requireCard()`; `parseType()`; `validateAmount()` `1..30_000`; `executeViaBridge()` kiểm `pin` non-blank khi `DEBIT` (`CardWalletService.java:74-79`); `otp.lock()` kiểm OTP & binding | **Endpoint public cho phép `CREDIT` không cần PIN** (`CardWalletService.java:77`); **PIN không kiểm 4-8 chữ số**; OTP không kiểm `\d{6}`; không giới hạn `description` trên DTO |

---

## 16. DoorCodeController (`/api/landlady/door-code`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/MaCua/DoorCodeController.java`  
Service: `DoorCodeService.java`

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlady/door-code` (`DoorCodeController.java:18`) | Không có | — | — | Không |
| `PUT /api/landlady/door-code` (`DoorCodeController.java:23-24`) | `@RequestBody Map<String, String> body` | `code` | `change()` kiểm khớp `\\d{4,8}` (`DoorCodeService.java:59-61`) | Không dùng DTO + `@Valid`; không chặn mã đơn giản/yếu |

---

## 17. MayQuetController (`/api/card-gateway/terminal`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/MayQuet/MayQuetController.java`  
DTO: `MayQuetDTO.java` | Service: `MayQuetService.java`  
(Bảo vệ bởi HMAC `CardGatewayAuthFilter`, body max 16KB; controller **không** dùng `@Valid` và `MayQuetDTO` **không** có annotation `jakarta.validation`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/card-gateway/terminal/cards`, `/reader`, `/lockers` (`MayQuetController.java:25,31,36`) | Không có | — | — | Không |
| `POST /api/card-gateway/terminal/eject`, `/door-code` (`MayQuetController.java:41,105`) | Không có | — | — | Không |
| `POST /api/card-gateway/terminal/insert` (`MayQuetController.java:46-47`) | `@RequestBody(required=false) InsertRequest` | `cardUid` | `insert()` kiểm đối chiếu thẻ trong khe & đã đăng ký (`MayQuetService.java:191-199`) | Không kiểm định dạng hex/độ dài `cardUid` |
| `POST /api/card-gateway/terminal/login` (`MayQuetController.java:51-52`) | `@RequestBody PinRequest` | `cardUid`, `pin` | `require()` kiểm `cardUid`; `requirePin()` kiểm `\d{4,8}` (`MayQuetService.java:205-206,692-694`) | Không kiểm định dạng hex `cardUid` |
| `POST /api/card-gateway/terminal/access` (`MayQuetController.java:56-57`) | `@RequestBody AccessRequest` | `cardUid`, `pin`, `action`, `note` | `requirePin()` kiểm `\d{4,8}`; `access()` kiểm `action` thuộc `{"GATE_OPEN", "LOCKER_OPEN"}` (`MayQuetService.java:55,422-424`); `trim(note, 200)` | Không giới hạn `cardUid` |
| `POST /api/card-gateway/terminal/wallet/otp` (`MayQuetController.java:61-62`) | `@RequestBody WalletOtpRequest` | `cardUid`, `type`, `amount` | `walletOtp()` chặn `CREDIT`, `type()` kiểm `DEBIT`/`CREDIT`, `validateAmount()` `1..30_000` (`MayQuetService.java:442-448`) | Không kiểm định dạng hex `cardUid` |
| `POST /api/card-gateway/terminal/wallet/execute` (`MayQuetController.java:66-67`) | `@RequestBody WalletExecuteRequest` | `cardUid`, `type`, `amount`, `requestId`, `otp`, `pin`, `description` | `requirePin()` kiểm `\d{4,8}`; `walletExecute()` kiểm `otp` `\d{6}` (nếu non-empty) & chặn `CREDIT`; `validateAmount()` `1..30_000`; `record()` cắt `description` 255 ký tự (`MayQuetService.java:451-464`) | Không giới hạn `description` trên DTO |
| `POST /api/card-gateway/terminal/invoices` (`MayQuetController.java:72-73`) | `@RequestBody InsertRequest` | `cardUid` | `require()` kiểm non-blank & tồn tại (`MayQuetService.java:228`) | Không kiểm định dạng hex `cardUid` |
| `POST /api/card-gateway/terminal/invoices/otp` (`MayQuetController.java:77-78`) | `@RequestBody InvoicePayRequest` | `cardUid`, `invoiceId` | `require()`; `hoaDonCuaThe()` kiểm `invoiceId` non-null, thuộc hợp đồng ACTIVE & chưa trả (`MayQuetService.java:237-241,291-295`) | Thiếu `@Positive` cho `invoiceId` |
| `POST /api/card-gateway/terminal/invoices/pay` (`MayQuetController.java:82-83`) | `@RequestBody InvoicePayRequest` | `cardUid`, `invoiceId`, `requestId`, `otp`, `pin` | `requirePin()` `\d{4,8}`; `invoicePay()` kiểm `otp` `\d{6}` (nếu non-empty); `hoaDonCuaThe()`; `otp.lock()` (`MayQuetService.java:246-256`) | Thiếu `@Positive` cho `invoiceId` |
| `POST /api/card-gateway/terminal/items` (`MayQuetController.java:88-89`) | `@RequestBody InsertRequest` | `cardUid` | `require()` (`MayQuetService.java:331`) | Không kiểm định dạng hex `cardUid` |
| `POST /api/card-gateway/terminal/items/borrow` (`MayQuetController.java:93-94`) | `@RequestBody ItemRequest` | `cardUid`, `pin`, `itemId` | `requirePin()` `\d{4,8}`; `borrow()` kiểm `itemId` non-null, active, cùng property & còn đồ (`MayQuetService.java:359-367`) | Thiếu `@Positive` cho `itemId` |
| `POST /api/card-gateway/terminal/items/return` (`MayQuetController.java:98-99`) | `@RequestBody ItemRequest` | `cardUid`, `pin`, `loanId` | `requirePin()` `\d{4,8}`; `giveBack()` kiểm `loanId` non-null & đang mượn bởi thẻ (`MayQuetService.java:383-387`) | Thiếu `@Positive` cho `loanId` |
| `POST /api/card-gateway/terminal/offline/sync` (`MayQuetController.java:112-113`) | `@RequestBody Map<String, Object> body` | `items` (list các map `type`, `cardUid`, `at`, `locker`, `offlineRef`, `itemId`, `loanId`, `amount`, `balance`, `txCounter`, `nonceHex`, `receiptSignatureHex`, `invoiceId`) | `syncOffline()` phân nhánh theo `type`, kiểm `verifyReceipt()` cho `PAY`, chống trùng `offlineRef` & `chipTxCounter` (`MayQuetService.java:556-637`) | Ép kiểu unchecked `(List<Map<String, Object>>) body.get("items")` dễ gây `ClassCastException`/NPE (`MayQuetController.java:114`); `BORROW` không kiểm `item` thuộc khu trọ của thẻ & không kiểm vượt `quantity`; `PAY` không kiểm `amount > 0`/`balance >= 0`/`counter >= 0` trước khi ghi log giao dịch nếu `num()` trả `-1` (`MayQuetService.java:609-622`) |
| `POST /api/card-gateway/terminal/pin/change` (`MayQuetController.java:117-118`) | `@RequestBody ChangePinRequest` | `cardUid`, `oldPin`, `newPin` | `changePin()` kiểm `oldPin != null`, `newPin` `\d{4,8}` & khác `oldPin` (`MayQuetService.java:468-470`) | `oldPin` không kiểm `\d{4,8}` trước khi gửi xuống chip |
| `POST /api/card-gateway/terminal/pin/forgot` (`MayQuetController.java:122-123`) | `@RequestBody ForgotPinRequest` | `cardUid`, `initialPin`, `identityNumber`, `dateOfBirth`, `newPin` | `selfReset()` kiểm `newPin` `\d{4,8}`, khóa sau 5 lần sai, so BCrypt `initialPin`, `identityNumber`, `dateOfBirth` (`CardPinService.java:101-128`) | `initialPin` không giới hạn độ dài trước khi băm BCrypt; `identityNumber` không kiểm định dạng CCCD; `dateOfBirth` không kiểm `@Past` |

---

## 18. MyCardController (`/api/tenant/card`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/NguoiThue/MyCardController.java`  
DTO: `MyCardDTO.java` | Service: `MyCardService.java` (Controller **không** dùng `@Valid`, DTO **không** có annotation `jakarta.validation`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/tenant/card`, `/photo`, `/settings`, `/otp` (`MyCardController.java:22,32,64,94`) | Không có (hoặc header `If-None-Match`) | — | Lấy thẻ từ SecurityContext (`MyCardService.java:146-153`) | Không |
| `GET /api/tenant/card/logs`, `/transactions` (`MyCardController.java:46,55`) | `@RequestParam` `page`, `size` | `page`, `size` | `pageable()` clamp `page >= 0`, `size 1..50` (`MyCardService.java:155-157`) | Không báo lỗi validation khi âm/vượt ngưỡng |
| `PUT /api/tenant/card/settings` (`MyCardController.java:73-74`) | `@RequestBody SettingsRequest` (không `@Valid`) | `paymentOtpRequired`, `offlineGate`, `offlineLocker`, `offlineItems`, `offlinePay`, `offlinePin`, `offlineInfo` | `updateSettings()` kiểm `req == null` (`MyCardService.java:119`) | Không |
| `POST /api/tenant/card/pin/forgot` (`MyCardController.java:82-83`) | `@RequestBody ForgotPinRequest` (không `@Valid`) | `initialPin`, `identityNumber`, `dateOfBirth`, `newPin` | `selfReset()` kiểm `newPin` `\d{4,8}`, giới hạn 5 lần, so BCrypt `initialPin`, `identityNumber`, `dateOfBirth` (`CardPinService.java:101-128`) | `initialPin` không giới hạn độ dài trước BCrypt; không kiểm định dạng CCCD; `dateOfBirth` thiếu `@Past` |
| `DELETE /api/tenant/card/otp/{requestId}` (`MyCardController.java:103-104`) | `@PathVariable String requestId` | `requestId` | `cancelOtp()` kiểm khớp `tenantId` (`MyCardService.java:88-92`) | Không giới hạn độ dài / định dạng UUID cho `requestId` |
| `POST /api/tenant/card/pin/change` (`MyCardController.java:113-114`) | `@RequestBody ChangePinRequest` (không `@Valid`) | `oldPin`, `newPin` | `changePin()` kiểm `oldPin != null`, `newPin` `\d{4,8}` & khác `oldPin` (`MyCardService.java:69-71`) | `oldPin` không kiểm `\d{4,8}` trước khi gửi xuống chip |

---

## 19. CardGatewayController (`/api/card-gateway`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/QuetThe_ViTien/CardGatewayController.java`  
DTO: `CardGatewayDTO.java` | Services: `CardGatewayService.java`, `CardWalletService.java`, `KioskService.java`  
(Bảo vệ bởi HMAC `CardGatewayAuthFilter`, body max 16KB; controller **không** dùng `@Valid`, `CardGatewayDTO` **không** có annotation `jakarta.validation`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `POST /api/card-gateway/tap` (`CardGatewayController.java:25-26`) | `@RequestBody Map<String, String>` | `cardUid` | `recordTap()` kiểm `null \|\| isBlank()` (`KioskService.java:40-42`) | Không kiểm định dạng hex / độ dài `cardUid` |
| `POST /api/card-gateway/challenge` (`CardGatewayController.java:30-31`) | `@RequestBody ChallengeRequest` (không `@Valid`) | `cardUid`, `action`, `deviceId`, `note`, `pinVerified` | `issueChallenge()` kiểm `cardUid` non-blank, `parseAction()`, `pinVerified == true`, `trim(deviceId, 64)`, `trim(note, 200)` (`CardGatewayService.java:43-55`) | Body `null` gây NPE; không kiểm thẻ tồn tại trước khi phát challenge |
| `POST /api/card-gateway/pin-failed` (`CardGatewayController.java:39-40`) | `@RequestBody PinFailedRequest` (không `@Valid`) | `cardUid`, `action`, `deviceId`, `note`, `pinTriesRemaining` | `reportPinFailed()` kiểm `cardUid` non-blank & tồn tại, `parseAction()`, `trim()` (`CardGatewayService.java:111-116`) | Body `null` gây NPE; `pinTriesRemaining` không kiểm khoảng `0..5` |
| `POST /api/card-gateway/wallet/otp` (`CardGatewayController.java:45-46`) | `@RequestBody WalletOtpRequest` (không `@Valid`) | `cardUid`, `type`, `amount`, `deviceId` | `requestOtpByUid()` kiểm tồn tại thẻ, `parseType()`, `validateAmount()` `1..30_000`, `trim(deviceId, 64)` (`CardWalletService.java:32-36,65-67`) | Body `null` gây NPE |
| `POST /api/card-gateway/wallet/authorize` (`CardGatewayController.java:50-51`) | `@RequestBody WalletAuthorizeRequest` (không `@Valid`) | `requestId`, `cardUid`, `otp`, `cardNonceHex` | `otp.authorize()` kiểm `requestId`, `cardUid` khớp, `checkCode()` (`CardOtpService.java:180-196`) | Body `null` gây NPE; **`cardNonceHex` không kiểm non-blank và độ dài 32 ký tự hex** (`CardWalletService.java:104-106`); `otp` không kiểm `\d{6}` |
| `POST /api/card-gateway/wallet/receipt` (`CardGatewayController.java:55-56`) | `@RequestBody WalletReceiptRequest` (không `@Valid`) | `requestId`, `balance`, `txCounter`, `receiptSignatureHex` / `receiptMacHex`, `description` | `receipt()` kiểm `balance != null` & chữ ký non-blank (`CardWalletService.java:113`), `otp.takeAuthorized()`, `crypto.verifyReceipt()`, `trim(description, 255)` | Body `null` gây NPE; **`balance` không kiểm `0..30_000`**; `txCounter` không kiểm `>= 0` trước khi gán `-1` |
| `POST /api/card-gateway/verify` (`CardGatewayController.java:60-61`) | `@RequestBody VerifyRequest` (không `@Valid`) | `challengeId`, `signatureHex` | `verify()` kiểm `challengeId` tồn tại & TTL 30s, kiểm `signatureHex != null` & `verifyRsa()` (`CardGatewayService.java:61-73`) | Body `null` gây NPE; không kiểm định dạng hex `signatureHex` |

---

## 20. ParcelLockerController (`/api/landlady/lockers`)

File: `backend/src/main/java/com/example/QLPT/TheThongMinh/TuBuuKien/ParcelLockerController.java`  
DTO: `ParcelLockerDTO.java` | Service: `ParcelLockerService.java` (Controller **không** dùng `@Valid`, `ParcelLockerDTO` **không** có annotation `jakarta.validation`)

| Method + path | Input | Trường | Validate hiện có | Thiếu gì |
|---|---|---|---|---|
| `GET /api/landlady/lockers` (`ParcelLockerController.java:19`) | Không có | — | Lọc theo email chủ trọ (`ParcelLockerService.java:50`) | Không |
| `GET /api/landlady/lockers/options` (`ParcelLockerController.java:24`) | Không có | — | Lọc khu trọ chưa xóa & hợp đồng ACTIVE (`ParcelLockerService.java:55-65`) | Không |
| `POST /api/landlady/lockers` (`ParcelLockerController.java:29-30`) | `@RequestBody CreateRequest` (không `@Valid`) | `propertyId`, `lockerNumber`, `tenantId` | `create()` kiểm `propertyId != null`, quyền chủ trọ, `lockerNumber` `[A-Z0-9-]{1,10}`, trùng số tủ; nếu có `tenantId` kiểm hợp đồng ACTIVE ở khu trọ (`ParcelLockerService.java:69-79,102-110`) | Thiếu `@Positive` cho `propertyId`/`tenantId`; không kiểm `property.getDeletedAt() == null` |
| `PUT /api/landlady/lockers/{id}/tenant` (`ParcelLockerController.java:34-35`) | `@PathVariable Long id`, `@RequestBody(required=false) AssignRequest` | `id`, `tenantId` | `owned(id)`; nếu `tenantId != null` kiểm hợp đồng ACTIVE ở khu trọ & user tồn tại (`ParcelLockerService.java:83-93,102-110`) | Thiếu `@Positive` cho `id` và `tenantId` |
| `DELETE /api/landlady/lockers/{id}` (`ParcelLockerController.java:39-40`) | `@PathVariable Long id` | `id` | `owned(id)` (`ParcelLockerService.java:97`) | Thiếu `@Positive` cho `id` |

---

## Tóm tắt lỗ hổng theo mức độ

### Mức CAO (Tiền, PIN, Quyền, Upload)
1. **Webhook SePay không xác thực nguồn gửi (`PayController.java:29-31`, `PayService.java:68-134`, `EndpointConstants.java:13`)**: `/api/pay/sepay-webhook` là public và miễn `HandshakeFilter`, không kiểm tra API key / chữ ký webhook / `accountNumber` / `referenceCode` (chống gửi trùng). Ai cũng có thể giả mạo webhook để đánh dấu hóa đơn `PAID`.
2. **Đổi giá dịch vụ phòng không chặn số âm (`ServiceRoomController.java:52-53`, `ServiceRoomService.java:304-317`)**: `PUT /api/landlord/room-services/{roomServiceId}/price` nhận `customPrice` mà không kiểm tra `< 0`, có thể làm âm tiền dịch vụ/hóa đơn.
3. **Upload ảnh công tơ không kiểm tra loại file & giới hạn kích thước trong service (`ServiceRoomController.java:72-76`, `ServiceRoomService.java:372-391`)**: `recordUtility` lưu thẳng `MultipartFile` vào thư mục public `/uploads/meters/` với đuôi `.jpg` cố định mà không kiểm MIME/magic bytes/ImageIO hay dung lượng file.
4. **Endpoints Kiosk public cho phép thử PIN không chuẩn & nạp tiền `CREDIT` (`KioskController.java:30-48`, `KioskService.java:86-146`, `CardWalletService.java:31-79`, `EndpointConstants.java:11`)**:
   - `/api/kiosk/read-chip` và `/api/kiosk/access` là public, không kiểm tra định dạng PIN 4–8 chữ số trước khi đẩy xuống chip (tạo điều kiện spam/làm khóa thẻ qua đầu đọc).
   - `/api/kiosk/wallet/otp` và `/api/kiosk/wallet/execute` là public và không chặn `type = "CREDIT"` (trong khi nghiệp vụ quy định chỉ chủ trọ được nạp tiền, và `CREDIT` trên `executeViaBridge` không yêu cầu PIN).
5. **Đọc thẻ / kiểm tra PIN phía chủ trọ không kiểm định dạng PIN ở server (`SmartCardController.java:144-152`, `SmartCardService.java:384-386,418-420`)**: `/read` và `/pin/verify` truyền thẳng `pin` (kể cả null/rỗng/chuỗi rác) xuống `CardBridgeClient` và gây NPE nếu body `null`.
6. **Lộ danh sách khách thuê liên chủ trọ (`Manage_User_Service.java:40-44`)**: `GET /api/landlady/users` trả về toàn bộ `User` có `Role.TENANT` trong DB thay vì chỉ khách thuê của chủ trọ hiện tại.
7. **Sync offline cho phép mượn đồ không kiểm khu trọ/số lượng & ghi giao dịch giá trị âm (`MayQuetService.java:573-623`)**: Case `BORROW` không kiểm `SharedItem` thuộc khu trọ của thẻ hay vượt `quantity`; case `PAY` ghi nhận `amount = -1` / `balance = -1` vào `card_transactions` nếu thiếu trường/sai kiểu.
8. **Nhận `balance` trên biên lai ví không kiểm ngưỡng `0..30_000` (`CardWalletService.java:112-129`)**: `POST /api/card-gateway/wallet/receipt` chỉ check `balance != null`.

### Mức TRUNG BÌNH (Độ dài / Định dạng / Logic ngày tháng / Enum)
1. **Thiếu kiểm tra định dạng SĐT, CCCD và `@Past` ngày sinh ở các API quản lý/cập nhật hồ sơ**:
   - `Manage_User_DTO.java:16-23` & `Manage_User_Service.java:129-131`: thiếu `@Pattern` cho SĐT/CCCD, thiếu `@NotBlank` khi tạo, `updateUser()` ghi đè `null` nếu gửi thiếu field.
   - `UpdateInforDTO.java:10-24`: thiếu `@Pattern` cho `phoneNumber`/`identityNumber` (khách tự đổi CCCD tùy ý), thiếu `@Past` cho `dateOfBirth`, thiếu `@Pattern` cho `fullName`, `avatarUrl` nhận URL tùy ý.
   - `SmartCardDTO.java:17-31` (`issue`, `updateInfo`) & `MayQuetDTO.java:75-81` / `MyCardDTO.java:18-24` (`pin/forgot`): thiếu kiểm `@Past` cho `dateOfBirth`, thiếu kiểm định dạng CCCD (`identityNumber`), `initialPin` không giới hạn độ dài trước khi chạy BCrypt (`CardPinService.java:114`).
2. **Thiếu validation cho `fcmToken` trên `UserDTO.FcmTokenRequest` (`UserDTO.java:52-54`, `UserService.java:160-164`)**: không giới hạn độ dài và ký tự hợp lệ như `LoginDTO`.
3. **Chuỗi mô tả/ghi chú/tiện ích không giới hạn độ dài**: `description`, `rules`, `amenities` (`LandlordManageDTOs.java:17-18,38,70,82`), `photoBase64` (`RegisterDTO.java:45`, `Manage_User_DTO.java:34`) chưa giới hạn `@Size` trên DTO; nhiều DTO của `SmartCardDTO`, `MayQuetDTO`, `CardGatewayDTO` không có `@Size`/`@Pattern` cho `cardUid`, `holderName`, `description`, `cardNonceHex`, `otp`.
4. **Logic ngày tháng & giá phòng chưa chặt**:
   - `AssignTenantDTO.endDate` không kiểm phải sau `startDate` (`LandlordManageService.java:120`).
   - `RecordUtilityRequest.dueDate` không kiểm phải sau `readingDate`/hiện tại (`ServiceRoomService.java:416`).
   - `basePrice` ở `CreateRoomDTO`/`CreateMultipleRoomsDTO`/`RoomRequestDTO` cho phép `= 0` và không có trần `@DecimalMax`; `LandlordPropertyService.updateRoom()` không kiểm trùng `roomNumber` (`LandlordPropertyService.java:105`).
5. **Tiền/số lượng thiếu cận trên ở nhiều DTO**: `deposit`, `depositAmount`, `area`, `maxCapacity`, `defaultPrice`, `customPrice`, `newRoomPrice`, `newElecPrice`, `newWaterPrice`, `oldElectricity`/`newElectricity`, `oldWater`/`newWater` không có `@DecimalMax`/`@Max`.
6. **Enum/trạng thái nhận chuỗi tùy ý hoặc không kiểm chuyển trạng thái hợp lệ**: `Manage_User_Service.mapToEntity()` chuyển chuỗi `status`/`role` sai thành mặc định (`ACTIVE`/`TENANT`); `LandlordManageService.updateRoom()` cho phép đổi `RoomStatus` tùy ý kể cả khi phòng có hợp đồng ACTIVE.
7. **Endpoint public `/api/landlord/demo/img/{id}` có nguy cơ cạn RAM (`DemoDataService.java:329-335`)**: `ConcurrentHashMap` cache theo mọi giá trị `w` trong `[200..2400]` không giới hạn kích thước hoặc eviction.
8. **Kiểu dữ liệu `Map` không an toàn**: `SharedItemController` ép `propertyId` qua `Integer` (`SharedItemController.java:65-68`) và NPE khi body `null`; `MayQuetController.offlineSync` ép kiểu unchecked `(List<Map<String, Object>>)` và NPE khi body `null` (`MayQuetController.java:114`).

### Mức THẤP (PathVariable âm, Phân trang clamp im lặng, Minor NPE)
1. **Hầu hết `@PathVariable Long id/roomId/roomServiceId/invoiceId/tenantId`** ở `LandlordManageController`, `Manage_User_Controller`, `LandlordPropertyController`, `ServiceRoomController`, `PayController`, `SmartCardController`, `SharedItemController`, `ParcelLockerController` thiếu `@Positive` (kèm `@Validated` ở controller nếu muốn chặn ngay trước khi xuống service).
2. **`@RequestParam` phân trang & tham số demo tự clamp im lặng hoặc cho `page < 0`**:
   - `SmartCardController` & `MyCardController`: `page`/`size` âm hoặc > 50 không trả 400.
   - `DemoDataController.feed`: `page < 0` không bị chặn (`DemoDataService.java:295-300`); `seed` và `image` tự clamp thay vì báo lỗi.
   - `KioskController.poll`: `afterTapId < 0` không bị chặn.
3. **Thiếu `@Valid` đồng loạt trên nhóm SmartCard**: `SmartCardController`, `KioskController`, `MayQuetController`, `MyCardController`, `CardGatewayController`, `ParcelLockerController`, `DoorCodeController`, `SharedItemController` đều không dùng `@Valid` và các DTO tương ứng không có annotation `jakarta.validation`.
4. **Một số endpoint thiếu kiểm tra `req == null`** dẫn đến `NullPointerException` (bị `catch (Exception)` trả thông báo `null`): `SmartCardController.status/read/verifyPin`, `CardGatewayController.challenge/pinFailed/walletOtp/walletAuthorize/walletReceipt/verify`, `SharedItemController.create/update`, `MayQuetController.offlineSync`.
5. **Chi tiết nhỏ khác**: `ParcelLockerService.create` không kiểm `property.getDeletedAt() == null` (`ParcelLockerService.java:73`); `ServiceRoomService.createCatalogService` không kiểm trùng tên dịch vụ (`ServiceRoomService.java:65-73`); `DoorCodeService.change` cho phép mã yếu như `0000` (`DoorCodeService.java:59-61`); `MyCardController.cancelOtp` không kiểm độ dài/UUID của `requestId` (`MyCardController.java:104`).
