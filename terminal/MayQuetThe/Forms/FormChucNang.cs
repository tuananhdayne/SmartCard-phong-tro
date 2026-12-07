using System.Globalization;
using System.Text.Json.Nodes;
using MayQuetThe.Api;

namespace MayQuetThe.Forms
{
    /// <summary>
    /// MÀN 3 – CHỨC NĂNG CỦA THẺ (chỉ NGƯỜI THUÊ dùng, chủ trọ không có các chức năng này).
    ///  • Mở cổng, mở tủ bưu kiện (đúng tủ của mình), mượn/trả đồ: PIN + chip ký RSA challenge của server.
    ///    Được phép => màn giả lập (FormGiaLap) mở cổng / tủ / kho.
    ///  • Trả hóa đơn điện nước: người thuê bật OTP => OTP + PIN; tắt => chỉ nhập lại PIN.
    ///    Chip kiểm PIN + chữ ký server rồi tự trừ số dư và ký biên lai. NẠP TIỀN chỉ làm bên admin.
    ///  • Đổi PIN: chip kiểm PIN cũ.
    /// MẤT SERVER (OFFLINE): thẻ không bị khóa (khóa nằm trong chip) + PIN (chip tự kiểm) => chỉ chạy chức năng
    /// NGƯỜI THUÊ ĐÃ ỦY QUYỀN (cờ server ký ghi vào chip, người thuê bật/tắt trong app):
    ///  • Mở cổng (thêm MÃ CỬA) · Mở tủ (số tủ trong chip) · Mượn/trả (danh mục cây lưu) · Đổi PIN · Xem thông tin
    ///  • Thanh toán: chỉ khi ủy quyền VÀ tắt OTP (bật OTP => bắt buộc server) – chip tự kiểm cờ này, ký biên lai.
    /// Mọi việc làm offline ghi lại, có mạng lại tự gửi server.
    /// Quá 2 phút không thao tác => tự rút thẻ, xóa PIN khỏi bộ nhớ.
    /// </summary>
    public partial class FormChucNang : Form, IMessageFilter
    {
        private static readonly TimeSpan ThoiGianRanh = TimeSpan.FromMinutes(2);
        private static readonly CultureInfo VN = CultureInfo.GetCultureInfo("vi-VN");

        private readonly PhienThe _phien;
        private DateTime _lanCuoi = DateTime.Now;
        private bool _dangXuLy;

        /// <summary>Lý do kết thúc phiên – hiện ở màn "Cho thẻ vào".</summary>
        public string LyDoKetThuc { get; private set; }

        /// <summary>true = vừa đổi PIN: thoát phiên, quay về màn NHẬP PIN (thẻ vẫn trong khe) để đăng nhập bằng PIN mới.</summary>
        public bool CanNhapLaiPin { get; private set; }

        public FormChucNang(PhienThe phien)
        {
            InitializeComponent();
            _phien = phien;
        }

        private void FormChucNang_Load(object sender, EventArgs e)
        {
            Text = "Thẻ #" + _phien.CardUid + " – " + _phien.HoTen;
            HienThongTin();
            GhiNhatKy(_phien.Offline
                ? "Chip đã xác nhận PIN. Mất kết nối server: chỉ dùng được chức năng người thuê ủy quyền."
                : "Đăng nhập thẻ thành công. Thông tin bên trái được GIẢI MÃ TỪ CHIP (AES) sau khi chip xác nhận PIN.");
            Application.AddMessageFilter(this);
            tmrRanh.Start();
            if (_phien.Offline) ChuyenOffline();
        }

        private void FormChucNang_FormClosing(object sender, FormClosingEventArgs e)
        {
            tmrRanh.Stop();
            Application.RemoveMessageFilter(this);
            LyDoKetThuc ??= "Đã rút thẻ – phiên làm việc kết thúc";
        }

        // ============================ Các nút chức năng ============================
        /// <summary>
        /// MỞ CỔNG. Có server: thẻ + PIN là đủ (chip ký RSA challenge của server).
        /// Mất server (khẩn cấp): thẻ + PIN (chip tự kiểm) + MÃ CỬA (so với bản băm server cấp trước đó).
        /// </summary>
        private async void btnMoCong_Click(object sender, EventArgs e)
        {
            if (!_phien.Offline)
            {
                bool matMang = false;
                GhiNhatKy("→ Mở cổng …");
                await ChayAsync(async () =>
                {
                    try
                    {
                        var r = await Program.Api.QuetChucNangAsync(_phien.CardUid, _phien.Pin, "GATE_OPEN", null);
                        bool ok = r["granted"]?.GetValue<bool>() == true;
                        GhiNhatKy((ok ? "✔ " : "✘ ") + r["message"]);
                        if (ok) Program.GiaLap?.MoCong(_phien.HoTen);
                        Bao(ok ? "Mở cổng – CHO PHÉP" : "TỪ CHỐI: " + r["message"], ok);
                    }
                    catch (ApiException ex) when (ex.Status == 0)
                    {
                        matMang = true;
                    }
                });
                if (!matMang) return;
                ChuyenOffline();
            }
            await MoCongOfflineAsync();
        }

