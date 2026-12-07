namespace MayQuetThe.Forms
{
    partial class FormXacNhan2Lop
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
            lblGiaoDich = new Label();
            lblOtp = new Label();
            txtOtp = new TextBox();
            lblPin = new Label();
            txtPin = new TextBox();
            lblGhiChu = new Label();
            btnOk = new Button();
            btnHuy = new Button();
            SuspendLayout();
            // 
            // lblGiaoDich
            // 
            lblGiaoDich.Font = new Font("Segoe UI", 15F, FontStyle.Bold);
            lblGiaoDich.ForeColor = Color.FromArgb(236, 240, 241);
            lblGiaoDich.Location = new Point(20, 15);
            lblGiaoDich.Name = "lblGiaoDich";
            lblGiaoDich.Size = new Size(440, 34);
            lblGiaoDich.TabIndex = 0;
            lblGiaoDich.Text = "GIAO DỊCH";
            // 
            // lblOtp
            // 
            lblOtp.Font = new Font("Segoe UI", 10F);
            lblOtp.ForeColor = Color.FromArgb(236, 240, 241);
            lblOtp.Location = new Point(20, 55);
            lblOtp.Name = "lblOtp";
            lblOtp.Size = new Size(440, 44);
            lblOtp.TabIndex = 1;
            lblOtp.Text = "Lớp 2 – Mã xác nhận (OTP 6 số) server gửi về điện thoại người thuê:";
            // 
            // txtOtp
            // 
            txtOtp.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtOtp.Location = new Point(20, 100);
            txtOtp.Name = "txtOtp";
            txtOtp.Size = new Size(200, 40);
            txtOtp.TabIndex = 2;
            txtOtp.MaxLength = 6;
            txtOtp.TextAlign = HorizontalAlignment.Center;
            // 
            // lblPin
            // 
            lblPin.Font = new Font("Segoe UI", 10F);
            lblPin.ForeColor = Color.FromArgb(236, 240, 241);
            lblPin.Location = new Point(20, 150);
            lblPin.Name = "lblPin";
            lblPin.Size = new Size(440, 24);
            lblPin.TabIndex = 3;
            lblPin.Text = "Lớp 1 – Nhập lại PIN thẻ (chip tự kiểm):";
            // 
            // txtPin
            // 
            txtPin.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtPin.Location = new Point(20, 176);
            txtPin.Name = "txtPin";
            txtPin.Size = new Size(200, 40);
            txtPin.TabIndex = 4;
            txtPin.PasswordChar = '●';
            txtPin.MaxLength = 8;
            txtPin.TextAlign = HorizontalAlignment.Center;
            // 
            // lblGhiChu
            // 
            lblGhiChu.Font = new Font("Segoe UI", 9F);
            lblGhiChu.ForeColor = Color.FromArgb(159, 176, 194);
            lblGhiChu.Location = new Point(20, 224);
            lblGhiChu.Name = "lblGhiChu";
            lblGhiChu.Size = new Size(440, 24);
            lblGhiChu.TabIndex = 5;
            lblGhiChu.Text = "Sai PIN: chip trừ lượt (5 lần khóa thẻ). Sai OTP: server từ chối.";
            // 
            // btnOk
            // 
            btnOk.BackColor = Color.FromArgb(245, 166, 35);
            btnOk.FlatStyle = FlatStyle.Flat;
            btnOk.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnOk.ForeColor = Color.Black;
            btnOk.Location = new Point(210, 258);
            btnOk.Name = "btnOk";
            btnOk.Size = new Size(120, 42);
            btnOk.TabIndex = 6;
            btnOk.Text = "XÁC NHẬN";
            btnOk.UseVisualStyleBackColor = false;
            btnOk.Click += btnOk_Click;
            // 
            // btnHuy
            // 
            btnHuy.BackColor = Color.FromArgb(38, 54, 74);
            btnHuy.FlatStyle = FlatStyle.Flat;
            btnHuy.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnHuy.ForeColor = Color.White;
            btnHuy.Location = new Point(340, 258);
            btnHuy.Name = "btnHuy";
            btnHuy.Size = new Size(120, 42);
            btnHuy.TabIndex = 7;
            btnHuy.Text = "Hủy";
            btnHuy.UseVisualStyleBackColor = false;
            btnHuy.DialogResult = DialogResult.Cancel;
            // 
            // FormXacNhan2Lop
            // 
            AcceptButton = btnOk;
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            CancelButton = btnHuy;
            ClientSize = new Size(480, 315);
            Controls.Add(lblGiaoDich);
            Controls.Add(lblOtp);
            Controls.Add(txtOtp);
            Controls.Add(lblPin);
            Controls.Add(txtPin);
            Controls.Add(lblGhiChu);
            Controls.Add(btnOk);
            Controls.Add(btnHuy);
            Font = new Font("Segoe UI", 9F);
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            MinimizeBox = false;
            Name = "FormXacNhan2Lop";
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.CenterParent;
            Text = "Xác nhận 2 lớp";
            Shown += FormXacNhan2Lop_Shown;
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblGiaoDich;
        private Label lblOtp;
        private TextBox txtOtp;
        private Label lblPin;
        private TextBox txtPin;
        private Label lblGhiChu;
        private Button btnOk;
        private Button btnHuy;
    }
}
