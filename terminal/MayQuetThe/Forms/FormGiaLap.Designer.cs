namespace MayQuetThe.Forms
{
    partial class FormGiaLap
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
            lblCongTieuDe = new Label();
            pnlCong = new Panel();
            lblCong = new Label();
            lblTuTieuDe = new Label();
            btnTaiTu = new Button();
            flpTu = new FlowLayoutPanel();
            lblKhoTieuDe = new Label();
            pnlKho = new Panel();
            lblKho = new Label();
            lstKho = new ListBox();
            tmrHieuUng = new System.Windows.Forms.Timer(components);
            SuspendLayout();
            //
            // lblCongTieuDe
            //
            lblCongTieuDe.AutoSize = true;
            lblCongTieuDe.Font = new Font("Segoe UI", 13F, FontStyle.Bold);
            lblCongTieuDe.ForeColor = Color.FromArgb(245, 166, 35);
            lblCongTieuDe.Location = new Point(16, 10);
            lblCongTieuDe.Name = "lblCongTieuDe";
            lblCongTieuDe.Size = new Size(140, 30);
            lblCongTieuDe.TabIndex = 0;
            lblCongTieuDe.Text = "🚪 CỔNG KHU TRỌ";
            //
            // pnlCong
            //
            pnlCong.BackColor = Color.FromArgb(20, 28, 38);
            pnlCong.Location = new Point(16, 44);
            pnlCong.Name = "pnlCong";
            pnlCong.Size = new Size(460, 170);
            pnlCong.TabIndex = 1;
            pnlCong.Paint += pnlCong_Paint;
            //
            // lblCong
            //
            lblCong.Font = new Font("Segoe UI", 12F, FontStyle.Bold);
            lblCong.ForeColor = Color.FromArgb(214, 69, 69);
            lblCong.Location = new Point(16, 218);
            lblCong.Name = "lblCong";
            lblCong.Size = new Size(460, 28);
            lblCong.TabIndex = 2;
            lblCong.Text = "● CỔNG ĐANG ĐÓNG";
            lblCong.TextAlign = ContentAlignment.MiddleCenter;
            //
            // lblTuTieuDe
            //
            lblTuTieuDe.AutoSize = true;
            lblTuTieuDe.Font = new Font("Segoe UI", 13F, FontStyle.Bold);
            lblTuTieuDe.ForeColor = Color.FromArgb(245, 166, 35);
            lblTuTieuDe.Location = new Point(16, 258);
            lblTuTieuDe.Name = "lblTuTieuDe";
            lblTuTieuDe.Size = new Size(190, 30);
            lblTuTieuDe.TabIndex = 3;
            lblTuTieuDe.Text = "📦 TỦ BƯU KIỆN";
            //
            // btnTaiTu
            //
            btnTaiTu.BackColor = Color.FromArgb(38, 54, 74);
            btnTaiTu.FlatStyle = FlatStyle.Flat;
            btnTaiTu.ForeColor = Color.White;
            btnTaiTu.Location = new Point(356, 256);
            btnTaiTu.Name = "btnTaiTu";
            btnTaiTu.Size = new Size(120, 32);
            btnTaiTu.TabIndex = 4;
            btnTaiTu.Text = "Tải lại sơ đồ tủ";
            btnTaiTu.UseVisualStyleBackColor = false;
            btnTaiTu.Click += btnTaiTu_Click;
            //
            // flpTu
            //
            flpTu.AutoScroll = true;
            flpTu.BackColor = Color.FromArgb(20, 28, 38);
            flpTu.Location = new Point(16, 294);
            flpTu.Name = "flpTu";
            flpTu.Padding = new Padding(6);
            flpTu.Size = new Size(460, 200);
            flpTu.TabIndex = 5;
            //
            // lblKhoTieuDe
            //
            lblKhoTieuDe.AutoSize = true;
            lblKhoTieuDe.Font = new Font("Segoe UI", 13F, FontStyle.Bold);
            lblKhoTieuDe.ForeColor = Color.FromArgb(245, 166, 35);
            lblKhoTieuDe.Location = new Point(496, 10);
            lblKhoTieuDe.Name = "lblKhoTieuDe";
            lblKhoTieuDe.Size = new Size(220, 30);
            lblKhoTieuDe.TabIndex = 6;
            lblKhoTieuDe.Text = "🔧 KHO ĐỒ DÙNG CHUNG";
            //
            // pnlKho
            //
            pnlKho.BackColor = Color.FromArgb(70, 50, 40);
            pnlKho.Location = new Point(496, 44);
            pnlKho.Name = "pnlKho";
            pnlKho.Size = new Size(300, 120);
            pnlKho.TabIndex = 7;
            pnlKho.Paint += pnlKho_Paint;
            //
            // lblKho
            //
            lblKho.Font = new Font("Segoe UI", 12F, FontStyle.Bold);
            lblKho.ForeColor = Color.FromArgb(214, 69, 69);
            lblKho.Location = new Point(496, 168);
            lblKho.Name = "lblKho";
            lblKho.Size = new Size(300, 28);
            lblKho.TabIndex = 8;
            lblKho.Text = "● KHO ĐANG KHÓA";
            lblKho.TextAlign = ContentAlignment.MiddleCenter;
            //
            // lstKho
            //
            lstKho.BackColor = Color.FromArgb(20, 28, 38);
            lstKho.BorderStyle = BorderStyle.None;
            lstKho.Font = new Font("Segoe UI", 10F);
            lstKho.ForeColor = Color.FromArgb(236, 240, 241);
            lstKho.HorizontalScrollbar = true;
            lstKho.IntegralHeight = false;
            lstKho.Location = new Point(496, 204);
            lstKho.Name = "lstKho";
            lstKho.Size = new Size(300, 290);
            lstKho.TabIndex = 9;
            //
            // tmrHieuUng
            //
            tmrHieuUng.Interval = 30;
            tmrHieuUng.Tick += tmrHieuUng_Tick;
            //
            // FormGiaLap
            //
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            ClientSize = new Size(812, 510);
            Controls.Add(lblCongTieuDe);
            Controls.Add(pnlCong);
            Controls.Add(lblCong);
            Controls.Add(lblTuTieuDe);
            Controls.Add(btnTaiTu);
            Controls.Add(flpTu);
            Controls.Add(lblKhoTieuDe);
            Controls.Add(pnlKho);
            Controls.Add(lblKho);
            Controls.Add(lstKho);
            Font = new Font("Segoe UI", 9F);
            FormBorderStyle = FormBorderStyle.FixedSingle;
            MaximizeBox = false;
            Name = "FormGiaLap";
            StartPosition = FormStartPosition.Manual;
            Text = "GIẢ LẬP: CỔNG · TỦ BƯU KIỆN · KHO ĐỒ";
            FormClosing += FormGiaLap_FormClosing;
            Load += FormGiaLap_Load;
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblCongTieuDe;
        private Panel pnlCong;
        private Label lblCong;
        private Label lblTuTieuDe;
        private Button btnTaiTu;
        private FlowLayoutPanel flpTu;
        private Label lblKhoTieuDe;
        private Panel pnlKho;
        private Label lblKho;
        private ListBox lstKho;
        private System.Windows.Forms.Timer tmrHieuUng;
    }
}