        private int _saiMaCua;
        private long _maChungDaNhap = long.MinValue; // version mã chung đã nhập đúng trong phiên này

        /// <summary>
        /// MÃ CHUNG CỦA NHÀ TRỌ: CHỈ cần khi MẤT SERVER, trước các chức năng chung chạy offline (cổng, tủ bưu kiện,
        /// mượn / trả đồ). Có server thì server tự kiểm thẻ + PIN, không hỏi mã. Nhập 1 lần mỗi lần cắm thẻ; chủ trọ đổi
        /// mã => cây tải bản băm mới (nhịp server mỗi giây) => phải nhập lại mã mới. Sai 5 lần => đẩy thẻ ra.
        /// </summary>
        private async Task<bool> XacNhanMaChungAsync()
        {
            if (!MaCua.CoMa)
            {
                GhiNhatKy("✘ Cây chưa có mã chung (chủ trọ chưa đặt, hoặc cây chưa từng đồng bộ với server)");
                Bao("Chưa có mã chung của nhà trọ – liên hệ chủ trọ", false);
                return false;
            }
            if (_maChungDaNhap == MaCua.Version) return true;
            string ma = await FormNhapText.HoiAsync(this, "Mã chung của nhà trọ",
                "Nhập MÃ CHUNG của nhà trọ để dùng cổng / tủ / đồ dùng chung:", true, an: true);
            if (string.IsNullOrEmpty(ma) || _phien.CardUid == null) return false;
            if (await Task.Run(() => MaCua.Dung(ma)))
            {
                _saiMaCua = 0;
                _maChungDaNhap = MaCua.Version;
                GhiNhatKy("✔ Mã chung đúng – dùng được các chức năng chung trong phiên này");
                return true;
            }
            _saiMaCua++;
            GhiNhatKy("✘ Sai mã chung (" + _saiMaCua + "/5)");
            if (_saiMaCua >= 5) RutThe("Nhập sai mã chung 5 lần – đã đẩy thẻ ra");
            else Bao("Sai mã chung – còn " + (5 - _saiMaCua) + " lần", false);
            return false;
        }

        /// <summary>Mở cổng khi mất server: PIN chip + mã chung (đã kiểm ở trên) + người thuê ủy quyền.</summary>
        private async Task MoCongOfflineAsync()
        {
            if (!_phien.Duoc(PhienThe.OffCong))
            {
                ChuaUyQuyen("mở cổng");
                return;
            }
            if (!await XacNhanMaChungAsync()) return;
            MaCua.GhiSuKien("GATE", _phien.CardUid); // có mạng lại sẽ gửi lên server lưu lịch sử
            Program.GiaLap?.MoCong(_phien.HoTen);
            GhiNhatKy("✔ Mở cổng OFFLINE: PIN chip + mã chung đúng");
            Bao("Mở cổng (khẩn cấp) – CHO PHÉP", true);
        }

        /// <summary>Mất server: chỉ còn các chức năng người thuê ủy quyền chạy offline.</summary>
        private void ChuyenOffline()
        {
            if (_daBaoOffline) return;
            _daBaoOffline = true;
            _phien.Offline = true;
            DatNut(true);
            Text = "Thẻ #" + _phien.CardUid + " – " + _phien.HoTen + "  [OFFLINE]";
            var ds = new List<string>();
            if (_phien.Duoc(PhienThe.OffCong)) ds.Add("mở cổng");
            if (_phien.Duoc(PhienThe.OffTu)) ds.Add("mở tủ");
            if (_phien.Duoc(PhienThe.OffDo)) ds.Add("mượn/trả đồ");
            if (_phien.Duoc(PhienThe.OffTra)) ds.Add("trả hóa đơn bằng PIN");
            GhiNhatKy("⚠ MẤT KẾT NỐI SERVER – người thuê ủy quyền dùng offline: "
                      + (ds.Count == 0 ? "KHÔNG chức năng nào" : string.Join(", ", ds)) + ".");
        }

