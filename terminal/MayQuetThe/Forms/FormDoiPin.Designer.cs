namespace MayQuetThe.Forms
{
    partial class FormDoiPin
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
            lblPinCu = new Label();
            txtPinCu = new TextBox();
            lblPinMoi = new Label();
            txtPinMoi = new TextBox();
            lblNhapLai = new Label();
            txtNhapLai = new TextBox();
            lblLoi = new Label();
            btnOk = new Button();
            btnHuy = new Button();
            SuspendLayout();
            // 
            // lblPinCu
            // 
            lblPinCu.Font = new Font("Segoe UI", 11F);
            lblPinCu.ForeColor = Color.FromArgb(236, 240, 241);
            lblPinCu.Location = new Point(20, 15);
            lblPinCu.Name = "lblPinCu";
            lblPinCu.Size = new Size(300, 24);
            lblPinCu.TabIndex = 0;
            lblPinCu.Text = "PIN hiện tại:";
            // 
            // txtPinCu
            // 
            txtPinCu.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtPinCu.Location = new Point(20, 42);
            txtPinCu.Name = "txtPinCu";
            txtPinCu.Size = new Size(220, 40);
            txtPinCu.TabIndex = 1;
            txtPinCu.PasswordChar = '●';
            txtPinCu.MaxLength = 8;
            txtPinCu.TextAlign = HorizontalAlignment.Center;
            // 
            // lblPinMoi
            // 
            lblPinMoi.Font = new Font("Segoe UI", 11F);
            lblPinMoi.ForeColor = Color.FromArgb(236, 240, 241);
            lblPinMoi.Location = new Point(20, 92);
            lblPinMoi.Name = "lblPinMoi";
            lblPinMoi.Size = new Size(300, 24);
            lblPinMoi.TabIndex = 2;
            lblPinMoi.Text = "PIN mới (4-8 chữ số):";
            // 
            // txtPinMoi
            // 
            txtPinMoi.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtPinMoi.Location = new Point(20, 119);
            txtPinMoi.Name = "txtPinMoi";
            txtPinMoi.Size = new Size(220, 40);
            txtPinMoi.TabIndex = 3;
            txtPinMoi.PasswordChar = '●';
            txtPinMoi.MaxLength = 8;
            txtPinMoi.TextAlign = HorizontalAlignment.Center;
            // 
            // lblNhapLai
            // 
            lblNhapLai.Font = new Font("Segoe UI", 11F);
            lblNhapLai.ForeColor = Color.FromArgb(236, 240, 241);
            lblNhapLai.Location = new Point(20, 169);
            lblNhapLai.Name = "lblNhapLai";
            lblNhapLai.Size = new Size(300, 24);
            lblNhapLai.TabIndex = 4;
            lblNhapLai.Text = "Nhập lại PIN mới:";
            // 
            // txtNhapLai
            // 
            txtNhapLai.Font = new Font("Consolas", 16F, FontStyle.Bold);
            txtNhapLai.Location = new Point(20, 196);
            txtNhapLai.Name = "txtNhapLai";
            txtNhapLai.Size = new Size(220, 40);
            txtNhapLai.TabIndex = 5;
            txtNhapLai.PasswordChar = '●';
            txtNhapLai.MaxLength = 8;
            txtNhapLai.TextAlign = HorizontalAlignment.Center;
            // 
            // lblLoi
            // 
            lblLoi.Font = new Font("Segoe UI", 10F);
            lblLoi.ForeColor = Color.FromArgb(245, 166, 35);
            lblLoi.Location = new Point(20, 244);
            lblLoi.Name = "lblLoi";
            lblLoi.Size = new Size(380, 24);
            lblLoi.TabIndex = 6;
            lblLoi.Text = "";
            // 
            // btnOk
            // 
            btnOk.BackColor = Color.FromArgb(245, 166, 35);
            btnOk.FlatStyle = FlatStyle.Flat;
            btnOk.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnOk.ForeColor = Color.Black;
            btnOk.Location = new Point(150, 276);
            btnOk.Name = "btnOk";
            btnOk.Size = new Size(120, 42);
            btnOk.TabIndex = 7;
            btnOk.Text = "ĐỔI PIN";
            btnOk.UseVisualStyleBackColor = false;
            btnOk.Click += btnOk_Click;
            // 
            // btnHuy
            // 
            btnHuy.BackColor = Color.FromArgb(38, 54, 74);
            btnHuy.FlatStyle = FlatStyle.Flat;
            btnHuy.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnHuy.ForeColor = Color.White;
            btnHuy.Location = new Point(280, 276);
            btnHuy.Name = "btnHuy";
            btnHuy.Size = new Size(120, 42);
            btnHuy.TabIndex = 8;
            btnHuy.Text = "Hủy";
            btnHuy.UseVisualStyleBackColor = false;
            btnHuy.DialogResult = DialogResult.Cancel;
            // 
            // FormDoiPin
            // 
            AcceptButton = btnOk;
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            CancelButton = btnHuy;
            ClientSize = new Size(420, 335);
            Controls.Add(lblPinCu);
            Controls.Add(txtPinCu);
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
            Name = "FormDoiPin";
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.CenterParent;
            Text = "Đổi PIN";
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblPinCu;
        private TextBox txtPinCu;
        private Label lblPinMoi;
        private TextBox txtPinMoi;
        private Label lblNhapLai;
        private TextBox txtNhapLai;
        private Label lblLoi;
        private Button btnOk;
        private Button btnHuy;
    }
}
