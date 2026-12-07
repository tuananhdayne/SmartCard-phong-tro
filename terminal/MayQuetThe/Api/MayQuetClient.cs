using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace MayQuetThe.Api
{
    /// <summary>
    /// Kênh MÁY QUẸT -> SERVER (API /api/card-gateway/terminal/**).
    /// Mỗi request ký HMAC-SHA256: chuỗi ký = timestamp \n METHOD \n path \n SHA256_HEX(body).
    /// Server từ chối request không có chữ ký, sai khóa, quá 60 giây hoặc gửi lại lần 2 (replay).
    /// Máy quẹt KHÔNG giữ khóa nào của thẻ: lệnh nạp/trừ do server ký, chip tự kiểm PIN và chữ ký.
    /// </summary>
    public class MayQuetClient
    {
        public const string BasePath = "/api/card-gateway/terminal";

        private static readonly HttpClient Http = new HttpClient { Timeout = TimeSpan.FromSeconds(30) };
        private readonly string _serverUrl;
        private readonly byte[] _secret;

        public string TerminalId { get; }

        public MayQuetClient(string serverUrl, string terminalId, string secret)
        {
            _serverUrl = serverUrl.TrimEnd('/');
            TerminalId = terminalId;
            _secret = Encoding.UTF8.GetBytes(secret);
        }

        // ============================ Các chức năng của máy ============================
        public Task<JsonObject> DanhSachTheAsync() => SendAsync(HttpMethod.Get, "/cards", null);

        public Task<JsonObject> ChoTheVaoAsync(string cardUid) =>
            SendAsync(HttpMethod.Post, "/insert", new JsonObject { ["cardUid"] = cardUid });

        public Task<JsonObject> NhapPinAsync(string cardUid, string pin) =>
            SendAsync(HttpMethod.Post, "/login", new JsonObject { ["cardUid"] = cardUid, ["pin"] = pin });

        /// <param name="action">DOOR_IN | DOOR_OUT | LOCKER_OPEN | ITEM_BORROW | ITEM_RETURN</param>
        public Task<JsonObject> QuetChucNangAsync(string cardUid, string pin, string action, string note) =>
            SendAsync(HttpMethod.Post, "/access", new JsonObject
            {
                ["cardUid"] = cardUid, ["pin"] = pin, ["action"] = action, ["note"] = note
            });

        /// <param name="type">CREDIT (nạp) | DEBIT (thanh toán)</param>
        public Task<JsonObject> XinMaOtpAsync(string cardUid, string type, int amount) =>
            SendAsync(HttpMethod.Post, "/wallet/otp", new JsonObject
            {
                ["cardUid"] = cardUid, ["type"] = type, ["amount"] = amount
            });

        public Task<JsonObject> ThucHienGiaoDichAsync(string cardUid, string type, int amount, string requestId, string otp, string pin) =>
            SendAsync(HttpMethod.Post, "/wallet/execute", new JsonObject
            {
                ["cardUid"] = cardUid, ["type"] = type, ["amount"] = amount,
                ["requestId"] = requestId, ["otp"] = otp, ["pin"] = pin
            });

        // ---------- Mã cửa offline ----------
        /// <summary>version, saltHex, hashHex, iterations (bản băm mã cửa) + blockedCards.</summary>
        public Task<JsonObject> DongBoMaCuaAsync() => SendAsync(HttpMethod.Post, "/door-code", new JsonObject());

        /// <summary>Có mạng lại: gửi các lượt mở cổng lúc offline.</summary>
        public Task<JsonObject> DongBoOfflineAsync(JsonArray items) =>
            SendAsync(HttpMethod.Post, "/offline/sync", new JsonObject { ["items"] = items });

        // ---------- Hóa đơn điện nước (chủ trọ đã chốt) ----------
        /// <summary>items[{invoiceId, billingCycle, totalAmount, chipAmount, dueDate, status}] – hóa đơn phòng của thẻ chưa trả.</summary>
        public Task<JsonObject> HoaDonAsync(string cardUid) =>
            SendAsync(HttpMethod.Post, "/invoices", new JsonObject { ["cardUid"] = cardUid });

        /// <summary>Bước 1: chọn hóa đơn – server tự tính số tiền, gửi OTP nếu người thuê bật.</summary>
        public Task<JsonObject> XinThanhToanHoaDonAsync(string cardUid, long invoiceId) =>
            SendAsync(HttpMethod.Post, "/invoices/otp", new JsonObject { ["cardUid"] = cardUid, ["invoiceId"] = invoiceId });

        /// <summary>Bước 2: PIN (chip) + OTP => chip trừ số dư, server gạch nợ hóa đơn.</summary>
        public Task<JsonObject> ThanhToanHoaDonAsync(string cardUid, long invoiceId, string requestId, string otp, string pin) =>
            SendAsync(HttpMethod.Post, "/invoices/pay", new JsonObject
            {
                ["cardUid"] = cardUid, ["invoiceId"] = invoiceId, ["requestId"] = requestId, ["otp"] = otp, ["pin"] = pin
            });

        // ---------- Mượn / trả vật dụng chung ----------
        /// <summary>items[{itemId, name, quantity, available}], borrowed[{loanId, itemName, borrowedAt}], history[...].</summary>
        public Task<JsonObject> DoDungAsync(string cardUid) =>
            SendAsync(HttpMethod.Post, "/items", new JsonObject { ["cardUid"] = cardUid });

        public Task<JsonObject> MuonDoAsync(string cardUid, string pin, long itemId) =>
            SendAsync(HttpMethod.Post, "/items/borrow", new JsonObject { ["cardUid"] = cardUid, ["pin"] = pin, ["itemId"] = itemId });

        public Task<JsonObject> TraDoAsync(string cardUid, string pin, long loanId) =>
            SendAsync(HttpMethod.Post, "/items/return", new JsonObject { ["cardUid"] = cardUid, ["pin"] = pin, ["loanId"] = loanId });

        public Task<JsonObject> DoiPinAsync(string cardUid, string oldPin, string newPin) =>
            SendAsync(HttpMethod.Post, "/pin/change", new JsonObject
            {
                ["cardUid"] = cardUid, ["oldPin"] = oldPin, ["newPin"] = newPin
            });

        /// <summary>Dò đầu đọc: cardPresent, cardUid, insertSeq (+ chủ thẻ, số lần nhập PIN còn lại).</summary>
        // Dò đầu đọc mỗi giây: chờ tối đa 4 giây, server treo / vừa bật lại thì lần dò sau tự kết nối lại
        public Task<JsonObject> DocDauDocAsync() => SendAsync(HttpMethod.Get, "/reader", null, TimeSpan.FromSeconds(4));

        /// <summary>Sơ đồ tủ bưu kiện cho màn giả lập: items[{propertyName, lockerNumber, occupied}].</summary>
        public Task<JsonObject> SoDoTuAsync() => SendAsync(HttpMethod.Get, "/lockers", null);

        /// <summary>Máy đẩy thẻ ra khỏi đầu đọc.</summary>
        public Task<JsonObject> DayTheRaAsync() => SendAsync(HttpMethod.Post, "/eject", new JsonObject());

        /// <summary>Quên PIN: PIN ban đầu + CCCD + ngày sinh (yyyy-MM-dd) + PIN mới. Chip kiểm chữ ký server rồi mới đổi.</summary>
        public Task<JsonObject> QuenPinAsync(string cardUid, string pinBanDau, string cccd, string ngaySinh, string pinMoi) =>
            SendAsync(HttpMethod.Post, "/pin/forgot", new JsonObject
            {
                ["cardUid"] = cardUid, ["initialPin"] = pinBanDau, ["identityNumber"] = cccd,
                ["dateOfBirth"] = ngaySinh, ["newPin"] = pinMoi
            });

        // ============================ HTTP + HMAC ============================
        private async Task<JsonObject> SendAsync(HttpMethod method, string path, JsonObject body, TimeSpan? choToiDa = null)
        {
            string fullPath = BasePath + path;
            byte[] bytes = body == null ? Array.Empty<byte>() : Encoding.UTF8.GetBytes(body.ToJsonString());
            long ts = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

            using var req = new HttpRequestMessage(method, _serverUrl + fullPath);
            req.Headers.Add("X-Gateway-Id", TerminalId);
            req.Headers.Add("X-Gateway-Timestamp", ts.ToString());
            req.Headers.Add("X-Gateway-Signature", Sign(ts, method.Method, fullPath, bytes));
            if (body != null)
            {
                req.Content = new ByteArrayContent(bytes);
                req.Content.Headers.ContentType = new System.Net.Http.Headers.MediaTypeHeaderValue("application/json") { CharSet = "utf-8" };
            }

            HttpResponseMessage res;
            try
            {
                using var cts = new CancellationTokenSource(choToiDa ?? Http.Timeout);
                res = await Http.SendAsync(req, cts.Token);
            }
            catch (HttpRequestException)
            {
                throw new ApiException(0, "Không kết nối được server " + _serverUrl + " (đã chạy chay_server.bat chưa?)", null);
            }
            catch (TaskCanceledException)
            {
                throw new ApiException(0, "Server không phản hồi (quá thời gian chờ)", null);
            }

            string text = await res.Content.ReadAsStringAsync();
            JsonObject json;
            try
            {
                json = string.IsNullOrWhiteSpace(text) ? new JsonObject()
                     : JsonNode.Parse(text) as JsonObject ?? new JsonObject { ["data"] = JsonNode.Parse(text) };
            }
            catch (JsonException)
            {
                json = new JsonObject { ["message"] = text };
            }

            if (!res.IsSuccessStatusCode)
            {
                string msg = json["message"]?.ToString() ?? ("Lỗi " + (int)res.StatusCode);
                int? tries = json["pinTriesRemaining"] is JsonValue v && v.TryGetValue(out int t) ? t : null;
                throw new ApiException((int)res.StatusCode, msg, tries);
            }
            return json;
        }

        private string Sign(long ts, string method, string path, byte[] body)
        {
            string bodyHash = Convert.ToHexString(SHA256.HashData(body)); // HEX in hoa – khớp server
            string canonical = ts + "\n" + method.ToUpperInvariant() + "\n" + path + "\n" + bodyHash;
            using var hmac = new HMACSHA256(_secret);
            return Convert.ToBase64String(hmac.ComputeHash(Encoding.UTF8.GetBytes(canonical)));
        }
    }

    /// <summary>Lỗi server trả về: thông báo + số lần nhập PIN còn lại (nếu có).</summary>
    public class ApiException : Exception
    {
        public int Status { get; }
        public int? PinTriesRemaining { get; }

        public ApiException(int status, string message, int? tries) : base(message)
        {
            Status = status;
            PinTriesRemaining = tries;
        }

        public string ThongBao => PinTriesRemaining.HasValue ? Message + " (còn " + PinTriesRemaining + " lần)" : Message;
    }
}