        private bool _daBaoOffline;

        private void ChuaUyQuyen(string viec)
        {
            GhiNhatKy("✘ Người thuê chưa ủy quyền " + viec + " khi mất server");
            Bao("Mất kết nối server – bạn chưa cho phép " + viec + " khi offline (bật trong app, mục Thẻ của tôi)", false);
        }

        /// <summary>Gọi server; mất kết nối (Status 0) => chuyển offline, trả true để chạy nhánh offline.</summary>
        private async Task<bool> MatMangAsync(Func<Task> viec)
        {
            if (_phien.Offline) return true;
            bool mat = false;
            await ChayAsync(async () =>
            {
                try
                {
                    await viec();
                }
                catch (ApiException ex) when (ex.Status == 0)
                {
                    mat = true;
                }
            });
            if (mat) ChuyenOffline();
            return mat;
        }

        /// <summary>Không hỏi số tủ: server tự tra tủ đã giao; offline thì dùng SỐ TỦ server đã ghi trong chip.</summary>
        private async void btnTuBuuKien_Click(object sender, EventArgs e)
        {
            if (!await MatMangAsync(() => QuetOnlineAsync("LOCKER_OPEN", "Nhận bưu kiện",
                    r => Program.GiaLap?.MoTu(r["lockerNumber"]?.ToString(), _phien.HoTen)))) return;
            if (!_phien.Duoc(PhienThe.OffTu))
            {
                ChuaUyQuyen("mở tủ");
                return;
            }
            if (string.IsNullOrEmpty(_phien.SoTu))
            {
                GhiNhatKy("✘ Chip không có số tủ (chưa được giao tủ, hoặc thẻ chưa cắm vào cây lúc có server)");
                Bao("Thẻ chưa có số tủ – không mở tủ được khi mất kết nối", false);
                return;
            }
            if (!await XacNhanMaChungAsync()) return;
            MaCua.GhiSuKien("LOCKER", _phien.CardUid, new JsonObject { ["locker"] = _phien.SoTu });
            Program.GiaLap?.MoTu(_phien.SoTu, _phien.HoTen);
            GhiNhatKy("✔ Mở tủ " + _phien.SoTu + " OFFLINE (PIN chip + số tủ lưu trong chip)");
            Bao("Mở tủ " + _phien.SoTu + " – CHO PHÉP", true);
        }

        /// <summary>Mượn: CHỌN vật dụng trong danh mục của khu trọ (không gõ tay) => PIN + chip ký => lưu lịch sử mượn.</summary>
        private async void btnMuonDo_Click(object sender, EventArgs e)
        {
            JsonObject ds = null;
            if (!await MatMangAsync(async () => ds = await Program.Api.DoDungAsync(_phien.CardUid)))
            {
                if (ds == null) return;
                MaCua.LuuDangMuon(_phien.CardUid, ds["borrowed"]?.AsArray() ?? new JsonArray());
                var dong = new List<(string[] o, object tag)>();
                foreach (JsonNode n in ds["items"]?.AsArray() ?? new JsonArray())
                {
                    int con = n["available"]?.GetValue<int>() ?? 0;
                    dong.Add((new[] { n["name"]?.ToString(), con + " / " + n["quantity"], con > 0 ? "Còn" : "Hết" },
                              con > 0 ? n["itemId"]!.GetValue<long>() : null));
                }
                object chon = await FormChonMuc.ChonAsync(this, "Mượn vật dụng chung", "Chọn vật dụng muốn mượn:",
                    new[] { "Vật dụng", "Còn / tổng", "" }, dong, "Mượn", LichSu(ds));
                if (chon is not long itemId) return;

                string ten = dong.First(d => d.tag is long id && id == itemId).o[0];
                GhiNhatKy("→ Mượn " + ten + " …");
                if (!await MatMangAsync(async () =>
                    {
                        var r = await Program.Api.MuonDoAsync(_phien.CardUid, _phien.Pin, itemId);
                        bool ok = r["granted"]?.GetValue<bool>() == true;
                        GhiNhatKy((ok ? "✔ " : "✘ ") + r["message"]);
                        if (ok) Program.GiaLap?.KhoDo(true, ten, _phien.HoTen);
                        Bao(ok ? "Đã mượn " + ten : "TỪ CHỐI: " + r["message"], ok);
                    })) return;
                if (_phien.Duoc(PhienThe.OffDo)) { if (await XacNhanMaChungAsync()) MuonOffline(itemId, ten); }
                else ChuaUyQuyen("mượn/trả đồ");
                return;
            }
            if (!_phien.Duoc(PhienThe.OffDo))
            {
                ChuaUyQuyen("mượn/trả đồ");
                return;
            }
            if (!await XacNhanMaChungAsync()) return;
            var dsOff = new List<(string[] o, object tag)>();
            foreach (JsonNode n in MaCua.DanhMucDo)
                dsOff.Add((new[] { n["name"]?.ToString(), n["quantity"]?.ToString() }, n["itemId"]!.GetValue<long>()));
            if (dsOff.Count == 0)
            {
                Bao("Cây chưa có danh mục vật dụng (chưa đồng bộ với server)", false);
                return;
            }
            object c2 = await FormChonMuc.ChonAsync(this, "Mượn vật dụng chung [OFFLINE]",
                "Mất kết nối server – không kiểm được còn/hết, lượt mượn sẽ gửi server khi có mạng lại:",
                new[] { "Vật dụng", "Tổng số" }, dsOff, "Mượn", DangMuonText());
            if (c2 is not long itemOff) return;
            MuonOffline(itemOff, dsOff.First(d => d.tag is long id && id == itemOff).o[0]);
        }

