namespace MayQuetThe.Forms
{
    partial class FormChoThe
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
            pnlKhe = new Panel();
            lblKhe = new Label();
            lblChuThe = new Label();
            lblThongBao = new Label();
            btnRutThe = new Button();
            tmrDauDoc = new System.Windows.Forms.Timer(components);
            pnlKhe.SuspendLayout();
            SuspendLayout();
            //
            // lblTieuDe
            //
            lblTieuDe.AutoSize = true;
            lblTieuDe.Font = new Font("Segoe UI", 20F, FontStyle.Bold);
            lblTieuDe.ForeColor = Color.FromArgb(245, 166, 35);
            lblTieuDe.Location = new Point(20, 15);
            lblTieuDe.Name = "lblTieuDe";
            lblTieuDe.Size = new Size(260, 46);
            lblTieuDe.TabIndex = 0;
            lblTieuDe.Text = "① MỜI CẮM THẺ";
            //
            // lblMoTa
            //
            lblMoTa.Font = new Font("Segoe UI", 10F);
            lblMoTa.ForeColor = Color.FromArgb(159, 176, 194);
            lblMoTa.Location = new Point(24, 65);
            lblMoTa.Name = "lblMoTa";
            lblMoTa.Size = new Size(830, 44);
            lblMoTa.TabIndex = 1;
            lblMoTa.Text = "Cắm thẻ vào đầu đọc (bên cửa sổ thẻ: chọn thẻ → bấm \"Cắm thẻ\"). Máy tự nhận thẻ và hiện bàn phím nhập PIN.\r\nRút thẻ ra (ở bất kỳ bước nào) là kết thúc phiên – mỗi phiên chỉ 1 thẻ.";
            //
            // pnlKhe
            //
            pnlKhe.Anchor = AnchorStyles.Top | AnchorStyles.Bottom | AnchorStyles.Left | AnchorStyles.Right;
            pnlKhe.BackColor = Color.FromArgb(20, 28, 38);
            pnlKhe.Controls.Add(lblChuThe);
            pnlKhe.Controls.Add(lblKhe);
            pnlKhe.Location = new Point(24, 120);
            pnlKhe.Name = "pnlKhe";
            pnlKhe.Size = new Size(830, 330);
            pnlKhe.TabIndex = 2;
            //
            // lblKhe
            //
            lblKhe.Dock = DockStyle.Top;
            lblKhe.Font = new Font("Segoe UI", 26F, FontStyle.Bold);
            lblKhe.ForeColor = Color.FromArgb(159, 176, 194);
            lblKhe.Location = new Point(0, 0);
            lblKhe.Name = "lblKhe";
            lblKhe.Size = new Size(830, 170);
            lblKhe.TabIndex = 0;
            lblKhe.Text = "⏳ Đang chờ thẻ…";
            lblKhe.TextAlign = ContentAlignment.BottomCenter;
            //
            // lblChuThe
            //
            lblChuThe.Dock = DockStyle.Fill;
            lblChuThe.Font = new Font("Segoe UI", 13F);
            lblChuThe.ForeColor = Color.FromArgb(236, 240, 241);
            lblChuThe.Location = new Point(0, 170);
            lblChuThe.Name = "lblChuThe";
            lblChuThe.Size = new Size(830, 160);
            lblChuThe.TabIndex = 1;
            lblChuThe.TextAlign = ContentAlignment.TopCenter;
            //
            // lblThongBao
            //
            lblThongBao.Anchor = AnchorStyles.Bottom | AnchorStyles.Left | AnchorStyles.Right;
            lblThongBao.Font = new Font("Segoe UI", 11F);
            lblThongBao.ForeColor = Color.FromArgb(245, 166, 35);
            lblThongBao.Location = new Point(24, 465);
            lblThongBao.Name = "lblThongBao";
            lblThongBao.Size = new Size(830, 50);
            lblThongBao.TabIndex = 3;
            //
            // btnRutThe
            //
            btnRutThe.Anchor = AnchorStyles.Bottom | AnchorStyles.Right;
            btnRutThe.BackColor = Color.FromArgb(214, 69, 69);
            btnRutThe.Enabled = false;
            btnRutThe.FlatStyle = FlatStyle.Flat;
            btnRutThe.Font = new Font("Segoe UI", 12F, FontStyle.Bold);
            btnRutThe.ForeColor = Color.White;
            btnRutThe.Location = new Point(684, 525);
            btnRutThe.Name = "btnRutThe";
            btnRutThe.Size = new Size(170, 48);
            btnRutThe.TabIndex = 4;
            btnRutThe.Text = "⏏ ĐẨY THẺ RA";
            btnRutThe.UseVisualStyleBackColor = false;
            btnRutThe.Click += btnRutThe_Click;
            //
            // tmrDauDoc
            //
            tmrDauDoc.Interval = 1000;
            tmrDauDoc.Tick += tmrDauDoc_Tick;
            //
            // FormChoThe
            //
            AutoScaleDimensions = new SizeF(8F, 20F);
            AutoScaleMode = AutoScaleMode.Font;
            BackColor = Color.FromArgb(30, 42, 56);
            ClientSize = new Size(880, 590);
            Controls.Add(lblTieuDe);
            Controls.Add(lblMoTa);
            Controls.Add(pnlKhe);
            Controls.Add(lblThongBao);
            Controls.Add(btnRutThe);
            Font = new Font("Segoe UI", 9F);
            MinimumSize = new Size(760, 500);
            Name = "FormChoThe";
            StartPosition = FormStartPosition.CenterScreen;
            Text = "MÁY QUẸT THẺ THÔNG MINH";
            Load += FormChoThe_Load;
            pnlKhe.ResumeLayout(false);
            ResumeLayout(false);
            PerformLayout();
        }

        #endregion

        private Label lblTieuDe;
        private Label lblMoTa;
        private Panel pnlKhe;
        private Label lblKhe;
        private Label lblChuThe;
        private Label lblThongBao;
        private Button btnRutThe;
        private System.Windows.Forms.Timer tmrDauDoc;
    }
}
