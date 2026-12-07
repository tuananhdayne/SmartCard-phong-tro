using System.Text.Json.Nodes;
using MayQuetThe.Api;

namespace MayQuetThe.Forms
{
    /// <summary>
    /// MÀN 1 – MỜI CẮM THẺ (giống cây quẹt thật).
    ///  • Máy tự dò đầu đọc mỗi giây. Bên cửa sổ thẻ bấm "Cắm thẻ" => máy hiện thẻ đó + bàn phím PIN.
    ///  • PIN đúng (chip tự kiểm) mới hiện các chức năng.
    ///  • Rút thẻ bên cửa sổ thẻ => phiên kết thúc ngay (đóng mọi màn, xóa PIN khỏi RAM).
    ///  • Bấm "Rút thẻ" trên máy / hết giờ / thẻ bị khóa => máy đẩy thẻ ra khỏi đầu đọc.
    ///  • Mỗi phiên đúng 1 thẻ: mọi lệnh gửi kèm mã thẻ của phiên, đầu đọc từ chối nếu thẻ khác.
    /// Cây dò khe thẻ THẲNG ở đầu đọc (trạng thái chip, khóa nằm trong chip). Server chạy nền: vừa cắm thẻ thì
    /// server ghi khóa xuống chip, tải mã cửa mới, nhận các lượt mở cổng lúc offline.
    /// Server sập => thẻ không bị khóa + PIN (chip tự kiểm) dùng được chức năng người thuê ủy quyền (cờ trong chip).
    /// </summary>
    public partial class FormChoThe : Form
    {
        private bool _dangDoc;          // đang gọi server dò đầu đọc
        private bool _trongPhien;       // đang có phiên (màn PIN / chức năng đang mở)
        private long _seqPhien = -1;    // lượt cắm thẻ của phiên hiện tại
        private long _seqDaXuLy = -1;   // lượt cắm thẻ đã xử lý (tránh mở lại phiên cho cùng 1 lần cắm)
        private string _lyDoNgoai;      // thẻ bị rút ra giữa phiên
        private bool _matKetNoi;        // lần dò trước không tới được server / đầu đọc
        private bool _dangDongBo;       // đang tải mã cửa / gửi nhật ký offline
        private bool _dangKiemServer;   // nhịp kiểm server đang chạy
        private bool _coServer;         // lần kiểm server gần nhất thành công

        public FormChoThe()
        {
            InitializeComponent();
            Text = "MÁY QUẸT THẺ THÔNG MINH – " + Program.Api?.TerminalId;
        }

        private void FormChoThe_Load(object sender, EventArgs e)
        {
            HienCho();
            // Mở màn giả lập cổng / tủ / kho ngay cạnh cây quẹt
            Program.GiaLap = new FormGiaLap();
            var man = Screen.FromControl(this).WorkingArea;
            Program.GiaLap.Location = new Point(Math.Min(Right + 8, man.Right - Program.GiaLap.Width), Top);
            Program.GiaLap.Show(); // không owner: cửa sổ độc lập, bấm vào là nổi lên
            FormClosed += (_, _) => { Program.GiaLap.ChoPhepDong = true; Program.GiaLap.Close(); };
            tmrDauDoc.Start();
        }

