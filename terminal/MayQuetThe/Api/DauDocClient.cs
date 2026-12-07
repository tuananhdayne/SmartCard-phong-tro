using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace MayQuetThe.Api
{
    /// <summary>
    /// GỌI THẲNG ĐẦU ĐỌC của cây (Card Bridge :8088, cùng máy): dò khe thẻ, đẩy thẻ ra, và khi MẤT SERVER thì xác nhận PIN.
    /// Mỗi request ký HMAC-SHA256 (timestamp ‖ METHOD ‖ path ‖ SHA256_HEX(body)) bằng secret của cây – đầu đọc
    /// từ chối request không có chữ ký. Khóa này chỉ gọi được lệnh chip TỰ KIỂM (PIN, cờ ủy quyền offline).
    /// </summary>
    public class DauDocClient
    {
        private static readonly HttpClient Http = new HttpClient { Timeout = TimeSpan.FromSeconds(4) };
        private readonly string _url;
        private readonly string _id;
        private readonly byte[] _secret;

        public DauDocClient(string url, string terminalId, string secret)
        {
            _url = url.TrimEnd('/');
            _id = terminalId;
            _secret = Encoding.UTF8.GetBytes(secret);
        }

        /// <summary>cardPresent, cardUid, cardState (BLANK/PERSONALIZED), insertSeq.</summary>
        public Task<JsonObject> TrangThaiAsync() => GuiAsync("/bridge/status", new JsonObject());

        /// <summary>Chip tự kiểm PIN (sai trừ lượt, thẻ khóa => từ chối). Không đọc thông tin.</summary>
        public Task<JsonObject> XacNhanPinAsync(string cardUid, string pin) =>
            GuiAsync("/bridge/card/pin/verify", new JsonObject { ["expectedCardUid"] = cardUid, ["pin"] = pin });

        public Task<JsonObject> DayTheRaAsync() => GuiAsync("/bridge/reader/eject", new JsonObject());

        /// <summary>Chip kiểm PIN rồi giải mã: infoText, imageHex, balance (chỉ dùng khi người thuê ủy quyền xem thông tin offline).</summary>
        public Task<JsonObject> DocChipAsync(string cardUid, string pin) =>
            GuiAsync("/bridge/card/read", new JsonObject { ["expectedCardUid"] = cardUid, ["pin"] = pin, ["includeImage"] = true });

        /// <summary>Chip kiểm PIN rồi trả vùng offline server đã ghi: cờ ủy quyền || số tủ || hóa đơn chờ trả (offlineHex).</summary>
        public Task<JsonObject> DocVungOfflineAsync(string cardUid, string pin) =>
            GuiAsync("/bridge/card/offline/get", new JsonObject { ["expectedCardUid"] = cardUid, ["pin"] = pin });

        /// <summary>Trả bằng PIN (chip chỉ cho khi có cờ ủy quyền thanh toán): balance, txCounter, nonceHex, receiptSignatureHex.</summary>
        public Task<JsonObject> TraBangPinAsync(string cardUid, string pin, int amount) =>
            GuiAsync("/bridge/card/pay-pin", new JsonObject { ["expectedCardUid"] = cardUid, ["pin"] = pin, ["amount"] = amount.ToString() });

        /// <summary>Đổi PIN ngay trên chip (chip kiểm PIN cũ).</summary>
        public Task<JsonObject> DoiPinAsync(string cardUid, string pinCu, string pinMoi) =>
            GuiAsync("/bridge/card/pin/change", new JsonObject { ["expectedCardUid"] = cardUid, ["oldPin"] = pinCu, ["newPin"] = pinMoi });

        private async Task<JsonObject> GuiAsync(string path, JsonObject body)
        {
            HttpResponseMessage res;
            byte[] bytes = Encoding.UTF8.GetBytes(body.ToJsonString());
            long ts = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
            string canonical = ts + "\nPOST\n" + path + "\n" + Convert.ToHexString(SHA256.HashData(bytes));
            string sig;
            using (var hmac = new HMACSHA256(_secret)) sig = Convert.ToBase64String(hmac.ComputeHash(Encoding.UTF8.GetBytes(canonical)));
            using var req = new HttpRequestMessage(HttpMethod.Post, _url + path) { Content = new ByteArrayContent(bytes) };
            req.Content.Headers.ContentType = new System.Net.Http.Headers.MediaTypeHeaderValue("application/json") { CharSet = "utf-8" };
            req.Headers.Add("X-Gateway-Id", _id);
            req.Headers.Add("X-Gateway-Timestamp", ts.ToString());
            req.Headers.Add("X-Gateway-Signature", sig);
            try
            {
                res = await Http.SendAsync(req);
            }
            catch (HttpRequestException)
            {
                throw new ApiException(0, "Không kết nối được đầu đọc " + _url + " (đã bật chay_may_quet.bat chưa?)", null);
            }
            catch (TaskCanceledException)
            {
                throw new ApiException(0, "Đầu đọc không phản hồi", null);
            }
            string text = await res.Content.ReadAsStringAsync();
            JsonObject json;
            try
            {
                json = JsonNode.Parse(string.IsNullOrWhiteSpace(text) ? "{}" : text) as JsonObject ?? new JsonObject();
            }
            catch (JsonException)
            {
                json = new JsonObject { ["message"] = text };
            }
            if (!res.IsSuccessStatusCode)
            {
                int? tries = json["pinTriesRemaining"] is JsonValue v && v.TryGetValue(out int t) ? t : null;
                // Status khác 0: chip / đầu đọc trả lỗi (sai PIN, thẻ khóa…), không phải mất kết nối
                throw new ApiException((int)res.StatusCode, json["message"]?.ToString() ?? "Lỗi đầu đọc " + (int)res.StatusCode, tries);
            }
            return json;
        }
    }
}
