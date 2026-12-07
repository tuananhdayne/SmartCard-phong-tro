namespace MayQuetThe.Forms
{
    /// <summary>
    /// Xác nhận giao dịch tiền 2 lớp: OTP (server cấp, gửi về điện thoại người thuê) + PIN (chip tự kiểm).
    /// Đúng cả 2 thì chip mới cộng/trừ số dư.
    /// Thanh toán khi người thuê TẮT OTP (cài đặt trong app): ẩn ô OTP, chỉ nhập lại PIN.
    /// </summary>
    public partial class FormXacNhan2Lop : Form
    {
        public string Otp => txtOtp.Text.Trim();
        public string Pin => txtPin.Text;

        private readonly bool _canOtp;

        public FormXacNhan2Lop(string giaoDich, bool canOtp = true)
        {
            InitializeComponent();
            _canOtp = canOtp;
            lblGiaoDich.Text = giaoDich;
            if (!canOtp)
            {
                lblOtp.Text = "Người thuê đã TẮT OTP cho thanh toán – chỉ cần nhập lại PIN.";
                txtOtp.Visible = false;
                Text = "Xác nhận bằng PIN";
            }
            txtOtp.KeyPress += ChiNhapSo;
            txtPin.KeyPress += ChiNhapSo;
        }

        private void FormXacNhan2Lop_Shown(object sender, EventArgs e)
        {
            if (_canOtp) txtOtp.Focus();
            else txtPin.Focus();
        }

        private static void ChiNhapSo(object sender, KeyPressEventArgs e)
        {
            if (!char.IsDigit(e.KeyChar) && !char.IsControl(e.KeyChar)) e.Handled = true;
        }

        private void btnOk_Click(object sender, EventArgs e)
        {
            if (_canOtp && Otp.Length != 6) { lblGhiChu.Text = "Mã OTP gồm đúng 6 chữ số"; txtOtp.Focus(); return; }
            if (Pin.Length < 4) { lblGhiChu.Text = "PIN gồm 4-8 chữ số"; txtPin.Focus(); return; }
            DialogResult = DialogResult.OK;
        }
    }
}
