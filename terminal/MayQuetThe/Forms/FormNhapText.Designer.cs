namespace MayQuetThe.Forms
{
    partial class FormNhapText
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
            lblCauHoi = new Label();
            txtGiaTri = new TextBox();
            btnOk = new Button();
            btnHuy = new Button();
            SuspendLayout();
            // 
            // lblCauHoi
            // 
            lblCauHoi.Font = new Font("Segoe UI", 11F);
            lblCauHoi.ForeColor = Color.FromArgb(236, 240, 241);
            lblCauHoi.Location = new Point(20, 15);
            lblCauHoi.Name = "lblCauHoi";
            lblCauHoi.Size = new Size(420, 50);
            lblCauHoi.TabIndex = 0;
            lblCauHoi.Text = "Câu hỏi";
            // 
            // txtGiaTri
            // 
            txtGiaTri.Font = new Font("Segoe UI", 16F);
            txtGiaTri.Location = new Point(20, 68);
            txtGiaTri.Name = "txtGiaTri";
            txtGiaTri.Size = new Size(420, 40);
            txtGiaTri.TabIndex = 1;
            // 
            // btnOk
            // 
            btnOk.BackColor = Color.FromArgb(245, 166, 35);
            btnOk.FlatStyle = FlatStyle.Flat;
            btnOk.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnOk.ForeColor = Color.Black;
            btnOk.Location = new Point(190, 118);
            btnOk.Name = "btnOk";
            btnOk.Size = new Size(120, 42);
            btnOk.TabIndex = 2;
            btnOk.Text = "OK";
            btnOk.UseVisualStyleBackColor = false;
            btnOk.Click += btnOk_Click;
            // 
            // btnHuy
            // 
            btnHuy.BackColor = Color.FromArgb(38, 54, 74);
            btnHuy.FlatStyle = FlatStyle.Flat;
            btnHuy.Font = new Font("Segoe UI", 11F, FontStyle.Bold);
            btnHuy.ForeColor = Color.White;
            btnHuy.Location = new Point(320, 118);
            btnHuy.Name = "btnHuy";
            btnHuy.Size = new Size(120, 42);
            btnHuy.TabIndex = 3;
            btnHuy.Text = "Hủy";
            btnHuy.UseVisualStyleBackColor = false;
            btnHuy.DialogResult = DialogResult.Cancel;
            // 
            // FormNhapText
            // 
            AcceptButton = btnOk;
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            CancelButton = btnHuy;
            ClientSize = new Size(460, 170);
            Controls.Add(lblCauHoi);
            Controls.Add(txtGiaTri);
            Controls.Add(btnOk);
            Controls.Add(btnHuy);
            Font = new Font("Segoe UI", 9F);
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            MinimizeBox = false;
            Name = "FormNhapText";
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.CenterParent;
            Text = "Nhập thông tin";
            Shown += FormNhapText_Shown;
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblCauHoi;
        private TextBox txtGiaTri;
        private Button btnOk;
        private Button btnHuy;
    }
}
