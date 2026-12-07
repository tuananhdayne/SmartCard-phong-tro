using System.Security.Cryptography;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace MayQuetThe.Api
{
    /// <summary>
    /// DỮ LIỆU OFFLINE CỦA MÁY QUẸT (file cạnh MayQuetThe.exe) – dùng khi mất server, cho chức năng người thuê ủy quyền:
    ///  • macua.json      : BẢN BĂM mã cửa (PBKDF2, không có mã gốc) + danh mục vật dụng chung, tải từ server.
    ///  • cho_gui.json    : việc đã làm lúc offline (mở cổng/tủ, mượn/trả, trả hóa đơn) – có mạng lại tự gửi server.
    ///  • the_offline.json: theo từng thẻ – đồ đang mượn (bản gần nhất từ server + mượn offline), hóa đơn đã trả offline.
    /// Khóa thẻ, cờ ủy quyền, số tủ, hóa đơn chờ trả nằm TRONG CHIP (server ký mới ghi được), không lưu ở đây.
    /// </summary>
    public static class MaCua
    {
        private static readonly string FileMa = Path.Combine(AppContext.BaseDirectory, "macua.json");
        private static readonly string FileGui = Path.Combine(AppContext.BaseDirectory, "cho_gui.json");
        private static readonly string FileThe = Path.Combine(AppContext.BaseDirectory, "the_offline.json");
        private static readonly object Khoa = new();

        private static JsonObject _du = DocObj(FileMa);
        private static JsonObject _the = DocObj(FileThe);

        public static long Version => _du["version"]?.GetValue<long>() ?? -1;
        public static bool CoMa => !string.IsNullOrEmpty(_du["hashHex"]?.ToString());

        /// <summary>Lần tải gần nhất từ server.</summary>
        public static DateTime LanDongBo { get; private set; } = DateTime.MinValue;

        /// <summary>Lưu gói đồng bộ server trả về (/door-code): bản băm mã cửa + danh mục vật dụng.</summary>
        public static void CapNhat(JsonObject tuServer)
        {
            lock (Khoa)
            {
                _du = tuServer;
                File.WriteAllText(FileMa, tuServer.ToJsonString());
                LanDongBo = DateTime.Now;
            }
        }

        /// <summary>So mã cửa người dùng nhập với bản băm (PBKDF2, so sánh thời gian hằng).</summary>
        public static bool Dung(string ma)
        {
            if (!CoMa || string.IsNullOrEmpty(ma)) return false;
            byte[] salt = Convert.FromHexString(_du["saltHex"]!.ToString());
            byte[] can = Convert.FromHexString(_du["hashHex"]!.ToString());
            int vong = _du["iterations"]?.GetValue<int>() ?? 120_000;
            byte[] tinh = Rfc2898DeriveBytes.Pbkdf2(ma, salt, vong, HashAlgorithmName.SHA256, can.Length);
            return CryptographicOperations.FixedTimeEquals(tinh, can);
        }

        /// <summary>Danh mục vật dụng chung đã tải: [{itemId, name, quantity}].</summary>
        public static JsonArray DanhMucDo => _du["items"] as JsonArray ?? new JsonArray();

        // ============================ Việc làm lúc offline chờ gửi ============================
        /// <summary>Ghi 1 việc đã làm lúc offline (type: GATE | LOCKER | BORROW | RETURN | PAY).</summary>
        public static void GhiSuKien(string type, string cardUid, JsonObject them = null)
        {
            lock (Khoa)
            {
                var ev = them ?? new JsonObject();
                ev["type"] = type;
                ev["cardUid"] = cardUid;
                ev["at"] = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss");
                var ds = DocArr(FileGui);
                ds.Add(ev);
                File.WriteAllText(FileGui, ds.ToJsonString());
            }
        }

        /// <summary>Danh sách chờ gửi (null nếu không có).</summary>
        public static JsonArray ChoGui()
        {
            lock (Khoa)
            {
                var ds = DocArr(FileGui);
                return ds.Count == 0 ? null : ds;
            }
        }

        /// <summary>Server đã nhận => xóa đúng số dòng đã gửi (dòng ghi thêm trong lúc gửi vẫn giữ).</summary>
        public static void DaGui(int soDong)
        {
            lock (Khoa)
            {
                var ds = DocArr(FileGui);
                var con = new JsonArray();
                for (int i = soDong; i < ds.Count; i++) con.Add(ds[i]?.DeepClone());
                if (con.Count == 0) File.Delete(FileGui);
                else File.WriteAllText(FileGui, con.ToJsonString());
            }
        }

        // ============================ Theo từng thẻ ============================
        private static JsonObject The(string uid)
        {
            if (_the[uid] is not JsonObject t)
            {
                t = new JsonObject { ["dangMuon"] = new JsonArray(), ["daTraHoaDon"] = new JsonArray() };
                _the[uid] = t;
            }
            return t;
        }

        private static void LuuThe() => File.WriteAllText(FileThe, _the.ToJsonString());

        /// <summary>Có server: lưu danh sách đồ thẻ đang mượn (server là chuẩn, xóa bản offline cũ).</summary>
        public static void LuuDangMuon(string uid, JsonArray tuServer)
        {
            lock (Khoa)
            {
                var ds = new JsonArray();
                foreach (JsonNode n in tuServer)
                    ds.Add(new JsonObject { ["loanId"] = n["loanId"]?.GetValue<long>(), ["itemName"] = n["itemName"]?.ToString(), ["borrowedAt"] = n["borrowedAt"]?.ToString() });
                The(uid)["dangMuon"] = ds;
                LuuThe();
            }
        }

        /// <summary>Đồ thẻ đang mượn theo bản lưu trên máy: [{loanId | offlineRef, itemName, borrowedAt}].</summary>
        public static JsonArray DangMuon(string uid)
        {
            lock (Khoa) return (JsonArray)The(uid)["dangMuon"]!.DeepClone();
        }

        public static void MuonOffline(string uid, long itemId, string ten, string offlineRef)
        {
            lock (Khoa)
            {
                ((JsonArray)The(uid)["dangMuon"]!).Add(new JsonObject
                {
                    ["offlineRef"] = offlineRef, ["itemId"] = itemId, ["itemName"] = ten,
                    ["borrowedAt"] = DateTime.Now.ToString("HH:mm dd/MM/yyyy") + " (offline)"
                });
                LuuThe();
            }
        }

        /// <summary>Trả offline: bỏ khỏi danh sách đang mượn (khóa = "L{loanId}" hoặc "O{offlineRef}").</summary>
        public static void TraOffline(string uid, string khoa)
        {
            lock (Khoa)
            {
                var ds = (JsonArray)The(uid)["dangMuon"]!;
                for (int i = ds.Count - 1; i >= 0; i--)
                    if (KhoaMuon(ds[i]) == khoa) ds.RemoveAt(i);
                LuuThe();
            }
        }

        public static string KhoaMuon(JsonNode n) =>
            n?["offlineRef"] != null ? "O" + n["offlineRef"] : "L" + n?["loanId"];

        public static bool DaTraHoaDon(string uid, long invoiceId)
        {
            lock (Khoa)
                return ((JsonArray)The(uid)["daTraHoaDon"]!).Any(x => x?.GetValue<long>() == invoiceId);
        }

        public static void GhiDaTraHoaDon(string uid, long invoiceId)
        {
            lock (Khoa)
            {
                ((JsonArray)The(uid)["daTraHoaDon"]!).Add(invoiceId);
                LuuThe();
            }
        }

        // ============================ file ============================
        private static JsonArray DocArr(string f)
        {
            try
            {
                return File.Exists(f) ? JsonNode.Parse(File.ReadAllText(f)) as JsonArray ?? new JsonArray() : new JsonArray();
            }
            catch (JsonException)
            {
                return new JsonArray();
            }
        }

        private static JsonObject DocObj(string f)
        {
            try
            {
                return File.Exists(f) ? JsonNode.Parse(File.ReadAllText(f)) as JsonObject ?? new JsonObject() : new JsonObject();
            }
            catch (JsonException)
            {
                return new JsonObject();
            }
        }
    }
}