        private void MuonOffline(long itemId, string ten)
        {
            string refId = Guid.NewGuid().ToString("N");
            MaCua.MuonOffline(_phien.CardUid, itemId, ten, refId);
            MaCua.GhiSuKien("BORROW", _phien.CardUid, new JsonObject { ["itemId"] = itemId, ["offlineRef"] = refId });
            Program.GiaLap?.KhoDo(true, ten, _phien.HoTen);
            GhiNhatKy("✔ Mượn " + ten + " (OFFLINE – PIN chip) – sẽ gửi server khi có mạng");
            Bao("Đã mượn " + ten, true);
        }

        /// <summary>Trả: CHỌN trong danh sách đồ thẻ này đang mượn => PIN + chip ký => đóng lượt mượn.</summary>
        private async void btnTraDo_Click(object sender, EventArgs e)
        {
            JsonObject ds = null;
            if (!await MatMangAsync(async () => ds = await Program.Api.DoDungAsync(_phien.CardUid)))
            {
                if (ds == null) return;
                MaCua.LuuDangMuon(_phien.CardUid, ds["borrowed"]?.AsArray() ?? new JsonArray());
                var dong = new List<(string[] o, object tag)>();
                foreach (JsonNode n in ds["borrowed"]?.AsArray() ?? new JsonArray())
                    dong.Add((new[] { n["itemName"]?.ToString(), n["borrowedAt"]?.ToString() }, n["loanId"]!.GetValue<long>()));
                object chon = await FormChonMuc.ChonAsync(this, "Trả vật dụng chung", "Chọn đồ bạn đang mượn để trả:",
                    new[] { "Vật dụng", "Mượn lúc" }, dong, "Trả", LichSu(ds));
                if (chon is not long loanId) return;

                string ten = dong.First(d => d.tag is long id && id == loanId).o[0];
                GhiNhatKy("→ Trả " + ten + " …");
                if (!await MatMangAsync(async () =>
                    {
                        var r = await Program.Api.TraDoAsync(_phien.CardUid, _phien.Pin, loanId);
                        bool ok = r["granted"]?.GetValue<bool>() == true;
                        GhiNhatKy((ok ? "✔ " : "✘ ") + r["message"]);
                        if (ok) Program.GiaLap?.KhoDo(false, ten, _phien.HoTen);
                        Bao(ok ? "Đã trả " + ten : "TỪ CHỐI: " + r["message"], ok);
                    })) return;
                if (_phien.Duoc(PhienThe.OffDo)) { if (await XacNhanMaChungAsync()) TraOffline("L" + loanId, new JsonObject { ["loanId"] = loanId }, ten); }
                else ChuaUyQuyen("mượn/trả đồ");
                return;
            }
            if (!_phien.Duoc(PhienThe.OffDo))
            {
                ChuaUyQuyen("mượn/trả đồ");
                return;
            }
            if (!await XacNhanMaChungAsync()) return;
            var dsOff = new List<(string[] o, object tag)>();
            foreach (JsonNode n in MaCua.DangMuon(_phien.CardUid))
                dsOff.Add((new[] { n["itemName"]?.ToString(), n["borrowedAt"]?.ToString() }, MaCua.KhoaMuon(n)));
            object c2 = await FormChonMuc.ChonAsync(this, "Trả vật dụng chung [OFFLINE]", "Chọn đồ bạn đang mượn để trả:",
                new[] { "Vật dụng", "Mượn lúc" }, dsOff, "Trả");
            if (c2 is not string khoa) return;
            var them = khoa[0] == 'O' ? new JsonObject { ["offlineRef"] = khoa[1..] } : new JsonObject { ["loanId"] = long.Parse(khoa[1..]) };
            TraOffline(khoa, them, dsOff.First(d => d.tag as string == khoa).o[0]);
        }

