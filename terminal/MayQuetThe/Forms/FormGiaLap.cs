using System.Drawing.Drawing2D;
using System.Text.Json.Nodes;
using MayQuetThe.Api;

namespace MayQuetThe.Forms
{
    /// <summary>
    /// MÀN GIẢ LẬP THIẾT BỊ (mở cùng cây quẹt): cổng khu trọ, dãy tủ bưu kiện, kho đồ dùng chung.
    /// Chỉ phản ứng KHI SERVER ĐÃ CHO PHÉP (chip ký RSA + PIN đúng):
    ///  • Mở cổng  => 2 cánh cổng trượt ra, 5 giây sau tự đóng.
    ///  • Mở tủ    => đúng tủ của chủ thẻ (số tủ do server trả về) bật sáng "MỞ", 5 giây sau tự đóng.
    ///  • Mượn/trả => cửa kho mở, ghi dòng nhật ký.
    /// Không lưu dữ liệu: sơ đồ tủ tải từ server (không có tên người thuê).
    /// </summary>
    public partial class FormGiaLap : Form
    {
        private static readonly Color MauDong = Color.FromArgb(214, 69, 69);
        private static readonly Color MauMo = Color.FromArgb(46, 158, 91);
        private static readonly TimeSpan GiuMo = TimeSpan.FromSeconds(5);

        private float _doMoCong;          // 0 = đóng, 1 = mở hết
        private bool _congDangMo;
        private DateTime _dongCongLuc;
        private float _doMoKho;
        private bool _khoDangMo;
        private DateTime _dongKhoLuc;
        private readonly Dictionary<string, (Label o, DateTime dongLuc)> _tuDangMo = new();

        /// <summary>Đóng cửa sổ máy quẹt thì mới đóng hẳn; bấm X ở đây chỉ thu nhỏ xuống taskbar.</summary>
        public bool ChoPhepDong { get; set; }

        public FormGiaLap()
        {
            InitializeComponent();
            DoubleBuffered = true;
            typeof(Panel).GetProperty("DoubleBuffered", System.Reflection.BindingFlags.Instance | System.Reflection.BindingFlags.NonPublic)
                ?.SetValue(pnlCong, true);
        }

        private async void FormGiaLap_Load(object sender, EventArgs e)
        {
            tmrHieuUng.Start();
            await TaiSoDoTuAsync();
        }

        private void FormGiaLap_FormClosing(object sender, FormClosingEventArgs e)
        {
            if (!ChoPhepDong && e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true;
                WindowState = FormWindowState.Minimized;
            }
        }

        private async void btnTaiTu_Click(object sender, EventArgs e) => await TaiSoDoTuAsync();

        // ============================ Lệnh từ cây quẹt ============================
        public void MoCong(string ten)
        {
            HienLen();
            _congDangMo = true;
            _dongCongLuc = DateTime.Now + GiuMo;
            lblCong.ForeColor = MauMo;
            lblCong.Text = "● CỔNG ĐANG MỞ – mời " + ten;
        }

        public async void MoTu(string soTu, string ten)
        {
            HienLen();
            if (string.IsNullOrEmpty(soTu)) return;
            if (!TimO(soTu, out Label o))
            {
                await TaiSoDoTuAsync(); // tủ mới đăng ký sau khi mở máy
                if (!TimO(soTu, out o)) return;
            }
            o.BackColor = MauMo;
            o.Text = soTu + "\n🔓 MỞ\n" + ten;
            _tuDangMo[soTu] = (o, DateTime.Now + GiuMo);
            flpTu.ScrollControlIntoView(o);
        }

        public void KhoDo(bool muon, string vatDung, string ten)
        {
            HienLen();
            _khoDangMo = true;
            _dongKhoLuc = DateTime.Now + GiuMo;
            lblKho.ForeColor = MauMo;
            lblKho.Text = "● KHO ĐANG MỞ – " + (muon ? "lấy đồ" : "cất đồ");
            lstKho.Items.Insert(0, DateTime.Now.ToString("HH:mm:ss") + "  " + (muon ? "⬆ MƯỢN  " : "⬇ TRẢ    ") + vatDung + "  (" + ten + ")");
        }

        // ============================ Sơ đồ tủ ============================
        public async Task TaiSoDoTuAsync()
        {
            try
            {
                JsonObject r = await Program.Api.SoDoTuAsync();
                flpTu.SuspendLayout();
                flpTu.Controls.Clear();
                _tuDangMo.Clear();
                foreach (JsonNode n in r["items"]?.AsArray() ?? new JsonArray())
                {
                    string so = n["lockerNumber"]?.ToString();
                    bool coNguoi = n["occupied"]?.GetValue<bool>() == true;
                    flpTu.Controls.Add(new Label
                    {
                        Name = "tu_" + so,
                        Tag = so,
                        Text = so + "\n🔒\n" + (coNguoi ? "đã giao" : "trống"),
                        Size = new Size(84, 84),
                        Margin = new Padding(5),
                        TextAlign = ContentAlignment.MiddleCenter,
                        Font = new Font("Segoe UI", 10F, FontStyle.Bold),
                        ForeColor = Color.White,
                        BackColor = coNguoi ? Color.FromArgb(59, 90, 140) : Color.FromArgb(60, 66, 76)
                    });
                }
                if (flpTu.Controls.Count == 0)
                {
                    flpTu.Controls.Add(new Label
                    {
                        AutoSize = true, ForeColor = Color.FromArgb(159, 176, 194),
                        Text = "Chưa có tủ nào – chủ trọ đăng ký tủ trong app (Tủ bưu kiện)"
                    });
                }
                flpTu.ResumeLayout();
            }
            catch (ApiException ex)
            {
                flpTu.Controls.Clear();
                flpTu.Controls.Add(new Label { AutoSize = true, ForeColor = MauDong, Text = "⚠ " + ex.ThongBao });
            }
        }

