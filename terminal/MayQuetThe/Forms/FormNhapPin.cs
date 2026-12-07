using MayQuetThe.Api;

namespace MayQuetThe.Forms
{
    /// <summary>
    /// MÀN 2 – NHẬP PIN.
    /// Có server: PIN -> server -> đầu đọc -> CHIP tự so PIN, đúng mới giải mã thông tin + ảnh + số dư.
    /// Mất server: PIN gửi thẳng đầu đọc, chip tự kiểm PIN rồi trả CỜ ỦY QUYỀN người thuê đã cho (server ký ghi vào chip)
    /// => chỉ chạy các chức năng được ủy quyền; thông tin chủ thẻ chỉ giải mã khi được ủy quyền "xem thông tin".
    /// Sai: chip trừ 1 lượt (còn x lần); 0 lượt: thẻ bị khóa, máy đẩy thẻ ra.
    /// </summary>
    public partial class FormNhapPin : Form
    {
        private readonly PhienThe _phien;

        public FormNhapPin(PhienThe phien, int? soLanConLai, string canhBao)
        {
            InitializeComponent();
            _phien = phien;
            // Chưa có PIN => chưa đọc được gì trong chip ngoài mã thẻ
            lblHoTen.Text = "Thẻ #" + phien.CardUid;
            lblPhong.Text = "Thông tin chủ thẻ được mã hóa trong chip – nhập PIN để giải mã";
            lblThongBao.Text = canhBao != null ? "⚠ " + canhBao
                             : soLanConLai.HasValue ? "Còn " + soLanConLai + " lần nhập PIN" : "";
        }

        private void FormNhapPin_Shown(object sender, EventArgs e) => txtPin.Focus();

        /// <summary>Bàn phím số trên màn hình: 1 handler cho cả 10 nút số.</summary>
        private void btnSo_Click(object sender, EventArgs e)
        {
            if (txtPin.Text.Length < txtPin.MaxLength) txtPin.Text += ((Button)sender).Text;
            txtPin.Focus();
            txtPin.SelectionStart = txtPin.Text.Length;
        }

        private void btnXoa_Click(object sender, EventArgs e)
        {
            txtPin.Clear();
            txtPin.Focus();
        }

        /// <summary>Chỉ cho gõ chữ số.</summary>
        private void txtPin_KeyPress(object sender, KeyPressEventArgs e)
        {
            if (!char.IsDigit(e.KeyChar) && !char.IsControl(e.KeyChar)) e.Handled = true;
        }

        /// <summary>Quên PIN: tự đặt lại nhiều lớp ngay tại máy (thẻ vẫn trong khe).</summary>
        private async void btnQuenPin_Click(object sender, EventArgs e)
        {
            using var f = new FormQuenPin(_phien.CardUid, _phien.HoTen);
            if (await CuaSo.MoAsync(f, this) == DialogResult.OK && !IsDisposed)
            {
                lblThongBao.Text = "PIN đã được đặt lại – nhập PIN mới";
                txtPin.Clear();
                txtPin.Focus();
            }
        }

        private async void btnOk_Click(object sender, EventArgs e)
        {
            string pin = txtPin.Text;
            if (pin.Length < 4)
            {
                lblThongBao.Text = "PIN gồm 4-8 chữ số";
                return;
            }
            Enabled = false;
            UseWaitCursor = true;
            try
            {
                if (!_phien.Offline)
                {
                    try
                    {
                        _phien.NapTuChip(await Program.Api.NhapPinAsync(_phien.CardUid, pin));
                    }
                    catch (ApiException ex) when (ex.Status == 0)
                    {
                        _phien.Offline = true; // server vừa mất kết nối
                    }
                }
                // Cờ ủy quyền + số tủ + hóa đơn chờ trả trong chip (chip kiểm PIN trước khi trả).
                // Có server cũng đọc luôn: lỡ mất server giữa phiên vẫn biết được làm gì.
                try
                {
                    _phien.NapVungOffline((await Program.DauDoc.DocVungOfflineAsync(_phien.CardUid, pin))["offlineHex"]?.ToString());
                }
                catch (ApiException ex) when (!_phien.Offline && ex.PinTriesRemaining == null)
                {
                    _phien.NapVungOffline(null); // có server: không đọc được vùng offline cũng không sao
                }
                if (_phien.Offline)
                {
                    if (_phien.Duoc(PhienThe.OffXem)) _phien.NapTuDauDoc(await Program.DauDoc.DocChipAsync(_phien.CardUid, pin));
                    else _phien.DangNhapOffline();
                }
                _phien.Pin = pin;
                DialogResult = DialogResult.OK; // sang màn chức năng
            }
            catch (ApiException ex)
            {
                txtPin.Clear();
                lblThongBao.Text = "⚠ " + ex.ThongBao;
                if (ex.PinTriesRemaining == 0 || ex.Message.Contains("khóa", StringComparison.OrdinalIgnoreCase))
                {
                    FormThongBao.Hien(this, "Thẻ bị khóa – liên hệ chủ trọ để mở khóa", false);
                    DialogResult = DialogResult.Cancel; // đẩy thẻ ra
                }
            }
            finally
            {
                UseWaitCursor = false;
                Enabled = true;
                if (Visible) txtPin.Focus();
            }
        }
    }
}
