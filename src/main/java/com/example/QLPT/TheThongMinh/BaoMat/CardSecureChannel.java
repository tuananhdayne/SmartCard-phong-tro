package com.example.QLPT.TheThongMinh.BaoMat;

import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.Enity.SmartCardKey;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * KÊNH BẢO MẬT SERVER <-> CHIP (qua Card Bridge).
 *
 * Mỗi lệnh nhạy cảm đi theo 3 bước, giữ khóa (lock) suốt quá trình để các request song song
 * không xin nonce chồng lên nhau trên cùng 1 đầu đọc:
 *     1. bridge xin nonce từ chip  ->  2. server ký bằng private key RIÊNG của thẻ  ->  3. bridge gửi lệnh
 * Bridge không có khóa nào nên không thể tự tạo / sửa / phát lại lệnh.
 */
@Component
@RequiredArgsConstructor
public class CardSecureChannel {

    private final CardBridgeClient bridge;
    private final CardKeyStore keys;
    private final CardCrypto crypto;

    /** 1 đầu đọc = 1 luồng thao tác chip tại 1 thời điểm (ReentrantLock: gọi lồng nhau vẫn được). */
    private final ReentrantLock lock = new ReentrantLock(true);

    public <T> T exclusive(Supplier<T> action) {
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Cá nhân hóa: thẻ trắng => sinh cặp khóa server riêng, LƯU DB trước, rồi nạp public key vào chip.
     * Thẻ đã cá nhân hóa mà server không có khóa => không phải thẻ của hệ thống (hoặc dữ liệu khóa đã xóa).
     */
    public void personalize(String uid) {
        exclusive(() -> {
            String state = bridge.cardStatus(uid).path("state").asText("");
            SmartCardKey key = keys.find(uid).orElse(null);
            if ("BLANK".equals(state)) {
                key = keys.getOrCreate(uid);
                bridge.setServerKey(uid, key.getServerPublicModulus(), key.getServerPublicExponent());
                keys.markInstalled(uid);
            } else if ("PERSONALIZED".equals(state)) {
                if (key == null) {
                    throw new IllegalArgumentException("Thẻ " + uid + " đã được cá nhân hóa nhưng hệ thống không có khóa của thẻ này. "
                            + "Hãy dùng thẻ trắng mới");
                }
                if (!Boolean.TRUE.equals(key.getInstalled())) keys.markInstalled(uid);
            } else {
                throw new IllegalArgumentException("Không đọc được trạng thái thẻ " + uid);
            }
            return null;
        });
    }

    /** Lệnh quản trị không có dữ liệu (mở phiên Admin, mở khóa / đặt lại PIN). */
    public <T> T admin(String uid, byte ins, Function<String, T> sendToBridge) {
        return exclusive(() -> sendToBridge.apply(sign(uid, ins, new byte[0]).payloadHex()));
    }

    /** Lệnh quản trị có dữ liệu đi kèm (VD: PIN mới) – dữ liệu nằm trong phần được ký, không sửa được dọc đường. */
    public <T> T admin(String uid, byte ins, byte[] data, Function<String, T> sendToBridge) {
        return exclusive(() -> sendToBridge.apply(sign(uid, ins, data).payloadHex()));
    }

    /** Nạp / trừ tiền. Hàm gửi nhận (payloadHex, nonceHex) – nonce dùng để kiểm biên lai chip ký. */
    public <T> T wallet(String uid, byte ins, int amount, BiFunction<String, String, T> sendToBridge) {
        return exclusive(() -> {
            Signed s = sign(uid, ins, CardCrypto.amountBytes(amount));
            return sendToBridge.apply(s.payloadHex(), s.nonceHex());
        });
    }

    /** Máy đầu cuối tự xin nonce từ chip rồi gửi lên: server chỉ ký, không gọi bridge. */
    public String signWithNonce(String uid, String nonceHex, byte ins, int amount) {
        if (nonceHex == null || !nonceHex.matches("[0-9a-fA-F]{32}")) {
            throw new IllegalArgumentException("Thiếu nonce 16 byte từ chip");
        }
        return crypto.signCommand(keys.privateKey(uid), nonceHex, ins, CardCrypto.amountBytes(amount));
    }

    private Signed sign(String uid, byte ins, byte[] payload) {
        JsonNode n = bridge.challenge(uid);
        String nonce = n.path("nonceHex").asText(null);
        if (nonce == null || nonce.length() != 32) throw new IllegalStateException("Chip không trả nonce hợp lệ");
        return new Signed(crypto.signCommand(keys.privateKey(uid), nonce, ins, payload), nonce);
    }

    private record Signed(String payloadHex, String nonceHex) { }
}
