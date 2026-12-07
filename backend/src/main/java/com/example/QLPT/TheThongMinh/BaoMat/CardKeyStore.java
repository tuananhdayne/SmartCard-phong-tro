package com.example.QLPT.TheThongMinh.BaoMat;

import com.example.QLPT.Enity.SmartCardKey;
import com.example.QLPT.Repository.SmartCardKeyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.KeyPair;
import java.security.PrivateKey;
import java.util.Optional;

/**
 * Kho khóa server RIÊNG TỪNG THẺ. Mọi thao tác ghi chạy trong giao dịch RIÊNG (REQUIRES_NEW):
 * khóa phải nằm chắc trong DB TRƯỚC khi nạp vào chip, kể cả khi bước cấp thẻ phía sau bị lỗi và rollback.
 */
@Service
@RequiredArgsConstructor
public class CardKeyStore {

    private final SmartCardKeyRepository repository;
    private final CardCrypto crypto;

    @Transactional(readOnly = true)
    public Optional<SmartCardKey> find(String cardUid) {
        return repository.findByCardUid(cardUid);
    }

    /** Lấy cặp khóa của thẻ, chưa có thì sinh mới (mỗi thẻ 1 cặp RSA-1024 riêng). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SmartCardKey getOrCreate(String cardUid) {
        return repository.findByCardUid(cardUid).orElseGet(() -> {
            KeyPair kp = crypto.newServerKeyPair();
            return repository.save(SmartCardKey.builder()
                    .cardUid(cardUid)
                    .serverPublicModulus(CardCrypto.modulusHex(kp.getPublic()))
                    .serverPublicExponent(CardCrypto.exponentHex(kp.getPublic()))
                    .serverPrivateKey(CardCrypto.encodePrivate(kp.getPrivate()))
                    .installed(false)
                    .build());
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markInstalled(String cardUid) {
        repository.findByCardUid(cardUid).ifPresent(k -> {
            k.setInstalled(true);
            repository.save(k);
        });
    }

    @Transactional(readOnly = true)
    public PrivateKey privateKey(String cardUid) {
        SmartCardKey k = repository.findByCardUid(cardUid)
                .orElseThrow(() -> new IllegalStateException("Không có khóa server cho thẻ " + cardUid + " – thẻ chưa được cá nhân hóa"));
        return CardCrypto.decodePrivate(k.getServerPrivateKey());
    }
}
