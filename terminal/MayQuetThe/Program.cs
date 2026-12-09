using System.Text.Json;
using MayQuetThe.Api;
using MayQuetThe.Forms;

namespace MayQuetThe
{
    internal static class Program
    {
        /// <summary>Máy dùng chung cho mọi form.</summary>
        public static MayQuetClient Api { get; private set; }

        /// <summary>Đầu đọc gọi thẳng (chỉ dùng khi mất kết nối server).</summary>
        public static DauDocClient DauDoc { get; private set; }

        /// <summary>Màn giả lập cổng / tủ bưu kiện / kho đồ – mở cùng cây quẹt.</summary>
        public static FormGiaLap GiaLap { get; set; }

        [STAThread]
        private static void Main()
        {
            ApplicationConfiguration.Initialize();

            string path = Path.Combine(AppContext.BaseDirectory, "mayquet.json");
            if (!File.Exists(path))
            {
                MessageBox.Show("Không tìm thấy file cấu hình " + path
                    + "\n\nỞ thư mục gốc repo chạy: java tools/GenSecrets.java (sinh mayquet.json chứa khóa máy)", "Máy quẹt thẻ", MessageBoxButtons.OK, MessageBoxIcon.Error);
                return;
            }
            var cfg = JsonDocument.Parse(File.ReadAllText(path)).RootElement;
            string secret = cfg.GetProperty("TerminalSecret").GetString() ?? "";
            if (secret.Length < 24)
            {
                MessageBox.Show("TerminalSecret trong mayquet.json phải dài tối thiểu 24 ký tự", "Máy quẹt thẻ");
                return;
            }
            string terminalId = cfg.GetProperty("TerminalId").GetString();
            DauDoc = new DauDocClient(cfg.TryGetProperty("BridgeUrl", out var b) ? b.GetString() : "http://127.0.0.1:8088",
                                      terminalId, cfg.TryGetProperty("BridgeSecret", out var bs) ? bs.GetString() : secret);
            Api = new MayQuetClient(cfg.GetProperty("ServerUrl").GetString(), cfg.GetProperty("TerminalId").GetString(), secret);

            Application.Run(new FormChoThe());
        }
    }
}