        private void TraOffline(string khoa, JsonObject them, string ten)
        {
            MaCua.TraOffline(_phien.CardUid, khoa);
            MaCua.GhiSuKien("RETURN", _phien.CardUid, them);
            Program.GiaLap?.KhoDo(false, ten, _phien.HoTen);
            GhiNhatKy("✔ Trả " + ten + " (OFFLINE – PIN chip) – sẽ gửi server khi có mạng");
            Bao("Đã trả " + ten, true);
        }

        private string DangMuonText()
        {
            var sb = new System.Text.StringBuilder("ĐỒ THẺ NÀY ĐANG MƯỢN (bản cây lưu)\r\n");
            foreach (JsonNode n in MaCua.DangMuon(_phien.CardUid))
                sb.Append("• ").Append(n["itemName"]).Append("  – mượn ").Append(n["borrowedAt"]).Append("\r\n");
            return sb.ToString();
        }

        /// <summary>Lịch sử mượn / trả gần đây của thẻ (hiện dưới danh sách chọn).</summary>
        private static string LichSu(JsonObject ds)
        {
            var sb = new System.Text.StringBuilder("LỊCH SỬ MƯỢN / TRẢ CỦA THẺ\r\n");
            foreach (JsonNode n in ds["history"]?.AsArray() ?? new JsonArray())
            {
                string tra = n["returnedAt"]?.ToString();
                sb.Append("• ").Append(n["itemName"]).Append("  – mượn ").Append(n["borrowedAt"])
                  .Append(string.IsNullOrEmpty(tra) ? "  (ĐANG MƯỢN)" : "  – trả " + tra).Append("\r\n");
            }
            return sb.ToString();
        }

        /// <summary>
        /// THANH TOÁN HÓA ĐƠN ĐIỆN NƯỚC: chọn hóa đơn chủ trọ đã chốt => server tự tính số tiền
        /// => OTP (nếu bật) + nhập lại PIN => chip trừ số dư, ký biên lai => server gạch nợ hóa đơn.
        /// </summary>
        private async void btnThanhToan_Click(object sender, EventArgs e)
        {
            JsonObject ds = null;
            if (await MatMangAsync(async () => ds = await Program.Api.HoaDonAsync(_phien.CardUid)))
            {
                await ThanhToanOfflineAsync();
                return;
            }
            if (ds == null) return;
            var dong = new List<(string[] o, object tag)>();
            var soTienChip = new Dictionary<long, int>();
            foreach (JsonNode n in ds["items"]?.AsArray() ?? new JsonArray())
            {
                long id = n["invoiceId"]!.GetValue<long>();
                int? chip = n["chipAmount"] is JsonValue v && v.TryGetValue(out int x) ? x : null;
                if (chip.HasValue) soTienChip[id] = chip.Value;
                decimal tong = n["totalAmount"]?.GetValue<decimal>() ?? 0;
                dong.Add((new[] { "Kỳ " + n["billingCycle"], tong.ToString("N0", VN) + "đ", n["dueDate"]?.ToString() ?? "—",
                                  chip.HasValue ? Tien(chip.Value) : n["note"]?.ToString() },
                          chip.HasValue ? id : null));
            }
            object chon = await FormChonMuc.ChonAsync(this, "Thanh toán hóa đơn điện nước",
                "Hóa đơn chủ trọ đã chốt, chưa thanh toán (số dư thẻ: " + Tien(_phien.SoDu) + "):",
                new[] { "Hóa đơn", "Tổng tiền", "Hạn trả", "Trừ trên thẻ" }, dong, "Thanh toán");
            if (chon is not long invoiceId) return;
            int soTien = soTienChip[invoiceId];
            string ky = dong.First(d => d.tag is long i && i == invoiceId).o[0];

            // B1: server tạo yêu cầu thanh toán đúng số tiền của hóa đơn
            string requestId = null;
            bool canOtp = true;
            GhiNhatKy("→ Thanh toán hóa đơn " + ky + " (" + Tien(soTien) + ") …");
            await ChayAsync(async () =>
            {
                var r = await Program.Api.XinThanhToanHoaDonAsync(_phien.CardUid, invoiceId);
                requestId = r["requestId"]?.ToString();
                canOtp = r["otpRequired"]?.GetValue<bool>() != false;
                GhiNhatKy(canOtp
                    ? "  Mã OTP đã gửi về điện thoại người thuê (hiệu lực " + r["expiresInSeconds"] + " giây)"
                    : "  Người thuê đã tắt OTP thanh toán – chỉ cần nhập lại PIN");
            });
            if (requestId == null) return;

            // B2: OTP + nhập lại PIN (sai thì cho nhập lại, OTP vẫn giữ)
            while (true)
            {
                using var f = new FormXacNhan2Lop("TRẢ HÓA ĐƠN " + ky.ToUpper() + " – " + Tien(soTien), canOtp);
                if (await CuaSo.MoAsync(f, this) != DialogResult.OK)
                {
                    GhiNhatKy("  Đã hủy thanh toán");
                    return;
                }
                bool xong = false;
                await ChayAsync(async () =>
                {
                    var r = await Program.Api.ThanhToanHoaDonAsync(_phien.CardUid, invoiceId, requestId, canOtp ? f.Otp : "", f.Pin);
                    _phien.SoDu = r["balance"]?.GetValue<int>() ?? _phien.SoDu;
                    lblSoDu.Text = "Số dư trên thẻ: " + Tien(_phien.SoDu);
                    bool daTra = r["paid"]?.GetValue<bool>() == true;
                    GhiNhatKy((daTra ? "✔ " : "⚠ ") + r["message"] + " – số dư trên chip: " + Tien(_phien.SoDu));
                    Bao(r["message"]?.ToString(), daTra);
                    xong = true;
                }, tuRutTheKhiKhoa: true);
                if (xong || _phien.CardUid == null) return;
                if (!await CuaSo.HoiAsync(this, canOtp ? "Nhập lại mã OTP / PIN?" : "Nhập lại PIN?", "Chưa thanh toán")) return;
            }
        }

