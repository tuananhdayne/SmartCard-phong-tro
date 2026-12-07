package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Enity.CardTransaction;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.CardTransactionRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.TheThongMinh.BaoMat.CardKeyStore;
import com.example.QLPT.TheThongMinh.BaoMat.CardSecureChannel;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.security.KeyPair;
import java.security.PublicKey;
import java.security.Signature;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Luồng ví: OTP bắt buộc, lệnh ký bằng khóa server RIÊNG của thẻ theo nonce chip, biên lai do chip ký RSA,
 * sai PIN không mất mã, máy đầu cuối authorize -> receipt.
 */
class CardWalletServiceTest {

    private static final String NONCE = "00112233445566778899AABBCCDDEEFF";
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private KeyPair cardKeys;    // giả lập khóa trong chip
    private KeyPair serverKeys;  // khóa server riêng của thẻ
    private int counter;

    private CardOtpService otp;
    private CardGatewayService gateway;
    private SmartCardRepository cards;
    private CardTransactionRepository txs;
    private CardCrypto crypto;
    private CardBridgeClient bridge;
    private CardWalletService wallet;
    private SmartCard card;
    private final ObjectMapper om = new ObjectMapper();

    @BeforeEach
    void setUp() {
        otp = new CardOtpService(mock(FcmNotificationService.class));
        gateway = mock(CardGatewayService.class);
        cards = mock(SmartCardRepository.class);
        txs = mock(CardTransactionRepository.class);
        crypto = new CardCrypto();
        bridge = mock(CardBridgeClient.class);
        cardKeys = crypto.newServerKeyPair();
        serverKeys = crypto.newServerKeyPair();
        CardKeyStore keyStore = mock(CardKeyStore.class);
        when(keyStore.privateKey(anyString())).thenReturn(serverKeys.getPrivate());
        when(bridge.challenge(anyString())).thenReturn(om.createObjectNode().put("nonceHex", NONCE));
        wallet = new CardWalletService(otp, gateway, cards, txs, crypto, bridge, new CardSecureChannel(bridge, keyStore, crypto));

        User tenant = User.builder().id(10L).fcmToken("tok").build();
        card = SmartCard.builder().id(1L).cardUid("ABCDEF0123456789").holderName("Nguyen Van A")
                .roomNumber("101").tenant(tenant).status(Enum.CardStatus.ACTIVE)
                .publicKeyModulus(CardCrypto.modulusHex(cardKeys.getPublic()))
                .publicKeyExponent(CardCrypto.exponentHex(cardKeys.getPublic())).build();
        when(cards.findById(1L)).thenReturn(Optional.of(card));
        when(cards.findByCardUid("ABCDEF0123456789")).thenReturn(Optional.of(card));
        when(txs.save(any())).thenAnswer(inv -> {
            CardTransaction t = inv.getArgument(0);
            t.setId(99L);
            return t;
        });
    }