        // ============================ Dò đầu đọc (thẳng, không qua server) ============================
        private async void tmrDauDoc_Tick(object sender, EventArgs e)
        {
            _ = KiemServerAsync(); // chạy nền, không bao giờ chặn việc đọc thẻ
            if (_dangDoc) return;
            _dangDoc = true;
            try
            {
                JsonObject r = await DocDauDocAsync();
                if (_matKetNoi)
                {
                    _matKetNoi = false;
                    lblThongBao.Text = _coServer ? "" : ThongBaoOffline;
                }
                bool coThe = r["cardPresent"]?.GetValue<bool>() == true;
                long seq = r["insertSeq"]?.GetValue<long>() ?? 0;

                if (_trongPhien)
                {
                    // Thẻ bị rút ra (hoặc đổi thẻ khác) giữa phiên => kết thúc phiên ngay
                    if (!coThe || seq != _seqPhien) KetThucTuNgoai("Thẻ đã được rút ra – kết thúc phiên");
                    return;
                }
                if (!coThe)
                {
                    _seqDaXuLy = seq;
                    HienCho();
                    return;
                }
                if (seq == _seqDaXuLy) return; // lần cắm này đã xử lý, chờ rút thẻ

                // Vừa cắm thẻ + có server => server ghi khóa + cờ ủy quyền/số tủ/hóa đơn xuống chip trước, rồi đọc lại chip
                if (_coServer && await DongBoTheVuaCamAsync()) r = await DocDauDocAsync();
                HienThe(r);
                string chip = r["chipState"]?.ToString();
                if (chip == "BLANK")
                {
                    // KHÔNG đánh dấu đã xử lý: thẻ trắng nằm trong máy để chủ trọ cấp, cấp xong lần dò sau tự mở phiên
                    lblThongBao.Text = _coServer
                        ? "Thẻ TRẮNG – để nguyên trong máy, chủ trọ bấm \"Cấp thẻ\" trên app (cấp xong máy tự nhận)"
                        : "Thẻ TRẮNG – mất kết nối server nên chưa cấp được, hãy rút thẻ ra";
                    btnRutThe.Enabled = true;
                    return;
                }
                _seqDaXuLy = seq;
                if (chip == "LOCKED")
                {
                    // Khóa nằm TRONG CHIP: có hay không có server cũng không mở phiên, chỉ admin mở khóa
                    lblThongBao.Text = "🔒 Thẻ đang bị KHÓA – liên hệ admin (chủ trọ) mở khóa rồi cắm lại";
                    btnRutThe.Enabled = true;
                    return;
                }
                if (chip != "PERSONALIZED")
                {
                    lblThongBao.Text = "⚠ Chip ở trạng thái lạ (" + chip + ") – hãy rút thẻ ra";
                    btnRutThe.Enabled = true;
                    return;
                }
                lblThongBao.Text = _coServer ? "" : ThongBaoOffline;
                _trongPhien = true;
                _seqPhien = seq;
                _lyDoNgoai = null;
                // Mở phiên SAU khi Tick kết thúc: timer vẫn phải dò tiếp để biết thẻ bị rút
                BeginInvoke(new Action(async () => await BatDauPhienAsync(r, !_coServer)));
            }
            catch (ApiException ex)
            {
                _matKetNoi = true;
                lblThongBao.Text = "⚠ Không đọc được đầu đọc của cây – đang tự thử lại… (" + ex.ThongBao + ")";
            }
            finally
            {
                _dangDoc = false;
            }
        }

        private long _verTu = long.MinValue; // version dãy tủ lần tải trước

        private const string ThongBaoOffline =
            "⚠ MẤT KẾT NỐI SERVER – thẻ (không bị khóa) + PIN dùng được các chức năng người thuê đã ủy quyền offline.";

        /// <summary>
        /// NHỊP SERVER (chạy nền mỗi giây): biết server còn sống không, tải mã cửa mới, gửi việc làm lúc offline.
        /// Server sập / sống lại => chỉ đổi dòng thông báo, cây vẫn đọc thẻ bình thường.
        /// </summary>
        private async Task KiemServerAsync()
        {
            if (_dangKiemServer) return;
            _dangKiemServer = true;
            try
            {
                JsonObject r = await Program.Api.DocDauDocAsync();
                if (!_coServer)
                {
                    _coServer = true;
                    lblThongBao.Text = "✔ Đã kết nối server";
                    _ = Program.GiaLap?.TaiSoDoTuAsync();
                    _ = DongBoMaCuaAsync();
                }
                // Mã cửa đổi trên server => version khác => cập nhật NGAY; có việc offline chờ gửi => gửi luôn
                // Chủ trọ thêm / xóa / giao tủ trong app => version dãy tủ đổi => vẽ lại dãy tủ bên màn giả lập ngay
                long verTu = r["lockerVersion"]?.GetValue<long>() ?? 0;
                if (verTu != _verTu)
                {
                    _verTu = verTu;
                    _ = Program.GiaLap?.TaiSoDoTuAsync();
                }
                long ver = r["doorCodeVersion"]?.GetValue<long>() ?? 0;
                if (ver != MaCua.Version || MaCua.LanDongBo == DateTime.MinValue || MaCua.ChoGui() != null) _ = DongBoMaCuaAsync();
            }
            catch (ApiException)
            {
                if (_coServer || !_daBaoOffline)
                {
                    _daBaoOffline = true;
                    if (!_trongPhien) lblThongBao.Text = ThongBaoOffline;
                }
                _coServer = false;
            }
            finally
            {
                _dangKiemServer = false;
            }
        }

