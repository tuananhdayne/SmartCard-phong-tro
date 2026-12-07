namespace MayQuetThe.Forms
{
    partial class FormChucNang
    {
        private System.ComponentModel.IContainer components = null;

        protected override void Dispose(bool disposing)
        {
            if (disposing && (components != null))
            {
                components.Dispose();
            }
            base.Dispose(disposing);
        }

        #region Windows Form Designer generated code

        private void InitializeComponent()
        {
            components = new System.ComponentModel.Container();
            lblTieuDe = new Label();
            lblMoTa = new Label();
            pnlThongTin = new Panel();
            picAnh = new PictureBox();
            lblHoTen = new Label();
            lblChiTiet = new Label();
            lblSoDu = new Label();
            btnMoCong = new Button();
            btnTuBuuKien = new Button();
            btnMuonDo = new Button();
            btnTraDo = new Button();
            btnDoiPin = new Button();
            btnThanhToan = new Button();
            btnRutThe = new Button();
            txtNhatKy = new TextBox();
            tmrRanh = new System.Windows.Forms.Timer(components);
            pnlThongTin.SuspendLayout();
            ((System.ComponentModel.ISupportInitialize)picAnh).BeginInit();
            SuspendLayout();
            // 
            // lblTieuDe
            // 
            lblTieuDe.AutoSize = true;
            lblTieuDe.Font = new Font("Segoe UI", 20F, FontStyle.Bold);
            lblTieuDe.ForeColor = Color.FromArgb(245, 166, 35);
            lblTieuDe.Location = new Point(20, 15);
            lblTieuDe.Name = "lblTieuDe";
            lblTieuDe.Size = new Size(320, 46);
            lblTieuDe.TabIndex = 0;
            lblTieuDe.Text = "③ CHỌN CHỨC NĂNG";
            // 
            // lblMoTa
            // 
            lblMoTa.AutoSize = true;
            lblMoTa.ForeColor = Color.FromArgb(159, 176, 194);
            lblMoTa.Location = new Point(24, 65);
            lblMoTa.Name = "lblMoTa";
            lblMoTa.Size = new Size(700, 20);
            lblMoTa.TabIndex = 1;
            lblMoTa.Text = "Mỗi chức năng là 1 giao dịch với chip: chip kiểm PIN và ký xác nhận bằng khóa RSA riêng của thẻ";
            // 
            // pnlThongTin
            // 
            pnlThongTin.BackColor = Color.FromArgb(38, 54, 74);
            pnlThongTin.Controls.Add(picAnh);
            pnlThongTin.Controls.Add(lblHoTen);
            pnlThongTin.Controls.Add(lblChiTiet);
            pnlThongTin.Controls.Add(lblSoDu);
            pnlThongTin.Location = new Point(24, 100);
            pnlThongTin.Name = "pnlThongTin";
            pnlThongTin.Size = new Size(340, 275);
            pnlThongTin.TabIndex = 2;
            // 
            // picAnh
            // 
            picAnh.BackColor = Color.FromArgb(21, 32, 44);
            picAnh.BorderStyle = BorderStyle.FixedSingle;
            picAnh.Location = new Point(12, 12);
            picAnh.Name = "picAnh";
            picAnh.Size = new Size(120, 150);
            picAnh.SizeMode = PictureBoxSizeMode.Zoom;
            picAnh.TabIndex = 0;
            picAnh.TabStop = false;
            // 
            // lblHoTen
            // 
            lblHoTen.Font = new Font("Segoe UI", 13F, FontStyle.Bold);
            lblHoTen.ForeColor = Color.FromArgb(236, 240, 241);
            lblHoTen.Location = new Point(140, 12);
            lblHoTen.Name = "lblHoTen";
            lblHoTen.Size = new Size(190, 56);
            lblHoTen.TabIndex = 1;
            lblHoTen.Text = "Họ tên";
            // 
            // lblChiTiet
            // 
            lblChiTiet.Font = new Font("Segoe UI", 8.5F);
            lblChiTiet.ForeColor = Color.FromArgb(236, 240, 241);
            lblChiTiet.Location = new Point(140, 68);
            lblChiTiet.Name = "lblChiTiet";
            lblChiTiet.Size = new Size(190, 150);
            lblChiTiet.TabIndex = 2;
            lblChiTiet.Text = "Ngày sinh / Ngày ĐK / Hạn / Phòng";
            // 
            // lblSoDu
            // 
            lblSoDu.Font = new Font("Segoe UI", 15F, FontStyle.Bold);
            lblSoDu.ForeColor = Color.FromArgb(245, 166, 35);
            lblSoDu.Location = new Point(12, 220);
            lblSoDu.Name = "lblSoDu";
            lblSoDu.Size = new Size(318, 40);
            lblSoDu.TabIndex = 3;
            lblSoDu.Text = "Số dư trên thẻ: 0đ";
            // 
            // btnMoCong
            // 
            btnMoCong.BackColor = Color.FromArgb(46, 158, 91);
            btnMoCong.FlatStyle = FlatStyle.Flat;
            btnMoCong.Font = new Font("Segoe UI Emoji", 11F, FontStyle.Bold);
            btnMoCong.ForeColor = Color.White;
            btnMoCong.Location = new Point(380, 100);
            btnMoCong.Name = "btnMoCong";
            btnMoCong.Size = new Size(320, 85);
            btnMoCong.TabIndex = 10;
            btnMoCong.Text = "🚪 MỞ CỔNG";
            btnMoCong.UseVisualStyleBackColor = false;
            btnMoCong.Click += btnMoCong_Click;
            // 
            // btnTuBuuKien
            // 
            btnTuBuuKien.BackColor = Color.FromArgb(59, 125, 216);
            btnTuBuuKien.FlatStyle = FlatStyle.Flat;
            btnTuBuuKien.Font = new Font("Segoe UI Emoji", 11F, FontStyle.Bold);
            btnTuBuuKien.ForeColor = Color.White;
            btnTuBuuKien.Location = new Point(710, 100);
            btnTuBuuKien.Name = "btnTuBuuKien";
            btnTuBuuKien.Size = new Size(155, 85);
            btnTuBuuKien.TabIndex = 12;
            btnTuBuuKien.Text = "📦 MỞ TỦ BƯU KIỆN";
            btnTuBuuKien.UseVisualStyleBackColor = false;
            btnTuBuuKien.Click += btnTuBuuKien_Click;
            // 
            // btnMuonDo
            // 
            btnMuonDo.BackColor = Color.FromArgb(123, 91, 214);
            btnMuonDo.FlatStyle = FlatStyle.Flat;
            btnMuonDo.Font = new Font("Segoe UI Emoji", 11F, FontStyle.Bold);
            btnMuonDo.ForeColor = Color.White;
            btnMuonDo.Location = new Point(380, 195);
            btnMuonDo.Name = "btnMuonDo";
            btnMuonDo.Size = new Size(155, 85);
            btnMuonDo.TabIndex = 13;
            btnMuonDo.Text = "🔧 MƯỢN ĐỒ";
            btnMuonDo.UseVisualStyleBackColor = false;
            btnMuonDo.Click += btnMuonDo_Click;
            // 
            // btnTraDo
            // 
            btnTraDo.BackColor = Color.FromArgb(123, 91, 214);
            btnTraDo.FlatStyle = FlatStyle.Flat;
            btnTraDo.Font = new Font("Segoe UI Emoji", 11F, FontStyle.Bold);
            btnTraDo.ForeColor = Color.White;
            btnTraDo.Location = new Point(545, 195);
            btnTraDo.Name = "btnTraDo";
            btnTraDo.Size = new Size(155, 85);
            btnTraDo.TabIndex = 14;
            btnTraDo.Text = "↩ TRẢ ĐỒ";
            btnTraDo.UseVisualStyleBackColor = false;
            btnTraDo.Click += btnTraDo_Click;
            // 
            // btnDoiPin
            // 
            btnDoiPin.BackColor = Color.FromArgb(38, 54, 74);
            btnDoiPin.FlatStyle = FlatStyle.Flat;
            btnDoiPin.Font = new Font("Segoe UI Emoji", 11F, FontStyle.Bold);
            btnDoiPin.ForeColor = Color.White;
            btnDoiPin.Location = new Point(710, 195);
            btnDoiPin.Name = "btnDoiPin";
            btnDoiPin.Size = new Size(155, 85);
            btnDoiPin.TabIndex = 15;
            btnDoiPin.Text = "🔑 ĐỔI PIN";
            btnDoiPin.UseVisualStyleBackColor = false;
            btnDoiPin.Click += btnDoiPin_Click;
            // 
            // btnThanhToan
            // 
            btnThanhToan.BackColor = Color.FromArgb(245, 166, 35);
            btnThanhToan.FlatStyle = FlatStyle.Flat;
            btnThanhToan.Font = new Font("Segoe UI Emoji", 11F, FontStyle.Bold);
            btnThanhToan.ForeColor = Color.Black;
            btnThanhToan.Location = new Point(380, 290);
            btnThanhToan.Name = "btnThanhToan";
            btnThanhToan.Size = new Size(320, 85);
            btnThanhToan.TabIndex = 17;
            btnThanhToan.Text = "💳 TRẢ ĐIỆN NƯỚC";
            btnThanhToan.UseVisualStyleBackColor = false;
            btnThanhToan.Click += btnThanhToan_Click;
            // 
            // btnRutThe
            // 
            btnRutThe.BackColor = Color.FromArgb(214, 69, 69);
            btnRutThe.FlatStyle = FlatStyle.Flat;
            btnRutThe.Font = new Font("Segoe UI Emoji", 11F, FontStyle.Bold);
            btnRutThe.ForeColor = Color.White;
            btnRutThe.Location = new Point(710, 290);
            btnRutThe.Name = "btnRutThe";
            btnRutThe.Size = new Size(155, 85);
            btnRutThe.TabIndex = 18;
            btnRutThe.Text = "⏏ RÚT THẺ";
            btnRutThe.UseVisualStyleBackColor = false;
            btnRutThe.Click += btnRutThe_Click;
            // 
            // txtNhatKy
            // 
            txtNhatKy.Anchor = AnchorStyles.Top | AnchorStyles.Bottom | AnchorStyles.Left | AnchorStyles.Right;
            txtNhatKy.BackColor = Color.FromArgb(21, 32, 44);
            txtNhatKy.BorderStyle = BorderStyle.None;
            txtNhatKy.Font = new Font("Segoe UI", 10F);
            txtNhatKy.ForeColor = Color.FromArgb(236, 240, 241);
            txtNhatKy.Location = new Point(24, 390);
            txtNhatKy.Multiline = true;
            txtNhatKy.Name = "txtNhatKy";
            txtNhatKy.ReadOnly = true;
            txtNhatKy.ScrollBars = ScrollBars.Vertical;
            txtNhatKy.Size = new Size(830, 185);
            txtNhatKy.TabIndex = 30;
            txtNhatKy.TabStop = false;
            // 
            // tmrRanh
            // 
            tmrRanh.Interval = 5000;
            tmrRanh.Tick += tmrRanh_Tick;
            // 
            // FormChucNang
            // 
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            ClientSize = new Size(880, 590);
            Controls.Add(lblTieuDe);
            Controls.Add(lblMoTa);
            Controls.Add(pnlThongTin);
            Controls.Add(btnMoCong);
            Controls.Add(btnTuBuuKien);
            Controls.Add(btnMuonDo);
            Controls.Add(btnTraDo);
            Controls.Add(btnDoiPin);
            Controls.Add(btnThanhToan);
            Controls.Add(btnRutThe);
            Controls.Add(txtNhatKy);
            Font = new Font("Segoe UI", 9F);
            KeyPreview = true;
            MinimumSize = new Size(898, 637);
            Name = "FormChucNang";
            StartPosition = FormStartPosition.CenterParent;
            Text = "Chức năng thẻ";
            FormClosing += FormChucNang_FormClosing;
            Load += FormChucNang_Load;
            pnlThongTin.ResumeLayout(false);
            ((System.ComponentModel.ISupportInitialize)picAnh).EndInit();
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblTieuDe;
        private Label lblMoTa;
        private Panel pnlThongTin;
        private PictureBox picAnh;
        private Label lblHoTen;
        private Label lblChiTiet;
        private Label lblSoDu;
        private Button btnMoCong;
        private Button btnTuBuuKien;
        private Button btnMuonDo;
        private Button btnTraDo;
        private Button btnDoiPin;
        private Button btnThanhToan;
        private Button btnRutThe;
        private TextBox txtNhatKy;
        private System.Windows.Forms.Timer tmrRanh;
    }
}
