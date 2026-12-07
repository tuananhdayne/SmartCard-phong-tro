namespace MayQuetThe.Forms
{
    /// <summary>
    /// Hộp CHỌN 1 dòng trong danh sách (hóa đơn cần trả, vật dụng cần mượn / trả) – không cho gõ tay.
    /// Dòng có Tag = null là dòng chỉ để xem (VD: hết đồ), không chọn được.
    /// </summary>
    public class FormChonMuc : Form
    {
        private readonly ListView _ds;
        private readonly Button _ok;
        private readonly Label _ghiChu;

        /// <summary>Tag của dòng đã chọn.</summary>
        public object DaChon => _ds.SelectedItems.Count == 1 ? _ds.SelectedItems[0].Tag : null;

        public FormChonMuc(string tieuDe, string huongDan, string[] cot, IEnumerable<(string[] o, object tag)> dong,
                           string nutOk, string phuLuc = null)
        {
            Text = tieuDe;
            Font = new Font("Segoe UI", 10F);
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            MinimizeBox = false;
            ClientSize = new Size(600, phuLuc == null ? 380 : 520);

            var lbl = new Label { Text = huongDan, Location = new Point(14, 12), Size = new Size(572, 24) };
            _ds = new ListView
            {
                View = View.Details, FullRowSelect = true, MultiSelect = false, HideSelection = false,
                Location = new Point(14, 40), Size = new Size(572, 250)
            };
            int rong = (_ds.Width - 24) / cot.Length;
            foreach (string c in cot) _ds.Columns.Add(c, rong);
            foreach (var (o, tag) in dong)
            {
                var it = new ListViewItem(o) { Tag = tag };
                if (tag == null) it.ForeColor = Color.Gray;
                _ds.Items.Add(it);
            }
            _ghiChu = new Label { Location = new Point(14, 296), Size = new Size(380, 40), ForeColor = Color.FromArgb(214, 69, 69) };
            if (_ds.Items.Count == 0) _ghiChu.Text = "(Danh sách trống)";

            _ok = new Button { Text = nutOk, Location = new Point(400, 300), Size = new Size(100, 36), Enabled = false };
            var huy = new Button { Text = "Hủy", DialogResult = DialogResult.Cancel, Location = new Point(506, 300), Size = new Size(80, 36) };
            _ok.Click += (_, _) => Chon();
            _ds.SelectedIndexChanged += (_, _) =>
            {
                _ok.Enabled = DaChon != null;
                _ghiChu.Text = _ds.SelectedItems.Count == 1 && DaChon == null ? "Dòng này không chọn được" : "";
            };
            _ds.DoubleClick += (_, _) => Chon();
            Controls.AddRange(new Control[] { lbl, _ds, _ghiChu, _ok, huy });

            if (phuLuc != null)
            {
                Controls.Add(new TextBox
                {
                    Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical, Text = phuLuc,
                    Location = new Point(14, 346), Size = new Size(572, 160), Font = new Font("Consolas", 9F)
                });
            }
            CancelButton = huy;
        }

        private void Chon()
        {
            if (DaChon != null) DialogResult = DialogResult.OK;
        }

        /// <summary>Mở hộp chọn (không chặn cửa sổ khác). Trả về Tag dòng đã chọn, null nếu hủy.</summary>
        public static async Task<object> ChonAsync(Form canh, string tieuDe, string huongDan, string[] cot,
            IEnumerable<(string[] o, object tag)> dong, string nutOk, string phuLuc = null)
        {
            using var f = new FormChonMuc(tieuDe, huongDan, cot, dong, nutOk, phuLuc);
            return await CuaSo.MoAsync(f, canh) == DialogResult.OK ? f.DaChon : null;
        }
    }
}