        private bool _daBaoOffline;

        /// <summary>Thẻ vừa cắm: gọi server 1 lần để server ghi khóa xuống chip. true = server đã xử lý.</summary>
        private async Task<bool> DongBoTheVuaCamAsync()
        {
            try
            {
                await Program.Api.DocDauDocAsync();
                return true;
            }
            catch (ApiException)
            {
                _coServer = false;
                return false;
            }
        }

        /// <summary>Hỏi THẲNG đầu đọc: có thẻ không, mã thẻ, trạng thái chip (BLANK / PERSONALIZED / LOCKED).</summary>
        private static async Task<JsonObject> DocDauDocAsync()
        {
            JsonObject s = await Program.DauDoc.TrangThaiAsync();
            string uid = s["cardUid"]?.ToString() ?? "";
            bool coThe = s["cardPresent"]?.GetValue<bool>() == true && uid.Length > 0;
            return new JsonObject
            {
                ["cardPresent"] = coThe,
                ["cardUid"] = coThe ? uid : null,
                ["insertSeq"] = s["insertSeq"]?.GetValue<long>() ?? 0,
                ["chipState"] = s["cardState"]?.ToString(),
                ["pinTriesRemaining"] = s["pinTriesRemaining"]?.DeepClone()
            };
        }

        /// <summary>Tải mã cửa (bản băm) + thẻ bị khóa từ server, gửi nhật ký mở cổng lúc offline.</summary>
        private async Task DongBoMaCuaAsync()
        {
            if (_dangDongBo) return;
            _dangDongBo = true;
            try
            {
                long cu = MaCua.Version;
                MaCua.CapNhat(await Program.Api.DongBoMaCuaAsync());
                if (cu >= 0 && cu != MaCua.Version) lblThongBao.Text = "✔ Mã cửa vừa được đổi trên server – đã cập nhật";
                // Gửi việc đã làm lúc mất server
                JsonArray log = MaCua.ChoGui();
                if (log != null)
                {
                    int n = log.Count;
                    var r = await Program.Api.DongBoOfflineAsync(log);
                    MaCua.DaGui(n);
                    var cb = r["warnings"] as JsonArray;
                    lblThongBao.Text = "✔ Đã gửi " + n + " việc làm lúc offline lên server"
                        + (cb != null && cb.Count > 0 ? "  ⚠ " + string.Join(" | ", cb.Select(x => x?.ToString())) : "");
                }
            }
            catch (ApiException)
            {
                // lần dò sau thử lại
            }
            finally
            {
                _dangDongBo = false;
            }
        }

