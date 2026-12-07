package main;

import applet.Config;
import applet.MainApplet;
import com.licel.jcardsim.smartcardio.CardSimulator;
import com.licel.jcardsim.utils.AIDUtil;
import javacard.framework.AID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử các nhánh lỗi và điều kiện biên của applet trên jCardSim (A01-A24).
 */
class CardEdgeCaseTest {

    private static final AID APPLET_AID = AIDUtil.create("F000000001");
    private static final byte[] PIN = "2703".getBytes(StandardCharsets.US_ASCII);

    static final class Card {
        final CardSimulator sim = new CardSimulator();
        final KeyPair server;
        final PublicKey cardPub;

        Card() throws Exception {
            sim.installApplet(APPLET_AID, MainApplet.class);
            sim.selectApplet(APPLET_AID);
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(1024);
            server = g.generateKeyPair();
            byte[] mod = send(Config.INS_GET_PUB_MOD, null, 256).getData();
            byte[] exp = send(Config.INS_GET_PUB_EXP, null, 16).getData();
            cardPub = KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(new BigInteger(1, mod), new BigInteger(1, exp)));
        }

        ResponseAPDU send(byte ins, byte[] data, int le) {
            CommandAPDU c = data == null ? new CommandAPDU(0, ins, 0, 0, le) : new CommandAPDU(0, ins, 0, 0, data, le);
            return sim.transmitCommand(c);
        }

        int personalize() {
            RSAPublicKey pk = (RSAPublicKey) server.getPublic();
            byte[] mod = strip(pk.getModulus().toByteArray());
            byte[] exp = strip(pk.getPublicExponent().toByteArray());
            return send(Config.INS_SET_SERVER_KEY, concat(mod, exp), 0).getSW();
        }

        byte[] nonce() {
            ResponseAPDU r = send(Config.INS_GET_CHALLENGE, null, 16);
            assertEquals(0x9000, r.getSW());
            return r.getData();
        }

        byte[] signed(KeyPair signer, byte[] nonce, byte ins, byte[] payload) throws Exception {
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initSign(signer.getPrivate());
            s.update(nonce);
            s.update(ins);
            s.update(payload);
            return concat(payload, s.sign());
        }

