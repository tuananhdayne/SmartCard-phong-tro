namespace MayQuetThe.Forms
{
    partial class FormThongBao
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
            lblNoiDung = new Label();
            tmrDong = new System.Windows.Forms.Timer(components);
            SuspendLayout();
            // 
            // lblNoiDung
            // 
            lblNoiDung.Dock = DockStyle.Fill;
            lblNoiDung.Font = new Font("Segoe UI", 16F, FontStyle.Bold);
            lblNoiDung.ForeColor = Color.White;
            lblNoiDung.Location = new Point(0, 0);
            lblNoiDung.Name = "lblNoiDung";
            lblNoiDung.Padding = new Padding(16);
            lblNoiDung.Size = new Size(560, 110);
            lblNoiDung.TabIndex = 0;
            lblNoiDung.Text = "Thông báo";
            lblNoiDung.TextAlign = ContentAlignment.MiddleCenter;
            lblNoiDung.Click += lblNoiDung_Click;
            // 
            // tmrDong
            // 
            tmrDong.Enabled = true;
            tmrDong.Interval = 2000;
            tmrDong.Tick += tmrDong_Tick;
            // 
            // FormThongBao
            // 
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(46, 158, 91);
            ClientSize = new Size(560, 110);
            Controls.Add(lblNoiDung);
            FormBorderStyle = FormBorderStyle.None;
            Name = "FormThongBao";
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            Text = "Thông báo";
            TopMost = true;
            ResumeLayout(false);
        }

        #endregion

        private Label lblNoiDung;
        private System.Windows.Forms.Timer tmrDong;
    }
}