        // ============================ Phiên 1 thẻ ============================
        private async Task BatDauPhienAsync(JsonObject r, bool offline)
        {
            string uid = r["cardUid"]?.ToString();
            btnRutThe.Enabled = false;
            // Chưa nhập PIN: chỉ biết MÃ THẺ (họ tên, phòng… mã hóa trong chip, đúng PIN mới đọc ra)
            var phien = new PhienThe { CardUid = uid, Offline = offline };
            string lyDo = "Đã rút thẻ – phiên làm việc kết thúc";
            try
            {
                string canhBao = offline ? "Mất kết nối server – chỉ dùng được chức năng bạn đã ủy quyền offline" : null;
                int? tries = r["pinTriesRemaining"] is JsonValue tv && tv.TryGetValue(out int t) ? t : null;

                while (true)
                {
                    // ② Nhập PIN – đúng PIN mới sang màn chức năng
                    // Các màn mở KHÔNG CHẶN: kéo tự do, bấm màn nào màn đó nổi lên (cây quẹt, giả lập vẫn dùng được)
                    bool pinDung;
                    using (var f = new FormNhapPin(phien, tries, canhBao))
                    {
                        pinDung = await CuaSo.MoAsync(f, this, khoaNutCuaCanh: false) == DialogResult.OK;
                    }
                    if (!pinDung || _lyDoNgoai != null) break;

                    // ③ Chức năng – đến khi rút thẻ / hết giờ / thẻ bị khóa / đổi PIN
                    using var g = new FormChucNang(phien);
                    await CuaSo.MoAsync(g, this, khoaNutCuaCanh: false);
                    lyDo = g.LyDoKetThuc ?? lyDo;
                    if (!g.CanNhapLaiPin || _lyDoNgoai != null) break;

                    // Vừa đổi PIN: đăng xuất, thẻ vẫn trong khe => quay lại màn nhập PIN (phiên mới, PIN cũ đã xóa)
                    phien.Xoa();
                    phien = new PhienThe { CardUid = uid, Offline = phien.Offline };
                    tries = null;
                    canhBao = "Đã đổi PIN – nhập PIN MỚI để tiếp tục";
                }
            }
            finally
            {
                phien.Xoa(); // PIN không còn trong bộ nhớ
                _trongPhien = false;
            }

            if (_lyDoNgoai != null)
            {
                lyDo = _lyDoNgoai; // người dùng đã rút thẻ ở đầu đọc
            }
            else
            {
                await DayTheRaAsync(); // kết thúc trên máy => máy đẩy thẻ ra
            }
            lblThongBao.Text = lyDo;
            HienCho();
        }

        /// <summary>Thẻ bị rút khỏi đầu đọc: đóng mọi màn đang mở của phiên.</summary>
        private void KetThucTuNgoai(string lyDo)
        {
            _lyDoNgoai = lyDo;
            foreach (Form f in Application.OpenForms.Cast<Form>().Reverse().ToList())
            {
                if (f != this && f is not FormGiaLap && !f.IsDisposed) f.Close();
            }
        }

        private async void btnRutThe_Click(object sender, EventArgs e) => await DayTheRaAsync();

        private async Task DayTheRaAsync()
        {
            try
            {
                await Program.DauDoc.DayTheRaAsync(); // cây tự đẩy thẻ ra qua đầu đọc, không cần server
                btnRutThe.Enabled = false;
            }
            catch (ApiException ex)
            {
                lblThongBao.Text = "⚠ Không đẩy được thẻ ra: " + ex.ThongBao;
                btnRutThe.Enabled = true;
            }
        }

        // ============================ Hiển thị ============================
        private void HienCho()
        {
            lblTieuDe.Text = "① MỜI CẮM THẺ";
            lblKhe.Text = "⏳ Đang chờ thẻ…";
            lblKhe.ForeColor = Color.FromArgb(159, 176, 194);
            lblChuThe.Text = "Cắm thẻ vào đầu đọc để bắt đầu";
            btnRutThe.Enabled = false;
        }

        private void HienThe(JsonObject r)
        {
            // Chỉ hiện dữ liệu đọc từ THẺ: mã thẻ + trạng thái chip. Thông tin chủ thẻ nằm mã hóa trong chip.
            bool reg = r["chipState"]?.ToString() == "PERSONALIZED";
            string chip = r["chipState"]?.ToString() switch
            {
                "PERSONALIZED" => "đã cá nhân hóa",
                "BLANK" => "thẻ trắng",
                "LOCKED" => "BỊ KHÓA",
                var s => s ?? "—"
            };
            lblTieuDe.Text = "② ĐÃ NHẬN THẺ";
            lblKhe.Text = "💳 Thẻ #" + r["cardUid"];
            lblKhe.ForeColor = reg ? Color.FromArgb(245, 166, 35) : Color.FromArgb(214, 69, 69);
            lblChuThe.Text = "Chip: " + chip
                + (reg ? "\nThông tin chủ thẻ được mã hóa trong chip\nNhập PIN để chip giải mã và mở các chức năng"
                       : r["chipState"]?.ToString() == "LOCKED" ? "\nKhóa lưu trong chip – chỉ admin mở" : "\nThẻ chưa được cấp");
        }
    }
}