        /// <summary>
        /// TRẢ HÓA ĐƠN KHI MẤT SERVER: chỉ khi người thuê ủy quyền VÀ tắt OTP (cờ server ghi trong chip – chip tự kiểm).
        /// Danh sách hóa đơn = bản server ghi vào chip lần gần nhất. Chip trừ tiền + ký biên lai, có mạng lại server gạch nợ.
        /// </summary>
        private async Task ThanhToanOfflineAsync()
        {
            if (!_phien.Duoc(PhienThe.OffTra))
            {
                GhiNhatKy("✘ Thanh toán offline chưa được ủy quyền, hoặc thẻ đang bật OTP thanh toán – cần server");
                Bao("Mất kết nối server – thanh toán cần server (bạn chưa cho phép trả offline, hoặc đang bật OTP)", false);
                return;
            }
            var dong = new List<(string[] o, object tag)>();
            foreach (var h in _phien.HoaDonCho)
            {
                bool daTra = MaCua.DaTraHoaDon(_phien.CardUid, h.Id);
                dong.Add((new[] { "Kỳ " + h.Ky, Tien(h.SoTien), daTra ? "Đã trả (chờ gửi server)" : "Chưa trả" }, daTra ? null : h.Id));
            }
            object chon = await FormChonMuc.ChonAsync(this, "Trả hóa đơn điện nước [OFFLINE – bằng PIN]",
                "Hóa đơn lưu trong chip (số dư thẻ: " + (_phien.Duoc(PhienThe.OffXem) ? Tien(_phien.SoDu) : "ẩn") + "):",
                new[] { "Hóa đơn", "Số tiền", "" }, dong, "Thanh toán");
            if (chon is not long invoiceId) return;
            var hd = _phien.HoaDonCho.First(x => x.Id == invoiceId);
            if (!await CuaSo.HoiAsync(this, "Bạn có chắc chắn trả hóa đơn kỳ " + hd.Ky + " – " + Tien(hd.SoTien) + "?", "Xác nhận thanh toán")) return;

            using var f = new FormXacNhan2Lop("TRẢ HÓA ĐƠN KỲ " + hd.Ky + " – " + Tien(hd.SoTien) + " (OFFLINE)", false);
            if (await CuaSo.MoAsync(f, this) != DialogResult.OK) return;
            await ChayAsync(async () =>
            {
                var r = await Program.DauDoc.TraBangPinAsync(_phien.CardUid, f.Pin, hd.SoTien);
                _phien.SoDu = r["balance"]?.GetValue<int>() ?? _phien.SoDu;
                if (_phien.Duoc(PhienThe.OffXem)) lblSoDu.Text = "Số dư trên thẻ: " + Tien(_phien.SoDu);
                MaCua.GhiDaTraHoaDon(_phien.CardUid, invoiceId);
                MaCua.GhiSuKien("PAY", _phien.CardUid, new JsonObject
                {
                    ["invoiceId"] = invoiceId, ["amount"] = hd.SoTien, ["balance"] = r["balance"]?.GetValue<int>(),
                    ["txCounter"] = r["txCounter"]?.GetValue<int>(), ["nonceHex"] = r["nonceHex"]?.ToString(),
                    ["receiptSignatureHex"] = r["receiptSignatureHex"]?.ToString()
                });
                GhiNhatKy("✔ Trả hóa đơn kỳ " + hd.Ky + " bằng PIN (OFFLINE) – chip đã trừ " + Tien(hd.SoTien)
                          + ", biên lai chip ký sẽ gửi server khi có mạng");
                Bao("Đã trả hóa đơn kỳ " + hd.Ky, true);
            }, tuRutTheKhiKhoa: true);
        }

