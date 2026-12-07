namespace MayQuetThe.Forms
{
    /// <summary>Thông báo nhanh giữa màn hình (xanh = cho phép, đỏ = từ chối), tự tắt sau 2 giây.</summary>
    public partial class FormThongBao : Form
    {
        public FormThongBao(string noiDung, bool ok)
        {
            InitializeComponent();
            lblNoiDung.Text = (ok ? "✔ " : "✘ ") + noiDung;
            BackColor = ok ? Color.FromArgb(46, 158, 91) : Color.FromArgb(214, 69, 69);
        }

        public static void Hien(Form owner, string noiDung, bool ok)
        {
            var f = new FormThongBao(noiDung, ok);
            f.Show(); // không owner: màn kia đóng thì thông báo vẫn hiện hết 2 giây
            f.Location = new Point(owner.Left + (owner.Width - f.Width) / 2, owner.Top + (owner.Height - f.Height) / 2);
        }

        private void tmrDong_Tick(object sender, EventArgs e) => Close();

        private void lblNoiDung_Click(object sender, EventArgs e) => Close();
    }
}