        int verifyPin(byte[] pin) {
            return send(Config.INS_VERIFY_PIN, pin, 0).getSW();
        }
    }

    private Card a;

    @BeforeEach
    void setUp() throws Exception {
        a = new Card();
    }

    @Test
    void a01_unsupportedClaReturns6E00() {
        ResponseAPDU r = a.sim.transmitCommand(new CommandAPDU(0x80, Config.INS_GET_STATUS, 0, 0, 4));
        assertEquals(0x6E00, r.getSW());
    }

    @Test
    void a02_unsupportedInsReturns6D00() {
        assertEquals(0x6D00, a.send((byte) 0x99, null, 0).getSW());
    }

    @Test
    void a03_getStatusOnBlankCardWithoutPin() {
        ResponseAPDU r = a.send(Config.INS_GET_STATUS, null, 4);
        assertEquals(0x9000, r.getSW());
        byte[] d = r.getData();
        assertEquals(4, d.length);
        assertEquals(Config.STATE_BLANK, d[0]);
        assertEquals(5, d[1] & 0xFF);
        assertEquals(0, u16(d, 2));
    }

    @Test
    void a04_verifyPinTooShortDoesNotDecrementTries() {
        assertEquals(0x9000, a.personalize());
        assertEquals(0x6700, a.verifyPin("123".getBytes(StandardCharsets.US_ASCII)));
        ResponseAPDU tries = a.send(Config.INS_GET_TRIES, null, 1);
        assertEquals(0x9000, tries.getSW());
        assertEquals(5, tries.getData()[0] & 0xFF);
    }

    @Test
    void a05_verifyPinTooLongDoesNotDecrementTries() {
        assertEquals(0x9000, a.personalize());
        assertEquals(0x6700, a.verifyPin("123456789".getBytes(StandardCharsets.US_ASCII)));
        ResponseAPDU tries = a.send(Config.INS_GET_TRIES, null, 1);
        assertEquals(0x9000, tries.getSW());
        assertEquals(5, tries.getData()[0] & 0xFF);
    }

    @Test
    void a06_correctPinResetsTriesAfterWrongAttempts() {
        assertEquals(0x9000, a.personalize());
        byte[] wrong = "0000".getBytes(StandardCharsets.US_ASCII);
        assertEquals(0x63C4, a.verifyPin(wrong));
        assertEquals(0x63C3, a.verifyPin(wrong));
        assertEquals(0x9000, a.verifyPin(PIN));
        ResponseAPDU tries = a.send(Config.INS_GET_TRIES, null, 1);
        assertEquals(0x9000, tries.getSW());
        assertEquals(5, tries.getData()[0] & 0xFF);
    }

    @Test
    void a07_changePinInvalidLengthKeepsOldPin() {
        assertEquals(0x9000, a.personalize());
        assertEquals(0x9000, a.verifyPin(PIN));
        assertEquals(0x6700, a.send(Config.INS_CHANGE_PIN, "123".getBytes(StandardCharsets.US_ASCII), 0).getSW());
        assertEquals(0x6700, a.send(Config.INS_CHANGE_PIN, "123456789".getBytes(StandardCharsets.US_ASCII), 0).getSW());
        a.sim.reset();
        a.sim.selectApplet(APPLET_AID);
        assertEquals(0x9000, a.verifyPin(PIN));
    }

    @Test
    void a08_deselectClearsPinValidationState() {
        assertEquals(0x9000, a.personalize());
        assertEquals(0x9000, a.verifyPin(PIN));
        a.sim.reset();
        a.sim.selectApplet(APPLET_AID);
        assertEquals(0x6986, a.send(Config.INS_GET_BALANCE, null, 2).getSW());
    }

    @Test
    void a09_readCommandsWithoutPinReturn6986() {
        assertEquals(0x9000, a.personalize());
        assertEquals(0x6986, a.send(Config.INS_GET_INFO, null, 240).getSW());
        assertEquals(0x6986, a.send(Config.INS_GET_BALANCE, null, 2).getSW());
        assertEquals(0x6986, a.send(Config.INS_GET_OFFLINE, null, Config.OFFLINE_MAX).getSW());
    }

    @Test
    void a10_creditReplayRejected() throws Exception {
        assertEquals(0x9000, a.personalize());
        byte[] n = a.nonce();
        byte[] cmd = a.signed(a.server, n, Config.INS_CREDIT, amountBytes(1000));
        assertEquals(0x9000, a.send(Config.INS_CREDIT, cmd, 256).getSW());

        int sw2 = a.send(Config.INS_CREDIT, cmd, 256).getSW();
        assertTrue(sw2 == 0x6A88 || sw2 == 0x6988, "Replay CREDIT must return 6A88 or 6988, got 0x" + Integer.toHexString(sw2));
        assertEquals(1000, readBalance(a));
    }

    @Test
    void a11_creditInvalidAmountsRejected() throws Exception {
        assertEquals(0x9000, a.personalize());
        int[] invalidAmounts = new int[]{0, 0xFFFF, 30001};
        for (int amt : invalidAmounts) {
            byte[] n = a.nonce();
            byte[] cmd = a.signed(a.server, n, Config.INS_CREDIT, amountBytes(amt));
            assertEquals(0x6A80, a.send(Config.INS_CREDIT, cmd, 256).getSW());
        }
        assertEquals(0, readBalance(a));
    }

    @Test
    void a12_creditExceedingMaxBalanceRejected() throws Exception {
        assertEquals(0x9000, a.personalize());
        credit(a, 29000);
        int txBefore = u16(a.send(Config.INS_GET_STATUS, null, 4).getData(), 2);

        byte[] n = a.nonce();
        assertEquals(0x6A84, a.send(Config.INS_CREDIT, a.signed(a.server, n, Config.INS_CREDIT, amountBytes(1001)), 256).getSW());
        assertEquals(29000, readBalance(a));
        assertEquals(txBefore, u16(a.send(Config.INS_GET_STATUS, null, 4).getData(), 2));
    }

    @Test
    void a13_creditExactMaxBalanceSucceeds() throws Exception {
        assertEquals(0x9000, a.personalize());
        credit(a, 29000);

        byte[] n = a.nonce();
        ResponseAPDU r = a.send(Config.INS_CREDIT, a.signed(a.server, n, Config.INS_CREDIT, amountBytes(1000)), 256);
        assertEquals(0x9000, r.getSW());
        assertEquals(30000, u16(r.getData(), 0));
        assertEquals(30000, readBalance(a));
    }

    @Test
    void a14_payOfflineInsufficientBalanceRejected() throws Exception {
        assertEquals(0x9000, a.personalize());
        credit(a, 500);
        assertEquals(0x9000, a.verifyPin(PIN));

        byte[] n = a.nonce();
        assertEquals(0x6985, a.send(Config.INS_PAY_OFFLINE, a.signed(a.server, n, Config.INS_PAY_OFFLINE, amountBytes(600)), 256).getSW());
        assertEquals(500, readBalance(a));
    }

    @Test
    void a15_payOfflineConsumesPinAfterOneTransaction() throws Exception {
        assertEquals(0x9000, a.personalize());
        credit(a, 1000);
        assertEquals(0x9000, a.verifyPin(PIN));

        byte[] n1 = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_PAY_OFFLINE, a.signed(a.server, n1, Config.INS_PAY_OFFLINE, amountBytes(200)), 256).getSW());

        byte[] n2 = a.nonce();
        assertEquals(0x6986, a.send(Config.INS_PAY_OFFLINE, a.signed(a.server, n2, Config.INS_PAY_OFFLINE, amountBytes(100)), 256).getSW());
    }

    @Test
    void a16_creditWithInvalidPayloadLengthRejected() throws Exception {
        assertEquals(0x9000, a.personalize());
        byte[] n = a.nonce();
        byte[] cmd = a.signed(a.server, n, Config.INS_CREDIT, new byte[]{0x00, 0x01, 0x02});
        assertEquals(0x6700, a.send(Config.INS_CREDIT, cmd, 256).getSW());
    }

    @Test
    void a17_txCounterIncrementsByOnePerTransaction() throws Exception {
        assertEquals(0x9000, a.personalize());
        assertEquals(0, u16(a.send(Config.INS_GET_STATUS, null, 4).getData(), 2));

        ResponseAPDU r1 = credit(a, 1000);
        assertEquals(1, u16(r1.getData(), 2));
        assertEquals(1, u16(a.send(Config.INS_GET_STATUS, null, 4).getData(), 2));

        assertEquals(0x9000, a.verifyPin(PIN));
        byte[] n2 = a.nonce();
        ResponseAPDU r2 = a.send(Config.INS_PAY_OFFLINE, a.signed(a.server, n2, Config.INS_PAY_OFFLINE, amountBytes(300)), 256);
        assertEquals(0x9000, r2.getSW());
        assertEquals(2, u16(r2.getData(), 2));
        assertEquals(2, u16(a.send(Config.INS_GET_STATUS, null, 4).getData(), 2));

        ResponseAPDU r3 = credit(a, 200);
        assertEquals(3, u16(r3.getData(), 2));
        assertEquals(3, u16(a.send(Config.INS_GET_STATUS, null, 4).getData(), 2));
    }

    @Test
    void a18_creditReceiptSignatureValidAndDetectsTampering() throws Exception {
        assertEquals(0x9000, a.personalize());
        byte[] n = a.nonce();
        byte[] amt = amountBytes(1000);
        ResponseAPDU r = a.send(Config.INS_CREDIT, a.signed(a.server, n, Config.INS_CREDIT, amt), 256);
        assertEquals(0x9000, r.getSW());

        byte[] d = r.getData();
        byte[] sig = Arrays.copyOfRange(d, 4, d.length);

        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(a.cardPub);
        v.update(n);
        v.update(Config.INS_CREDIT);
        v.update(amt);
        v.update(d[0]);
        v.update(d[1]);
        v.update(d[2]);
        v.update(d[3]);
        assertTrue(v.verify(sig));

        Signature vTampered = Signature.getInstance("SHA256withRSA");
        vTampered.initVerify(a.cardPub);
        vTampered.update(n);
        vTampered.update(Config.INS_CREDIT);
        vTampered.update(amt);
        vTampered.update((byte) (d[0] ^ 0x01));
        vTampered.update(d[1]);
        vTampered.update(d[2]);
        vTampered.update(d[3]);
        assertFalse(vTampered.verify(sig));
    }

    @Test
    void a19_lockedCardRejectsCorrectPinWithoutDecrementingTries() throws Exception {
        assertEquals(0x9000, a.personalize());
        byte[] n = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_LOCK_CARD, a.signed(a.server, n, Config.INS_LOCK_CARD, new byte[0]), 0).getSW());

        assertEquals(0x6984, a.verifyPin(PIN));
        ResponseAPDU tries = a.send(Config.INS_GET_TRIES, null, 1);
        assertEquals(0x9000, tries.getSW());
        assertEquals(5, tries.getData()[0] & 0xFF);
    }

    @Test
    void a20_unblockPinUnlocksCardToPersonalized() throws Exception {
        assertEquals(0x9000, a.personalize());
        byte[] nLock = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_LOCK_CARD, a.signed(a.server, nLock, Config.INS_LOCK_CARD, new byte[0]), 0).getSW());

        byte[] nUnblock = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_UNBLOCK_PIN, a.signed(a.server, nUnblock, Config.INS_UNBLOCK_PIN, new byte[0]), 0).getSW());
        assertEquals(0x9000, a.verifyPin(PIN));

        ResponseAPDU st = a.send(Config.INS_GET_STATUS, null, 4);
        assertEquals(0x9000, st.getSW());
        assertEquals(Config.STATE_PERSONALIZED, st.getData()[0]);
    }

    @Test
    void a21_payPinWithoutOfflineFlagRejected() throws Exception {
        assertEquals(0x9000, a.personalize());
        credit(a, 1000);

        byte[] offlineData = new byte[]{(byte) (Config.OFFLINE_FLAG_GATE | Config.OFFLINE_FLAG_LOCKER), 2, 'A', '1'};
        byte[] n = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_SET_OFFLINE, a.signed(a.server, n, Config.INS_SET_OFFLINE, offlineData), 0).getSW());

        assertEquals(0x9000, a.verifyPin(PIN));
        assertEquals(0x6982, a.send(Config.INS_PAY_PIN, amountBytes(100), 256).getSW());
        assertEquals(1000, readBalance(a));
    }

    @Test
    void a22_payPinWithOfflineFlagSucceedsAndSignsReceipt() throws Exception {
        assertEquals(0x9000, a.personalize());
        credit(a, 1000);

        byte[] offlineData = new byte[]{(byte) (Config.OFFLINE_FLAG_GATE | Config.OFFLINE_FLAG_PAY_PIN), 2, 'A', '1'};
        byte[] n = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_SET_OFFLINE, a.signed(a.server, n, Config.INS_SET_OFFLINE, offlineData), 0).getSW());

        assertEquals(0x9000, a.verifyPin(PIN));
        byte[] amt = amountBytes(100);
        ResponseAPDU r = a.send(Config.INS_PAY_PIN, amt, 256);
        assertEquals(0x9000, r.getSW());

        byte[] d = r.getData();
        assertEquals(900, u16(d, 0));
        byte[] offlineNonce = Arrays.copyOfRange(d, 4, 4 + Config.NONCE_LEN);
        byte[] sig = Arrays.copyOfRange(d, 4 + Config.NONCE_LEN, d.length);

        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(a.cardPub);
        v.update(offlineNonce);
        v.update(Config.INS_PAY_PIN);
        v.update(amt);
        v.update(d[0]);
        v.update(d[1]);
        v.update(d[2]);
        v.update(d[3]);
        assertTrue(v.verify(sig));
    }

    @Test
    void a23_setOfflineOverMaxLengthRejected() throws Exception {
        assertEquals(0x9000, a.personalize());
        byte[] initialOffline = new byte[]{Config.OFFLINE_FLAG_GATE, 1, 'P'};
        byte[] n1 = a.nonce();
        assertEquals(0x9000, a.send(Config.INS_SET_OFFLINE, a.signed(a.server, n1, Config.INS_SET_OFFLINE, initialOffline), 0).getSW());

        byte[] oversized = new byte[Config.OFFLINE_MAX + 1];
        Arrays.fill(oversized, (byte) 0x55);
        byte[] n2 = a.nonce();
        int sw = a.send(Config.INS_SET_OFFLINE, a.signed(a.server, n2, Config.INS_SET_OFFLINE, oversized), 0).getSW();
        assertNotEquals(0x9000, sw);

        assertEquals(0x9000, a.verifyPin(PIN));
        ResponseAPDU got = a.send(Config.INS_GET_OFFLINE, null, Config.OFFLINE_MAX);
        assertEquals(0x9000, got.getSW());
        assertArrayEquals(initialOffline, got.getData());
    }

    @Test
    void a24_oldNonceInvalidatedByNewNonce() throws Exception {
        assertEquals(0x9000, a.personalize());
        byte[] oldNonce = a.nonce();
        byte[] newNonce = a.nonce();
        assertFalse(Arrays.equals(oldNonce, newNonce));

        byte[] cmdWithOldNonce = a.signed(a.server, oldNonce, Config.INS_CREDIT, amountBytes(100));
        assertEquals(0x6988, a.send(Config.INS_CREDIT, cmdWithOldNonce, 256).getSW());
    }

    @Test
    void a25_verifyPinWithLettersRejectedWithoutDecrementingTries() {
        assertEquals(0x9000, a.personalize());
        assertEquals(0x6A80, a.verifyPin("12ab".getBytes(StandardCharsets.US_ASCII)));
        ResponseAPDU tries = a.send(Config.INS_GET_TRIES, null, 1);
        assertEquals(5, tries.getData()[0] & 0xFF);
        assertEquals(0x9000, a.verifyPin(PIN));
    }

    private static ResponseAPDU credit(Card c, int amount) throws Exception {
        byte[] n = c.nonce();
        ResponseAPDU r = c.send(Config.INS_CREDIT, c.signed(c.server, n, Config.INS_CREDIT, amountBytes(amount)), 256);
        assertEquals(0x9000, r.getSW());
        return r;
    }

    private static int readBalance(Card c) {
        assertEquals(0x9000, c.verifyPin(PIN));
        ResponseAPDU r = c.send(Config.INS_GET_BALANCE, null, 2);
        assertEquals(0x9000, r.getSW());
        return u16(r.getData(), 0);
    }

    private static byte[] amountBytes(int amount) {
        return new byte[]{(byte) ((amount >> 8) & 0xFF), (byte) (amount & 0xFF)};
    }

    private static int u16(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    private static byte[] strip(byte[] b) {
        int i = 0;
        while (i < b.length - 1 && b[i] == 0) i++;
        return Arrays.copyOfRange(b, i, b.length);
    }

    private static byte[] concat(byte[] x, byte[] y) {
        byte[] o = Arrays.copyOf(x, x.length + y.length);
        System.arraycopy(y, 0, o, x.length, y.length);
        return o;
    }
}