        private bool TimO(string soTu, out Label o)
        {
            o = flpTu.Controls.OfType<Label>().FirstOrDefault(l => string.Equals(l.Tag as string, soTu, StringComparison.OrdinalIgnoreCase));
            return o != null;
        }

        // ============================ Hiệu ứng ============================
        private void tmrHieuUng_Tick(object sender, EventArgs e)
        {
            DateTime now = DateTime.Now;
            if (_congDangMo && now > _dongCongLuc)
            {
                _congDangMo = false;
                lblCong.ForeColor = MauDong;
                lblCong.Text = "● CỔNG ĐANG ĐÓNG";
            }
            float dich = _congDangMo ? 1f : 0f;
            if (Math.Abs(_doMoCong - dich) > 0.001f)
            {
                _doMoCong += Math.Sign(dich - _doMoCong) * 0.04f;
                _doMoCong = Math.Clamp(_doMoCong, 0f, 1f);
                pnlCong.Invalidate();
            }

            if (_khoDangMo && now > _dongKhoLuc)
            {
                _khoDangMo = false;
                lblKho.ForeColor = MauDong;
                lblKho.Text = "● KHO ĐANG KHÓA";
            }
            float dichKho = _khoDangMo ? 1f : 0f;
            if (Math.Abs(_doMoKho - dichKho) > 0.001f)
            {
                _doMoKho = Math.Clamp(_doMoKho + Math.Sign(dichKho - _doMoKho) * 0.05f, 0f, 1f);
                pnlKho.Invalidate();
            }

            foreach (var kv in _tuDangMo.Where(kv => now > kv.Value.dongLuc).ToList())
            {
                Label o = kv.Value.o;
                o.BackColor = Color.FromArgb(59, 90, 140);
                o.Text = kv.Key + "\n🔒\nđã giao";
                _tuDangMo.Remove(kv.Key);
            }
        }

        private void pnlCong_Paint(object sender, PaintEventArgs e)
        {
            Graphics g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            int w = pnlCong.Width, h = pnlCong.Height;
            using var tru = new SolidBrush(Color.FromArgb(120, 130, 140));
            g.FillRectangle(tru, 10, 10, 18, h - 20);          // trụ trái
            g.FillRectangle(tru, w - 28, 10, 18, h - 20);      // trụ phải
            int trong = w - 56;                                  // khoảng giữa 2 trụ
            int canh = trong / 2;
            int lui = (int)(canh * 0.92f * _doMoCong);            // cánh trượt vào trong trụ
            using var but = new Pen(Color.FromArgb(200, 210, 220), 3);
            using var nen = new SolidBrush(Color.FromArgb(60, 75, 90));
            var trai = new Rectangle(28 - lui, 20, canh, h - 40);
            var phai = new Rectangle(28 + canh + lui, 20, canh, h - 40);
            g.SetClip(new Rectangle(28, 0, trong, h));
            foreach (var r in new[] { trai, phai })
            {
                g.FillRectangle(nen, r);
                for (int x = r.X + 12; x < r.Right; x += 18) g.DrawLine(but, x, r.Y + 4, x, r.Bottom - 4);
                g.DrawRectangle(but, r);
            }
            g.ResetClip();
            using var den = new SolidBrush(_congDangMo ? MauMo : MauDong);
            g.FillEllipse(den, w / 2 - 9, 2, 18, 14);
        }

        private void pnlKho_Paint(object sender, PaintEventArgs e)
        {
            Graphics g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            int w = pnlKho.Width, h = pnlKho.Height;
            using var ke = new SolidBrush(Color.FromArgb(110, 80, 60));
            using var doVat = new SolidBrush(Color.FromArgb(240, 200, 90));
            for (int y = 25; y < h; y += 35) g.FillRectangle(ke, 10, y, w - 20, 5);   // kệ đồ
            g.FillRectangle(doVat, 30, 8, 30, 17); g.FillEllipse(doVat, 90, 6, 22, 19); g.FillRectangle(doVat, 150, 43, 40, 17);
            // cửa cuốn kéo lên theo độ mở
            using var cuon = new SolidBrush(Color.FromArgb(150, 155, 160));
            int cao = (int)(h * (1 - _doMoKho));
            g.FillRectangle(cuon, 0, 0, w, cao);
            using var vach = new Pen(Color.FromArgb(110, 115, 120), 2);
            for (int y = 8; y < cao; y += 10) g.DrawLine(vach, 0, y, w, y);
        }

        private void HienLen()
        {
            if (!Visible) Show();
            if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal;
        }
    }
}
