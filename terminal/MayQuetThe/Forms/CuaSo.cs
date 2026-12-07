namespace MayQuetThe.Forms
{
    /// <summary>
    /// Mở cửa sổ KHÔNG CHẶN (thay cho ShowDialog / MessageBox): mọi cửa sổ của cây quẹt đều kéo đi được,
    /// bấm vào cửa sổ nào thì cửa sổ đó nổi lên và dùng được ngay; không cửa sổ nào khóa cửa sổ khác.
    /// Chỉ các NÚT của màn đang chờ bị tạm khóa (tránh bấm 2 việc cùng lúc), còn cửa sổ vẫn kéo / bấm lên trước được.
    /// </summary>
    public static class CuaSo
    {
        /// <summary>Số cửa sổ con đang mở (màn chức năng không tự rút thẻ khi đang có cửa sổ chờ nhập).</summary>
        public static int SoDangMo { get; private set; }

        /// <summary>Mở <paramref name="f"/> cạnh <paramref name="canh"/>, chờ đến khi đóng. Đóng bằng X = Cancel.</summary>
        public static Task<DialogResult> MoAsync(Form f, Form canh, bool khoaNutCuaCanh = true)
        {
            var xong = new TaskCompletionSource<DialogResult>();
            // Form không-modal: đặt DialogResult (nút OK/Hủy, Enter/Esc) không tự đóng => đóng giúp khi rảnh
            EventHandler khiRanh = (_, _) =>
            {
                if (!f.IsDisposed && f.Visible && f.DialogResult != DialogResult.None) f.Close();
            };
            var daKhoa = khoaNutCuaCanh && canh != null ? KhoaNut(canh) : new List<Control>();
            Application.Idle += khiRanh;
            SoDangMo++;
            f.FormClosed += (_, _) =>
            {
                Application.Idle -= khiRanh;
                SoDangMo--;
                foreach (var c in daKhoa) if (!c.IsDisposed) c.Enabled = true;
                if (canh != null && !canh.IsDisposed && canh.Visible) canh.Activate();
                xong.TrySetResult(f.DialogResult == DialogResult.None ? DialogResult.Cancel : f.DialogResult);
            };
            f.ShowInTaskbar = true;   // chọn được từ thanh taskbar
            DatCanh(f, canh);
            f.Show();                 // không owner => không bị dính / đè lên cửa sổ khác
            f.Activate();
            return xong.Task;
        }

        /// <summary>Hỏi Có / Không, không chặn cửa sổ khác.</summary>
        public static async Task<bool> HoiAsync(Form canh, string noiDung, string tieuDe)
        {
            using var f = new Form
            {
                Text = tieuDe,
                FormBorderStyle = FormBorderStyle.FixedDialog,
                MaximizeBox = false,
                MinimizeBox = false,
                ClientSize = new Size(360, 130),
                Font = new Font("Segoe UI", 10F)
            };
            var lbl = new Label { Text = noiDung, Location = new Point(16, 16), Size = new Size(328, 50) };
            var co = new Button { Text = "Có", DialogResult = DialogResult.Yes, Location = new Point(156, 80), Size = new Size(90, 34) };
            var khong = new Button { Text = "Không", DialogResult = DialogResult.No, Location = new Point(254, 80), Size = new Size(90, 34) };
            f.Controls.AddRange(new Control[] { lbl, co, khong });
            f.AcceptButton = co;
            f.CancelButton = khong;
            return await MoAsync(f, canh) == DialogResult.Yes;
        }

        /// <summary>Khóa các nút/ô nhập đang bật của màn chờ; trả về danh sách để mở lại.</summary>
        private static List<Control> KhoaNut(Form canh)
        {
            var ds = new List<Control>();
            foreach (Control c in canh.Controls)
            {
                if (c.Enabled)
                {
                    c.Enabled = false;
                    ds.Add(c);
                }
            }
            return ds;
        }

        /// <summary>Đặt cửa sổ giữa cửa sổ cạnh nó, không lọt ra ngoài màn hình.</summary>
        private static void DatCanh(Form f, Form canh)
        {
            if (canh == null || canh.IsDisposed) return;
            var man = Screen.FromControl(canh).WorkingArea;
            int x = canh.Left + (canh.Width - f.Width) / 2;
            int y = canh.Top + (canh.Height - f.Height) / 2;
            f.StartPosition = FormStartPosition.Manual;
            f.Location = new Point(Math.Max(man.Left, Math.Min(x, man.Right - f.Width)),
                                   Math.Max(man.Top, Math.Min(y, man.Bottom - f.Height)));
        }
    }
}