        /// <summary>Đổi PIN CHỈ khi có server (server ghi nhận lần đổi). Mất server => chặn, không ghi gì xuống chip.</summary>
        private async void btnDoiPin_Click(object sender, EventArgs e)
        {
            if (_phien.Offline)
            {
                ChanDoiPinOffline();
                return;
            }
            using var f = new FormDoiPin();
            if (await CuaSo.MoAsync(f, this) != DialogResult.OK) return;
            if (await MatMangAsync(async () =>
                {
                    await Program.Api.DoiPinAsync(_phien.CardUid, f.PinCu, f.PinMoi);
                    GhiNhatKy("✔ Đã đổi PIN trên chip");
                    DangXuatSauDoiPin();
                }))
                ChanDoiPinOffline(); // mất server giữa chừng: PIN cũ giữ nguyên
        }

        private void ChanDoiPinOffline()
        {
            GhiNhatKy("✘ Mất kết nối server – không cho đổi PIN (PIN cũ giữ nguyên)");
            Bao("Mất kết nối server – không đổi PIN được. Thử lại khi có mạng.", false);
        }

        /// <summary>Đổi PIN xong: đăng xuất phiên (xóa PIN cũ khỏi bộ nhớ) => về màn nhập PIN, nhập PIN mới.</summary>
        private void DangXuatSauDoiPin()
        {
            Bao("Đã đổi PIN – mời nhập lại PIN mới", true);
            CanNhapLaiPin = true;
            LyDoKetThuc = "Đã đổi PIN – nhập PIN mới để tiếp tục";
            _phien.Xoa();
            if (!IsDisposed) Close();
        }

        private void btnRutThe_Click(object sender, EventArgs e) => RutThe("Đã rút thẻ – phiên làm việc kết thúc");

        // ============================ Xử lý ============================
        /// <param name="khiChoPhep">Server cho phép => điều khiển thiết bị giả lập (cổng / tủ / kho).</param>
        private async Task QuetOnlineAsync(string action, string ghiChu, Action<JsonObject> khiChoPhep = null)
        {
            GhiNhatKy("→ " + TenChucNang(action) + (ghiChu == null ? "" : " (" + ghiChu + ")") + " …");
            var r = await Program.Api.QuetChucNangAsync(_phien.CardUid, _phien.Pin, action, ghiChu);
            bool ok = r["granted"]?.GetValue<bool>() == true;
            GhiNhatKy((ok ? "✔ " : "✘ ") + r["message"]);
            if (ok) khiChoPhep?.Invoke(r);
            Bao(ok ? TenChucNang(action) + " – CHO PHÉP" : "TỪ CHỐI: " + r["message"], ok);
        }

        /// <summary>Gọi server, khóa nút trong lúc chờ, hiện lỗi; thẻ bị khóa/thu hồi => đẩy thẻ ra.</summary>
        private async Task ChayAsync(Func<Task> viec, bool tuRutTheKhiKhoa = true)
        {
            _dangXuLy = true;
            UseWaitCursor = true;
            DatNut(false);
            try
            {
                await viec();
            }
            catch (ApiException ex)
            {
                GhiNhatKy("✘ " + ex.ThongBao);
                Bao(ex.ThongBao, false);
                string m = ex.Message.ToLowerInvariant();
                if (tuRutTheKhiKhoa && (ex.PinTriesRemaining == 0 || m.Contains("bị khóa") || m.Contains("thu hồi")))
                {
                    RutThe("Thẻ không còn dùng được (" + ex.Message + ") – đã đẩy thẻ ra");
                }
            }
            finally
            {
                _dangXuLy = false;
                UseWaitCursor = false;
                DatNut(true);
                _lanCuoi = DateTime.Now;
            }
        }

