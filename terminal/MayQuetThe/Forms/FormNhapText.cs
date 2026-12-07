namespace MayQuetThe.Forms
{
    /// <summary>Hộp thoại hỏi 1 giá trị (số tủ, tên đồ mượn, số tiền...).</summary>
    public partial class FormNhapText : Form
    {
        private readonly bool _chiSo;

        public string GiaTri => txtGiaTri.Text.Trim();

        public FormNhapText(string tieuDe, string cauHoi, bool chiSo, bool an = false)
        {
            InitializeComponent();
            txtGiaTri.UseSystemPasswordChar = an; // mã bí mật (mã cửa) hiện dạng ●●●●
            Text = tieuDe;
            lblCauHoi.Text = cauHoi;
            _chiSo = chiSo;
            if (chiSo) txtGiaTri.KeyPress += (s, e) => { if (!char.IsDigit(e.KeyChar) && !char.IsControl(e.KeyChar)) e.Handled = true; };
        }

        /// <summary>Trả về chuỗi đã nhập, null nếu bấm Hủy.</summary>
        public static async Task<string> HoiAsync(Form canh, string tieuDe, string cauHoi, bool chiSo, bool an = false)
        {
            using var f = new FormNhapText(tieuDe, cauHoi, chiSo, an);
            return await CuaSo.MoAsync(f, canh) == DialogResult.OK ? f.GiaTri : null;
        }

        private void FormNhapText_Shown(object sender, EventArgs e) => txtGiaTri.Focus();

        private void btnOk_Click(object sender, EventArgs e)
        {
            if (_chiSo && GiaTri.Length == 0) { txtGiaTri.Focus(); return; }
            DialogResult = DialogResult.OK;
        }
    }
}
