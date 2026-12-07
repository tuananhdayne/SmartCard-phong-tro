using MayQuetThe.Api;

namespace MayQuetThe.Forms
{
    /// <summary>
    /// QUÊN PIN – tự đặt lại nhiều lớp (thẻ phải đang cắm trong máy):
    ///   ① chính thẻ thật (chip kiểm chữ ký server)  ② PIN ban đầu lúc nhận thẻ (server chỉ giữ bản băm BCrypt)
    ///   ③ số CCCD  ④ ngày sinh.  Sai 5 lần => khóa tự đặt lại, phải nhờ chủ trọ (mã gửi về app).
    /// Máy không lưu gì: gửi 1 lần lên server rồi xóa ô nhập.
    /// </summary>
    public partial class FormQuenPin : Form
    {
        private readonly string _cardUid;

        public FormQuenPin(string cardUid, string hoTen)
        {
            InitializeComponent();
            _cardUid = cardUid;
            lblTieuDe.Text = "Quên PIN – " + hoTen;
            foreach (var t in new[] { txtPinBanDau, txtPinMoi, txtNhapLai, txtCccd })
                t.KeyPress += (s, e) => { if (!char.IsDigit(e.KeyChar) && !char.IsControl(e.KeyChar)) e.Handled = true; };
        }

        private async void btnOk_Click(object sender, EventArgs e)
        {
            if (txtPinBanDau.Text.Length < 4) { lblLoi.Text = "Nhập PIN ban đầu (PIN nhận lúc cấp thẻ)"; return; }
            if (txtCccd.Text.Trim().Length < 9) { lblLoi.Text = "Nhập số CCCD"; return; }
            if (txtPinMoi.Text.Length < 4) { lblLoi.Text = "PIN mới phải gồm 4-8 chữ số"; return; }
            if (txtPinMoi.Text != txtNhapLai.Text) { lblLoi.Text = "PIN mới nhập lại không khớp"; return; }

            Enabled = false;
            UseWaitCursor = true;
            try
            {
                await Program.Api.QuenPinAsync(_cardUid, txtPinBanDau.Text, txtCccd.Text.Trim(),
                    dtpNgaySinh.Value.ToString("yyyy-MM-dd"), txtPinMoi.Text);
                FormThongBao.Hien(this, "Đã đặt lại PIN trên chip", true);
                DialogResult = DialogResult.OK;
            }
            catch (ApiException ex)
            {
                lblLoi.Text = "⚠ " + ex.ThongBao;
            }
            finally
            {
                foreach (var t in new[] { txtPinBanDau, txtPinMoi, txtNhapLai }) t.Clear();
                UseWaitCursor = false;
                Enabled = true;
            }
        }
    }
}
