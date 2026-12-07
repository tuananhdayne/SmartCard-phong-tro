namespace MayQuetThe.Forms
{
    partial class FormQuenPin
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
            lblTieuDe = new Label();
            lblPinBanDau = new Label();
            txtPinBanDau = new TextBox();
            lblCccd = new Label();
            txtCccd = new TextBox();
            lblNgaySinh = new Label();
            dtpNgaySinh = new DateTimePicker();
            lblPinMoi = new Label();
            txtPinMoi = new TextBox();
            lblNhapLai = new Label();
            txtNhapLai = new TextBox();
            lblLoi = new Label();
            btnOk = new Button();
            btnHuy = new Button();
            SuspendLayout();
            // 
            // lblTieuDe
            // 
            lblTieuDe.Font = new Font("Segoe UI", 13F, FontStyle.Bold);
            lblTieuDe.ForeColor = Color.FromArgb(245, 166, 35);
            lblTieuDe.Location = new Point(20, 15);
            lblTieuDe.Name = "lblTieuDe";
            lblTieuDe.Size = new Size(380, 32);
            lblTieuDe.TabIndex = 0;
            lblTieuDe.Text = "Quên PIN";
            // 
            // lblPinBanDau
            // 
            lblPinBanDau.Font = new Font("Segoe UI", 11F);
            lblPinBanDau.ForeColor = Color.FromArgb(236, 240, 241);
            lblPinBanDau.Location = new Point(20, 60);
            lblPinBanDau.Name = "lblPinBanDau";
            lblPinBanDau.Size = new Size(380, 24);
            lblPinBanDau.TabIndex = 1;
            lblPinBanDau.Text = "PIN ban đầu (lúc nhận thẻ):";
            // 
            // txtPinBanDau
            // 
            txtPinBanDau.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtPinBanDau.Location = new Point(20, 87);
            txtPinBanDau.Name = "txtPinBanDau";
            txtPinBanDau.Size = new Size(260, 40);
            txtPinBanDau.TabIndex = 2;
            txtPinBanDau.PasswordChar = '●';
            txtPinBanDau.MaxLength = 8;
            txtPinBanDau.TextAlign = HorizontalAlignment.Center;
            // 
            // lblCccd
            // 
            lblCccd.Font = new Font("Segoe UI", 11F);
            lblCccd.ForeColor = Color.FromArgb(236, 240, 241);
            lblCccd.Location = new Point(20, 137);
            lblCccd.Name = "lblCccd";
            lblCccd.Size = new Size(380, 24);
            lblCccd.TabIndex = 3;
            lblCccd.Text = "Số CCCD:";
            // 
            // txtCccd
            // 
            txtCccd.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtCccd.Location = new Point(20, 164);
            txtCccd.Name = "txtCccd";
            txtCccd.Size = new Size(260, 40);
            txtCccd.TabIndex = 4;
            txtCccd.MaxLength = 12;
            txtCccd.TextAlign = HorizontalAlignment.Center;
            // 
            // lblNgaySinh
            // 
            lblNgaySinh.Font = new Font("Segoe UI", 11F);
            lblNgaySinh.ForeColor = Color.FromArgb(236, 240, 241);
            lblNgaySinh.Location = new Point(20, 214);
            lblNgaySinh.Name = "lblNgaySinh";
            lblNgaySinh.Size = new Size(380, 24);
            lblNgaySinh.TabIndex = 5;
            lblNgaySinh.Text = "Ngày sinh:";
            // 
            // dtpNgaySinh
            // 
            dtpNgaySinh.CustomFormat = "dd/MM/yyyy";
            dtpNgaySinh.Font = new Font("Segoe UI", 14F);
            dtpNgaySinh.Format = DateTimePickerFormat.Custom;
            dtpNgaySinh.Location = new Point(20, 241);
            dtpNgaySinh.Name = "dtpNgaySinh";
            dtpNgaySinh.Size = new Size(260, 39);
            dtpNgaySinh.TabIndex = 6;
            dtpNgaySinh.Value = new DateTime(2000, 1, 1, 0, 0, 0, 0);
            // 
            // lblPinMoi
            // 
            lblPinMoi.Font = new Font("Segoe UI", 11F);
            lblPinMoi.ForeColor = Color.FromArgb(236, 240, 241);
            lblPinMoi.Location = new Point(20, 291);
            lblPinMoi.Name = "lblPinMoi";
            lblPinMoi.Size = new Size(380, 24);
            lblPinMoi.TabIndex = 7;
            lblPinMoi.Text = "PIN mới (4-8 chữ số):";
            // 
            // txtPinMoi
            // 
            txtPinMoi.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtPinMoi.Location = new Point(20, 318);
            txtPinMoi.Name = "txtPinMoi";
            txtPinMoi.Size = new Size(260, 40);
            txtPinMoi.TabIndex = 8;
            txtPinMoi.PasswordChar = '●';
            txtPinMoi.MaxLength = 8;
            txtPinMoi.TextAlign = HorizontalAlignment.Center;
            // 
            // lblNhapLai
            // 
            lblNhapLai.Font = new Font("Segoe UI", 11F);
            lblNhapLai.ForeColor = Color.FromArgb(236, 240, 241);
            lblNhapLai.Location = new Point(20, 368);
            lblNhapLai.Name = "lblNhapLai";
            lblNhapLai.Size = new Size(380, 24);
            lblNhapLai.TabIndex = 9;
            lblNhapLai.Text = "Nhập lại PIN mới:";
            // 
            // txtNhapLai
            // 
            txtNhapLai.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtNhapLai.Location = new Point(20, 395);
            txtNhapLai.Name = "txtNhapLai";
            txtNhapLai.Size = new Size(260, 40);
            txtNhapLai.TabIndex = 10;
            txtNhapLai.PasswordChar = '●';
            txtNhapLai.MaxLength = 8;
            txtNhapLai.TextAlign = HorizontalAlignment.Center;
            // 
            // lblLoi
            // 
            lblLoi.Font = new Font("Segoe UI", 10F);
            lblLoi.ForeColor = Color.FromArgb(245, 166, 35);
            lblLoi.Location = new Point(20, 445);
            lblLoi.Name = "lblLoi";
            lblLoi.Size = new Size(380, 44);
            lblLoi.TabIndex = 20;
            lblLoi.Text = "Sai 5 lần sẽ khóa chức năng này – khi đó nhờ chủ trọ đặt lại PIN.";
            // 
            // btnOk
            // 
            btnOk.BackColor = Color.FromArgb(245, 166, 35);
            btnOk.FlatStyle = FlatStyle.Flat;
            btnOk.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnOk.ForeColor = Color.Black;
            btnOk.Location = new Point(150, 497);
            btnOk.Name = "btnOk";
            btnOk.Size = new Size(120, 42);
            btnOk.TabIndex = 21;
            btnOk.Text = "ĐẶT LẠI";
            btnOk.UseVisualStyleBackColor = false;
            btnOk.Click += btnOk_Click;
            // 
            // btnHuy
            // 
            btnHuy.BackColor = Color.FromArgb(38, 54, 74);
            btnHuy.DialogResult = DialogResult.Cancel;
            btnHuy.FlatStyle = FlatStyle.Flat;
            btnHuy.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnHuy.ForeColor = Color.White;
            btnHuy.Location = new Point(280, 497);
            btnHuy.Name = "btnHuy";
            btnHuy.Size = new Size(120, 42);
            btnHuy.TabIndex = 22;
            btnHuy.Text = "Hủy";
            btnHuy.UseVisualStyleBackColor = false;
            // 
            // FormQuenPin
            // 
            AcceptButton = btnOk;
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            CancelButton = btnHuy;
            ClientSize = new Size(420, 555);
            Controls.Add(lblTieuDe);
            Controls.Add(lblPinBanDau);
            Controls.Add(txtPinBanDau);
            Controls.Add(lblCccd);
            Controls.Add(txtCccd);
            Controls.Add(lblNgaySinh);
            Controls.Add(dtpNgaySinh);
            Controls.Add(lblPinMoi);
            Controls.Add(txtPinMoi);
            Controls.Add(lblNhapLai);
            Controls.Add(txtNhapLai);
            Controls.Add(lblLoi);
            Controls.Add(btnOk);
            Controls.Add(btnHuy);
            Font = new Font("Segoe UI", 9F);
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            MinimizeBox = false;
            Name = "FormQuenPin";
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.CenterParent;
            Text = "Quên PIN";
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblTieuDe;
        private Label lblPinBanDau;
        private TextBox txtPinBanDau;
        private Label lblCccd;
        private TextBox txtCccd;
        private Label lblNgaySinh;
        private DateTimePicker dtpNgaySinh;
        private Label lblPinMoi;
        private TextBox txtPinMoi;
        private Label lblNhapLai;
        private TextBox txtNhapLai;
        private Label lblLoi;
        private Button btnOk;
        private Button btnHuy;
    }
}