    /** Biên lai chip: SHA256withRSA_cardPriv( nonce || INS || amount || balance || txCounter ) – giống applet. */
    private String receiptSig(String nonce, byte ins, int amount, int bal, int txCounter) {
        try {
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initSign(cardKeys.getPrivate());
            s.update(HEX.parseHex(nonce));
            s.update(new byte[]{ins, (byte) (amount >> 8), (byte) amount, (byte) (bal >> 8), (byte) bal,
                    (byte) (txCounter >> 8), (byte) txCounter});
            return HEX.formatHex(s.sign());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private ObjectNode chipResult(byte ins, int bal, int amount) {
        counter++;
        return om.createObjectNode().put("balance", bal).put("txCounter", counter)
                .put("receiptSignatureHex", receiptSig(NONCE, ins, amount, bal, counter));
    }

    /** Chip kiểm chữ ký server: SHA256withRSA_serverPub( nonce || INS || payload ). */
    private boolean chipAccepts(String payloadHex, byte ins, PublicKey serverPub) throws Exception {
        byte[] p = HEX.parseHex(payloadHex);
        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(serverPub);
        v.update(HEX.parseHex(NONCE));
        v.update(ins);
        v.update(p, 0, 2);
        return v.verify(java.util.Arrays.copyOfRange(p, 2, p.length));
    }

    @Test
    void requestOtpDeniedForLockedCard() {
        when(gateway.denyReason(card)).thenReturn("Thẻ đang bị khóa");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> wallet.requestOtp(card, "CREDIT", 100, "x"));
        assertEquals("Thẻ đang bị khóa", e.getMessage());
        assertTrue(otp.activeForTenant(10L).isEmpty());
    }

    @Test
    void landlordCreditNeedsCorrectOtp() throws Exception {
        var res = wallet.requestOtp(card, "CREDIT", 500, "app");
        assertTrue(res.getPushSent());
        String code = otp.activeForTenant(10L).get(0).code();
        String wrong = code.equals("000000") ? "111111" : "000000";

        assertThrows(IllegalArgumentException.class, () -> wallet.executeViaBridge(card, "CREDIT", 500,
                res.getRequestId(), wrong, "2703", null, "landlord@x"));
        // Nạp tiền KHÔNG cần PIN (chip chỉ đòi chữ ký server – ThanhToan.INS_CREDIT), nhưng TRỪ tiền thiếu PIN
        // => chặn ngay ở server, không gửi gì xuống chip
        assertThrows(IllegalArgumentException.class, () -> wallet.executeViaBridge(card, "DEBIT", 500,
                res.getRequestId(), code, null, null, "landlord@x"));
        verifyNoInteractions(bridge);

        when(bridge.credit(eq(card.getCardUid()), eq("2703"), anyString())).thenReturn(chipResult(CardCrypto.INS_CREDIT, 1500, 500));
        var r = wallet.executeViaBridge(card, "CREDIT", 500, res.getRequestId(), code, "2703", "Nạp tháng 11", "landlord@x");
        assertTrue(r.getMacValid());
        assertEquals(1500, r.getBalance());
        assertEquals(1500, card.getLastKnownBalance());

        ArgumentCaptor<CardTransaction> tx = ArgumentCaptor.forClass(CardTransaction.class);
        verify(txs).save(tx.capture());
        assertEquals(Enum.CardTransactionType.CREDIT, tx.getValue().getType());
        assertEquals("landlord@x", tx.getValue().getPerformedBy());

        assertEquals(1, tx.getValue().getChipTxCounter());

        // Payload gửi xuống chip: amount(2) + chữ ký server(128) trên nonce của chip
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(bridge).credit(eq(card.getCardUid()), eq("2703"), payload.capture());
        byte[] p = HEX.parseHex(payload.getValue());
        assertEquals(130, p.length);
        assertEquals(500, ((p[0] & 0xFF) << 8) | (p[1] & 0xFF));
        assertTrue(chipAccepts(payload.getValue(), CardCrypto.INS_CREDIT, serverKeys.getPublic()));
        // Thẻ khác (khóa server khác) và lệnh TRỪ đều không chấp nhận chữ ký này
        assertFalse(chipAccepts(payload.getValue(), CardCrypto.INS_CREDIT, crypto.newServerKeyPair().getPublic()));
        assertFalse(chipAccepts(payload.getValue(), CardCrypto.INS_DEBIT, serverKeys.getPublic()));

        // Mã đã dùng => không dùng lại
        assertThrows(IllegalArgumentException.class, () -> wallet.executeViaBridge(card, "CREDIT", 500,
                res.getRequestId(), code, "2703", null, "landlord@x"));
    }

    @Test
    void debitWrongPinKeepsOtpForRetry() {
        var res = wallet.requestOtp(card, "DEBIT", 200, "app");
        String code = otp.activeForTenant(10L).get(0).code();

        assertThrows(IllegalArgumentException.class, () -> wallet.executeViaBridge(card, "DEBIT", 200,
                res.getRequestId(), code, " ", null, "l")); // thiếu PIN

        when(bridge.debit(eq(card.getCardUid()), eq("1111"), anyString()))
                .thenThrow(new CardBridgeException(422, "Sai PIN", "63C4", 4));
        CardBridgeException e = assertThrows(CardBridgeException.class, () -> wallet.executeViaBridge(card, "DEBIT", 200,
                res.getRequestId(), code, "1111", null, "l"));
        assertEquals(4, e.getPinTriesRemaining());
        verify(txs, never()).save(any());

        when(bridge.debit(eq(card.getCardUid()), eq("2703"), anyString())).thenReturn(chipResult(CardCrypto.INS_DEBIT, 800, 200));
        var ok = wallet.executeViaBridge(card, "DEBIT", 200, res.getRequestId(), code, "2703", null, "l");
        assertTrue(ok.getMacValid());
        assertEquals("DEBIT", ok.getType());
    }

    @Test
    void amountMismatchRejected() {
        var res = wallet.requestOtp(card, "DEBIT", 200, "app");
        String code = otp.activeForTenant(10L).get(0).code();
        assertThrows(IllegalArgumentException.class, () -> wallet.executeViaBridge(card, "DEBIT", 20000,
                res.getRequestId(), code, "2703", null, "l"));
        verifyNoInteractions(bridge);
    }

    @Test
    void forgedReceiptMarkedInvalid() {
        var res = wallet.requestOtp(card, "CREDIT", 100, "app");
        String code = otp.activeForTenant(10L).get(0).code();
        // Bridge bị can thiệp: sửa số dư trên biên lai thật => chữ ký không còn khớp
        ObjectNode real = chipResult(CardCrypto.INS_CREDIT, 100, 100);
        when(bridge.credit(anyString(), anyString(), anyString())).thenReturn(real.put("balance", 30000));
        var r = wallet.executeViaBridge(card, "CREDIT", 100, res.getRequestId(), code, "2703", null, "l");
        assertFalse(r.getMacValid());
        assertTrue(r.getMessage().contains("CẢNH BÁO"));
    }

    @Test
    void terminalFlowAuthorizeThenReceipt() {
        var res = wallet.requestOtpByUid(new CardGatewayDTO.WalletOtpRequest("abcdef0123456789", "CREDIT", 700, "GATE-01"));
        String code = otp.activeForTenant(10L).get(0).code();
        assertTrue(otp.activeForTenant(10L).get(0).source().contains("GATE-01"));

        // Biên lai trước khi nhập OTP => từ chối
        assertThrows(IllegalArgumentException.class, () -> wallet.receipt(
                receipt(res.getRequestId(), 700, CardCrypto.INS_CREDIT, 700)));

        var auth = wallet.authorize(new CardGatewayDTO.WalletAuthorizeRequest(res.getRequestId(), "ABCDEF0123456789", code, NONCE));
        assertEquals(700, auth.getAmount());
        assertEquals(260, auth.getPayloadHex().length());
        assertThrows(IllegalArgumentException.class, () -> wallet.authorize(
                new CardGatewayDTO.WalletAuthorizeRequest(res.getRequestId(), "ABCDEF0123456789", code, null)));

        // Biên lai hỏng định dạng => vẫn ghi để đối soát, macValid=false, không ném lỗi
        var r = wallet.receipt(new CardGatewayDTO.WalletReceiptRequest(res.getRequestId(), 700, "zz-not-hex", "x", 1, null));
        assertFalse(r.getMacValid());
        // Dùng 1 lần
        assertThrows(IllegalArgumentException.class, () -> wallet.receipt(receipt(res.getRequestId(), 700, CardCrypto.INS_CREDIT, 700)));
    }

    @Test
    void terminalReceiptValidAndRetryAfterDbError() {
        var res = wallet.requestOtpByUid(new CardGatewayDTO.WalletOtpRequest("ABCDEF0123456789", "DEBIT", 50, null));
        String code = otp.activeForTenant(10L).get(0).code();
        wallet.authorize(new CardGatewayDTO.WalletAuthorizeRequest(res.getRequestId(), "ABCDEF0123456789", code, NONCE));

        doThrow(new RuntimeException("DB down")).doAnswer(inv -> inv.getArgument(0)).when(txs).save(any());
        var req = receipt(res.getRequestId(), 950, CardCrypto.INS_DEBIT, 50);
        assertThrows(RuntimeException.class, () -> wallet.receipt(req));
        var ok = wallet.receipt(req); // gửi lại được
        assertTrue(ok.getMacValid());
        assertEquals(950, ok.getBalance());
    }

    private CardGatewayDTO.WalletReceiptRequest receipt(String requestId, int bal, byte ins, int amount) {
        return new CardGatewayDTO.WalletReceiptRequest(requestId, bal, null, null, 7,
                receiptSig(NONCE, ins, amount, bal, 7));
    }

    @Test
    void unknownCardUid() {
        when(cards.findByCardUid(anyString())).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> wallet.requestOtpByUid(
                new CardGatewayDTO.WalletOtpRequest("FFFF", "CREDIT", 1, null)));
        assertThrows(IllegalArgumentException.class, () -> wallet.requestOtpByUid(
                new CardGatewayDTO.WalletOtpRequest(" ", "CREDIT", 1, null)));
        assertEquals(List.of(), otp.activeForTenant(10L));
    }

    @Test
    void receiptWithOutOfRangeBalanceOrCounterRejected() {
        for (int bal : new int[]{-1, 30_001}) {
            var req = CardGatewayDTO.WalletReceiptRequest.builder().requestId("x").balance(bal)
                    .receiptSignatureHex("AB").build();
            assertThrows(IllegalArgumentException.class, () -> wallet.receipt(req), "balance=" + bal);
        }
        var badCounter = CardGatewayDTO.WalletReceiptRequest.builder().requestId("x").balance(100)
                .txCounter(70_000).receiptSignatureHex("AB").build();
        assertThrows(IllegalArgumentException.class, () -> wallet.receipt(badCounter));
    }
}
