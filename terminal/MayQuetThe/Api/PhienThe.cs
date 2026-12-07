using System.Text.Json.Nodes;

namespace MayQuetThe.Api
{
    /// <summary>
    /// Phiên làm việc của 1 thẻ đang nằm trong máy (chỉ trong RAM).
    /// PIN bị xóa khi rút thẻ hoặc khi máy rảnh quá 2 phút.
    /// </summary>
    public class PhienThe
    {
        public string CardUid { get; set; }
        public string Pin { get; set; }

        // Thông tin GIẢI MÃ TỪ CHIP sau khi chip xác nhận PIN
        public string HoTen { get; set; }
        public string NgaySinh { get; set; }
        public string NgayDangKy { get; set; }
        public string HanSuDung { get; set; }
        public string Phong { get; set; }
        // Thêm trên chip: CCCD, SĐT, khu trọ, quê quán, tủ bưu kiện (thẻ cũ không có => "—")
        public string Cccd { get; set; }
        public string Sdt { get; set; }
        public string KhuTro { get; set; }
        public string QueQuan { get; set; }
        public string TuChip { get; set; }
        public string TrangThai { get; set; }
        public int SoDu { get; set; }
        public byte[] Anh { get; set; }

        /// <summary>Đọc kết quả /login: chipInfo = "hoTen|ngaySinh|ngayDK|hanSD|phong|cccd|sdt|khuTro|queQuan|tu".</summary>
        public void NapTuChip(JsonObject r)
        {
            string[] f = (r["chipInfo"]?.ToString() ?? "").Split('|');
            string At(int i) => i < f.Length && f[i].Length > 0 ? f[i] : "—";
            HoTen = At(0); // chỉ dữ liệu giải mã từ chip, không lấy tên từ database server
            NgaySinh = At(1);
            NgayDangKy = At(2);
            HanSuDung = At(3);
            Phong = At(4);
            Cccd = At(5);
            Sdt = At(6);
            KhuTro = At(7);
            QueQuan = At(8);
            TuChip = At(9);
            TrangThai = r["status"]?.ToString();
            SoDu = r["balance"]?.GetValue<int>() ?? 0;
            string img = r["imageBase64"]?.ToString();
            Anh = string.IsNullOrEmpty(img) ? null : Convert.FromBase64String(img);
        }

        /// <summary>true = phiên mở lúc MẤT KẾT NỐI server: chỉ mở cổng bằng mã cửa.</summary>
        public bool Offline { get; set; }

        // ===== Vùng OFFLINE do server ghi vào chip: cờ ủy quyền || số tủ || hóa đơn chờ trả =====
        public const int OffCong = 0x01, OffTu = 0x02, OffDo = 0x04, OffTra = 0x08, OffPin = 0x10, OffXem = 0x20;
        /// <summary>Chức năng người thuê ủy quyền chạy khi mất server (đọc từ chip sau PIN).</summary>
        public int UyQuyen { get; set; }
        public bool Duoc(int co) => (UyQuyen & co) != 0;
        public string SoTu { get; set; }
        /// <summary>Hóa đơn chưa trả (theo lần server ghi gần nhất): mã, số tiền ×1.000đ, kỳ.</summary>
        public List<(long Id, int SoTien, string Ky)> HoaDonCho { get; } = new();

        /// <summary>
        /// Đọc vùng offline. Chip chưa từng được server ghi (thẻ cũ) => chỉ cho mở cổng khẩn cấp (vẫn cần mã cửa).
        /// </summary>
        public void NapVungOffline(string hex)
        {
            HoaDonCho.Clear();
            byte[] d = string.IsNullOrEmpty(hex) ? Array.Empty<byte>() : Convert.FromHexString(hex);
            if (d.Length == 0)
            {
                UyQuyen = OffCong;
                SoTu = null;
                return;
            }
            int p = 0;
            UyQuyen = d[p++];
            SoTu = null;
            if (p >= d.Length) return;
            int lt = d[p++];
            if (lt > 0 && p + lt <= d.Length) SoTu = System.Text.Encoding.ASCII.GetString(d, p, lt);
            p += lt;
            if (p >= d.Length) return;
            int n = d[p++];
            for (int i = 0; i < n && p + 7 <= d.Length; i++)
            {
                long id = ((long)d[p] << 24) | ((long)d[p + 1] << 16) | ((long)d[p + 2] << 8) | d[p + 3];
                int tien = (d[p + 4] << 8) | d[p + 5];
                int lk = d[p + 6];
                if (p + 7 + lk > d.Length) break;
                string ky = System.Text.Encoding.ASCII.GetString(d, p + 7, lk);
                p += 7 + lk;
                HoaDonCho.Add((id, tien, ky));
            }
        }

        /// <summary>Đọc thẳng từ đầu đọc (offline, người thuê ủy quyền xem thông tin): infoText, imageHex, balance.</summary>
        public void NapTuDauDoc(JsonObject r)
        {
            string[] f = (r["infoText"]?.ToString() ?? "").Split('|');
            string At(int i) => i < f.Length && f[i].Length > 0 ? f[i] : "—";
            HoTen = At(0);
            NgaySinh = At(1);
            NgayDangKy = At(2);
            HanSuDung = At(3);
            Phong = At(4);
            Cccd = At(5);
            Sdt = At(6);
            KhuTro = At(7);
            QueQuan = At(8);
            TuChip = At(9);
            TrangThai = "OFFLINE – đọc trực tiếp từ chip";
            SoDu = r["balance"]?.GetValue<int>() ?? 0;
            string hex = r["imageHex"]?.ToString();
            if (string.IsNullOrEmpty(hex)) { Anh = null; return; }
            byte[] raw = Convert.FromHexString(hex);
            int end = raw.Length;
            while (end > 0 && raw[end - 1] == 0) end--; // ảnh trên chip đệm 0 ở cuối
            Anh = end == 0 ? null : raw[..end];
        }

        /// <summary>Offline, người thuê KHÔNG ủy quyền xem thông tin: chip chỉ xác nhận PIN, không giải mã.</summary>
        public void DangNhapOffline()
        {
            HoTen = "Thẻ #" + CardUid;
            NgaySinh = NgayDangKy = HanSuDung = Phong = "—";
            TrangThai = "OFFLINE – người thuê không cho xem thông tin khi mất server";
            SoDu = 0;
            Anh = null;
        }

        public void Xoa()
        {
            Pin = null;
            CardUid = null;
            Anh = null;
        }
    }
}