        private void RutThe(string lyDo)
        {
            LyDoKetThuc = lyDo;
            _phien.Xoa();
            if (!IsDisposed) Close();
        }

        // ============================ Hẹn giờ rảnh ============================
        public bool PreFilterMessage(ref Message m)
        {
            const int WM_KEYDOWN = 0x0100, WM_LBUTTONDOWN = 0x0201, WM_MOUSEMOVE = 0x0200;
            if (m.Msg == WM_KEYDOWN || m.Msg == WM_LBUTTONDOWN || m.Msg == WM_MOUSEMOVE) _lanCuoi = DateTime.Now;
            return false;
        }

        private void tmrRanh_Tick(object sender, EventArgs e)
        {
            // SoDangMo tính cả chính màn này (cũng mở bằng CuaSo.MoAsync) => chỉ tự rút khi không có cửa sổ con nào khác
            if (!_dangXuLy && DateTime.Now - _lanCuoi > ThoiGianRanh && CuaSo.SoDangMo <= 1)
            {
                RutThe("Quá 2 phút không thao tác – đã tự rút thẻ và xóa PIN khỏi bộ nhớ");
            }
        }

        // ============================ Hiển thị ============================
        private void HienThongTin()
        {
            lblHoTen.Text = _phien.HoTen;
            lblChiTiet.Text = "Ngày sinh: " + _phien.NgaySinh + "\nCCCD: " + _phien.Cccd + "\nSĐT: " + _phien.Sdt
                              + "\nPhòng: " + _phien.Phong + " – " + _phien.KhuTro
                              + "\nTủ bưu kiện: " + (_phien.TuChip == "—" ? "chưa giao" : _phien.TuChip)
                              + "\nNgày ĐK: " + _phien.NgayDangKy + "\nHạn SD: " + _phien.HanSuDung
                              + "\nTrạng thái: " + _phien.TrangThai;
            lblSoDu.Text = "Số dư trên thẻ: " + Tien(_phien.SoDu);
            if (_phien.Anh != null)
            {
                try
                {
                    using var ms = new MemoryStream(_phien.Anh);
                    picAnh.Image = Image.FromStream(ms);
                }
                catch (ArgumentException)
                {
                    picAnh.Image = null;
                }
            }
        }

        private void DatNut(bool bat)
        {
            // Offline: chỉ bật chức năng người thuê ủy quyền (cờ trong chip)
            bool Off(Button b) => b == btnRutThe
                || (b == btnMoCong && _phien.Duoc(PhienThe.OffCong)) || (b == btnTuBuuKien && _phien.Duoc(PhienThe.OffTu))
                || ((b == btnMuonDo || b == btnTraDo) && _phien.Duoc(PhienThe.OffDo))
                || (b == btnThanhToan && _phien.Duoc(PhienThe.OffTra)); // đổi PIN: luôn khóa khi offline
            foreach (var b in new[] { btnMoCong, btnTuBuuKien, btnMuonDo, btnTraDo, btnDoiPin, btnThanhToan, btnRutThe })
                b.Enabled = bat && (!_phien.Offline || Off(b));
        }

        private void GhiNhatKy(string s) => txtNhatKy.AppendText(DateTime.Now.ToString("HH:mm:ss") + "  " + s + Environment.NewLine);

        private void Bao(string s, bool ok) => FormThongBao.Hien(this, s, ok);

        /// <summary>Chip lưu số dư theo đơn vị 1.000đ – hiển thị ra VND.</summary>
        private static string Tien(int donVi) => ((long)donVi * 1000).ToString("N0", VN) + "đ";

        private static string TenChucNang(string action) => action switch
        {
            "GATE_OPEN" => "Mở cổng",
            "DOOR_IN" => "Vào cổng",
            "DOOR_OUT" => "Ra cổng",
            "LOCKER_OPEN" => "Mở tủ bưu kiện",
            "ITEM_BORROW" => "Mượn đồ",
            "ITEM_RETURN" => "Trả đồ",
            _ => action
        };
    }
}
