package com.example.QLPT.Security;

import com.example.QLPT.Enity.Invoice;
import com.example.QLPT.Enity.Room;
import com.example.QLPT.Enity.RoomService;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.InvoiceRepository;
import com.example.QLPT.Repository.RoomRepository;
import com.example.QLPT.Repository.RoomServiceRepository;
import com.example.QLPT.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * KIỂM QUYỀN SỞ HỮU – mỗi user độc lập.
 * Phân quyền theo vai trò (SecurityConfig) chỉ biết "là chủ trọ / người thuê"; lớp này kiểm thêm
 * id gửi lên (phòng, hóa đơn, dịch vụ phòng) có THUỘC đúng người đang đăng nhập không.
 * Luôn so theo id tài khoản (duy nhất) – không bao giờ theo tên / SĐT / CCCD.
 */
@Component
@RequiredArgsConstructor
public class KiemQuyenSoHuu {

    private final UserRepository users;
    private final RoomRepository rooms;
    private final InvoiceRepository invoices;
    private final RoomServiceRepository roomServices;

    /** Tài khoản đang đăng nhập (email trong JWT). */
    public User nguoiDangNhap() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return users.findByEmail(email).orElseThrow(() -> new RuntimeException("Không tìm thấy tài khoản đăng nhập!"));
    }

    /** Phòng thuộc khu trọ của chủ trọ đang đăng nhập. */
    public Room phongCuaToi(Long roomId) {
        Room room = rooms.findById(roomId).orElseThrow(() -> new RuntimeException("Không tìm thấy phòng!"));
        if (!laChuCua(room, nguoiDangNhap())) throw new RuntimeException("Bạn không có quyền quản lý phòng này!");
        return room;
    }

    /** Dịch vụ gắn với phòng của chủ trọ đang đăng nhập. */
    public RoomService dichVuPhongCuaToi(Long roomServiceId) {
        RoomService rs = roomServices.findById(roomServiceId).orElseThrow(() -> new RuntimeException("Không tìm thấy bản ghi!"));
        if (!laChuCua(rs.getRoom(), nguoiDangNhap())) throw new RuntimeException("Bạn không có quyền quản lý phòng này!");
        return rs;
    }

    /** Hóa đơn thuộc phòng của chủ trọ đang đăng nhập. */
    public Invoice hoaDonChuTro(Long invoiceId) {
        Invoice inv = invoices.findById(invoiceId).orElseThrow(() -> new RuntimeException("Không tìm thấy hóa đơn!"));
        if (inv.getContract() == null || !laChuCua(inv.getContract().getRoom(), nguoiDangNhap())) {
            throw new RuntimeException("Bạn không có quyền với hóa đơn này!");
        }
        return inv;
    }

    /** Hóa đơn của chính người thuê đang đăng nhập. */
    public Invoice hoaDonNguoiThue(Long invoiceId) {
        Invoice inv = invoices.findById(invoiceId).orElseThrow(() -> new RuntimeException("Không tìm thấy hóa đơn!"));
        User me = nguoiDangNhap();
        if (inv.getContract() == null || inv.getContract().getTenant() == null
                || !inv.getContract().getTenant().getId().equals(me.getId())) {
            throw new RuntimeException("Không tìm thấy hóa đơn!"); // không tiết lộ hóa đơn của người khác
        }
        return inv;
    }

    public static boolean laChuCua(Room room, User landlord) {
        return room != null && room.getProperty() != null && room.getProperty().getLandlord() != null
                && room.getProperty().getLandlord().getId().equals(landlord.getId());
    }
}
