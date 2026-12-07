namespace MayQuetThe.Forms
{
    partial class FormNhapPin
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
            lblMoTa = new Label();
            lblHoTen = new Label();
            lblPhong = new Label();
            txtPin = new TextBox();
            btnSo1 = new Button();
            btnSo2 = new Button();
            btnSo3 = new Button();
            btnSo4 = new Button();
            btnSo5 = new Button();
            btnSo6 = new Button();
            btnSo7 = new Button();
            btnSo8 = new Button();
            btnSo9 = new Button();
            btnXoa = new Button();
            btnSo0 = new Button();
            btnOk = new Button();
            lblThongBao = new Label();
            btnRutThe = new Button();
            btnQuenPin = new Button();
            SuspendLayout();
            // 
            // lblTieuDe
            // 
            lblTieuDe.AutoSize = true;
            lblTieuDe.Font = new Font("Segoe UI", 20F, FontStyle.Bold);
            lblTieuDe.ForeColor = Color.FromArgb(245, 166, 35);
            lblTieuDe.Location = new Point(20, 15);
            lblTieuDe.Name = "lblTieuDe";
            lblTieuDe.Size = new Size(240, 46);
            lblTieuDe.TabIndex = 0;
            lblTieuDe.Text = "② NHẬP MÃ PIN";
            // 
            // lblMoTa
            // 
            lblMoTa.AutoSize = true;
            lblMoTa.ForeColor = Color.FromArgb(159, 176, 194);
            lblMoTa.Location = new Point(24, 65);
            lblMoTa.Name = "lblMoTa";
            lblMoTa.Size = new Size(560, 20);
            lblMoTa.TabIndex = 1;
            lblMoTa.Text = "PIN được kiểm TRÊN CHIP – nhập sai 5 lần thẻ bị khóa, chỉ chủ trọ mở khóa được";
            // 
            // lblHoTen
            // 
            lblHoTen.Font = new Font("Segoe UI", 18F, FontStyle.Bold);
            lblHoTen.ForeColor = Color.FromArgb(236, 240, 241);
            lblHoTen.Location = new Point(24, 100);
            lblHoTen.Name = "lblHoTen";
            lblHoTen.Size = new Size(830, 40);
            lblHoTen.TabIndex = 2;
            lblHoTen.Text = "Họ tên chủ thẻ";
            lblHoTen.TextAlign = ContentAlignment.MiddleCenter;
            // 
            // lblPhong
            // 
            lblPhong.Font = new Font("Segoe UI", 12F);
            lblPhong.ForeColor = Color.FromArgb(159, 176, 194);
            lblPhong.Location = new Point(24, 140);
            lblPhong.Name = "lblPhong";
            lblPhong.Size = new Size(830, 30);
            lblPhong.TabIndex = 3;
            lblPhong.Text = "Phòng";
            lblPhong.TextAlign = ContentAlignment.MiddleCenter;
            // 
            // txtPin
            // 
            txtPin.Font = new Font("Consolas", 26F, FontStyle.Bold);
            txtPin.Location = new Point(290, 185);
            txtPin.MaxLength = 8;
            txtPin.Name = "txtPin";
            txtPin.PasswordChar = '●';
            txtPin.Size = new Size(275, 58);
            txtPin.TabIndex = 4;
            txtPin.TextAlign = HorizontalAlignment.Center;
            txtPin.KeyPress += txtPin_KeyPress;
            // 
            // btnSo1
            // 
            btnSo1.BackColor = Color.FromArgb(38, 54, 74);
            btnSo1.FlatStyle = FlatStyle.Flat;
            btnSo1.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo1.ForeColor = Color.White;
            btnSo1.Location = new Point(290, 250);
            btnSo1.Name = "btnSo1";
            btnSo1.Size = new Size(85, 54);
            btnSo1.TabIndex = 10;
            btnSo1.Text = "1";
            btnSo1.UseVisualStyleBackColor = false;
            btnSo1.Click += btnSo_Click;
            // 
            // btnSo2
            // 
            btnSo2.BackColor = Color.FromArgb(38, 54, 74);
            btnSo2.FlatStyle = FlatStyle.Flat;
            btnSo2.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo2.ForeColor = Color.White;
            btnSo2.Location = new Point(385, 250);
            btnSo2.Name = "btnSo2";
            btnSo2.Size = new Size(85, 54);
            btnSo2.TabIndex = 11;
            btnSo2.Text = "2";
            btnSo2.UseVisualStyleBackColor = false;
            btnSo2.Click += btnSo_Click;
            // 
            // btnSo3
            // 
            btnSo3.BackColor = Color.FromArgb(38, 54, 74);
            btnSo3.FlatStyle = FlatStyle.Flat;
            btnSo3.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo3.ForeColor = Color.White;
            btnSo3.Location = new Point(480, 250);
            btnSo3.Name = "btnSo3";
            btnSo3.Size = new Size(85, 54);
            btnSo3.TabIndex = 12;
            btnSo3.Text = "3";
            btnSo3.UseVisualStyleBackColor = false;
            btnSo3.Click += btnSo_Click;
            // 
            // btnSo4
            // 
            btnSo4.BackColor = Color.FromArgb(38, 54, 74);
            btnSo4.FlatStyle = FlatStyle.Flat;
            btnSo4.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo4.ForeColor = Color.White;
            btnSo4.Location = new Point(290, 312);
            btnSo4.Name = "btnSo4";
            btnSo4.Size = new Size(85, 54);
            btnSo4.TabIndex = 13;
            btnSo4.Text = "4";
            btnSo4.UseVisualStyleBackColor = false;
            btnSo4.Click += btnSo_Click;
            // 
            // btnSo5
            // 
            btnSo5.BackColor = Color.FromArgb(38, 54, 74);
            btnSo5.FlatStyle = FlatStyle.Flat;
            btnSo5.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo5.ForeColor = Color.White;
            btnSo5.Location = new Point(385, 312);
            btnSo5.Name = "btnSo5";
            btnSo5.Size = new Size(85, 54);
            btnSo5.TabIndex = 14;
            btnSo5.Text = "5";
            btnSo5.UseVisualStyleBackColor = false;
            btnSo5.Click += btnSo_Click;
            // 
            // btnSo6
            // 
            btnSo6.BackColor = Color.FromArgb(38, 54, 74);
            btnSo6.FlatStyle = FlatStyle.Flat;
            btnSo6.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo6.ForeColor = Color.White;
            btnSo6.Location = new Point(480, 312);
            btnSo6.Name = "btnSo6";
            btnSo6.Size = new Size(85, 54);
            btnSo6.TabIndex = 15;
            btnSo6.Text = "6";
            btnSo6.UseVisualStyleBackColor = false;
            btnSo6.Click += btnSo_Click;
            // 
            // btnSo7
            // 
            btnSo7.BackColor = Color.FromArgb(38, 54, 74);
            btnSo7.FlatStyle = FlatStyle.Flat;
            btnSo7.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo7.ForeColor = Color.White;
            btnSo7.Location = new Point(290, 374);
            btnSo7.Name = "btnSo7";
            btnSo7.Size = new Size(85, 54);
            btnSo7.TabIndex = 16;
            btnSo7.Text = "7";
            btnSo7.UseVisualStyleBackColor = false;
            btnSo7.Click += btnSo_Click;
            // 
            // btnSo8
            // 
            btnSo8.BackColor = Color.FromArgb(38, 54, 74);
            btnSo8.FlatStyle = FlatStyle.Flat;
            btnSo8.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo8.ForeColor = Color.White;
            btnSo8.Location = new Point(385, 374);
            btnSo8.Name = "btnSo8";
            btnSo8.Size = new Size(85, 54);
            btnSo8.TabIndex = 17;
            btnSo8.Text = "8";
            btnSo8.UseVisualStyleBackColor = false;
            btnSo8.Click += btnSo_Click;
            // 
            // btnSo9
            // 
            btnSo9.BackColor = Color.FromArgb(38, 54, 74);
            btnSo9.FlatStyle = FlatStyle.Flat;
            btnSo9.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo9.ForeColor = Color.White;
            btnSo9.Location = new Point(480, 374);
            btnSo9.Name = "btnSo9";
            btnSo9.Size = new Size(85, 54);
            btnSo9.TabIndex = 18;
            btnSo9.Text = "9";
            btnSo9.UseVisualStyleBackColor = false;
            btnSo9.Click += btnSo_Click;
            // 
            // btnXoa
            // 
            btnXoa.BackColor = Color.FromArgb(38, 54, 74);
            btnXoa.FlatStyle = FlatStyle.Flat;
            btnXoa.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnXoa.ForeColor = Color.White;
            btnXoa.Location = new Point(290, 436);
            btnXoa.Name = "btnXoa";
            btnXoa.Size = new Size(85, 54);
            btnXoa.TabIndex = 19;
            btnXoa.Text = "Xóa";
            btnXoa.UseVisualStyleBackColor = false;
            btnXoa.Click += btnXoa_Click;
            // 
            // btnSo0
            // 
            btnSo0.BackColor = Color.FromArgb(38, 54, 74);
            btnSo0.FlatStyle = FlatStyle.Flat;
            btnSo0.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnSo0.ForeColor = Color.White;
            btnSo0.Location = new Point(385, 436);
            btnSo0.Name = "btnSo0";
            btnSo0.Size = new Size(85, 54);
            btnSo0.TabIndex = 20;
            btnSo0.Text = "0";
            btnSo0.UseVisualStyleBackColor = false;
            btnSo0.Click += btnSo_Click;
            // 
            // btnOk
            // 
            btnOk.BackColor = Color.FromArgb(245, 166, 35);
            btnOk.FlatStyle = FlatStyle.Flat;
            btnOk.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            btnOk.ForeColor = Color.Black;
            btnOk.Location = new Point(480, 436);
            btnOk.Name = "btnOk";
            btnOk.Size = new Size(85, 54);
            btnOk.TabIndex = 21;
            btnOk.Text = "OK";
            btnOk.UseVisualStyleBackColor = false;
            btnOk.Click += btnOk_Click;
            // 
            // lblThongBao
            // 
            lblThongBao.Font = new Font("Segoe UI", 12F, FontStyle.Bold);
            lblThongBao.ForeColor = Color.FromArgb(245, 166, 35);
            lblThongBao.Location = new Point(24, 500);
            lblThongBao.Name = "lblThongBao";
            lblThongBao.Size = new Size(830, 30);
            lblThongBao.TabIndex = 30;
            lblThongBao.TextAlign = ContentAlignment.MiddleCenter;
            // 
            // btnRutThe
            // 
            btnRutThe.BackColor = Color.FromArgb(214, 69, 69);
            btnRutThe.DialogResult = DialogResult.Cancel;
            btnRutThe.FlatStyle = FlatStyle.Flat;
            btnRutThe.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnRutThe.ForeColor = Color.White;
            btnRutThe.Location = new Point(714, 535);
            btnRutThe.Name = "btnRutThe";
            btnRutThe.Size = new Size(140, 44);
            btnRutThe.TabIndex = 31;
            btnRutThe.Text = "⏏ Rút thẻ";
            btnRutThe.UseVisualStyleBackColor = false;
            // 
            // btnQuenPin
            // 
            btnQuenPin.BackColor = Color.FromArgb(38, 54, 74);
            btnQuenPin.FlatStyle = FlatStyle.Flat;
            btnQuenPin.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnQuenPin.ForeColor = Color.White;
            btnQuenPin.Location = new Point(24, 535);
            btnQuenPin.Name = "btnQuenPin";
            btnQuenPin.Size = new Size(140, 44);
            btnQuenPin.TabIndex = 32;
            btnQuenPin.Text = "Quên PIN?";
            btnQuenPin.UseVisualStyleBackColor = false;
            btnQuenPin.Click += btnQuenPin_Click;
            // 
            // FormNhapPin
            // 
            AcceptButton = btnOk;
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            CancelButton = btnRutThe;
            ClientSize = new Size(880, 590);
            Controls.Add(btnQuenPin);
            Controls.Add(lblTieuDe);
            Controls.Add(lblMoTa);
            Controls.Add(lblHoTen);
            Controls.Add(lblPhong);
            Controls.Add(txtPin);
            Controls.Add(btnSo1);
            Controls.Add(btnSo2);
            Controls.Add(btnSo3);
            Controls.Add(btnSo4);
            Controls.Add(btnSo5);
            Controls.Add(btnSo6);
            Controls.Add(btnSo7);
            Controls.Add(btnSo8);
            Controls.Add(btnSo9);
            Controls.Add(btnXoa);
            Controls.Add(btnSo0);
            Controls.Add(btnOk);
            Controls.Add(lblThongBao);
            Controls.Add(btnRutThe);
            Font = new Font("Segoe UI", 9F);
            FormBorderStyle = FormBorderStyle.FixedSingle;
            MaximizeBox = false;
            Name = "FormNhapPin";
            StartPosition = FormStartPosition.CenterParent;
            Text = "Nhập mã PIN";
            Shown += FormNhapPin_Shown;
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblTieuDe;
        private Label lblMoTa;
        private Label lblHoTen;
        private Label lblPhong;
        private TextBox txtPin;
        private Button btnSo1;
        private Button btnSo2;
        private Button btnSo3;
        private Button btnSo4;
        private Button btnSo5;
        private Button btnSo6;
        private Button btnSo7;
        private Button btnSo8;
        private Button btnSo9;
        private Button btnXoa;
        private Button btnSo0;
        private Button btnOk;
        private Label lblThongBao;
        private Button btnRutThe;
        private Button btnQuenPin;
    }
}
