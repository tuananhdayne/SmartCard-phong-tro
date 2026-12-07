package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import com.example.QLPT.Enity.CardAccessLog;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.CardAccessLogRepository;
import com.example.QLPT.Repository.ContractRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.TheThongMinh.BaoMat.CardKeyStore;
import com.example.QLPT.TheThongMinh.BaoMat.CardSecureChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Ra vào chỉ cần đúng PIN: sai PIN => từ chối + ghi nhật ký; challenge không cấp nếu chưa kiểm PIN. */
class CardGatewaySwipePinTest {

    private SmartCardRepository cards;
    private CardAccessLogRepository logs;
    private CardBridgeClient bridge;
    private CardGatewayService svc;
    private SmartCard card;

    @BeforeEach
    void setUp() {
        cards = mock(SmartCardRepository.class);
        logs = mock(CardAccessLogRepository.class);
        bridge = mock(CardBridgeClient.class);
        CardCrypto crypto = new CardCrypto();
        svc = new CardGatewayService(cards, logs, mock(ContractRepository.class), crypto, bridge,
                new CardSecureChannel(bridge, mock(CardKeyStore.class), crypto));
        card = SmartCard.builder().id(1L).cardUid("AA11").roomNumber("101").holderName("A")
                .tenant(User.builder().id(10L).build()).status(Enum.CardStatus.ACTIVE).build();
        when(cards.findByCardUid("AA11")).thenReturn(Optional.of(card));
        when(logs.save(any())).thenAnswer(inv -> {
            CardAccessLog l = inv.getArgument(0);
            l.setId(5L);
            return l;
        });
    }

    @Test
    void challengeRequiresPinVerified() {
        var req = CardGatewayDTO.ChallengeRequest.builder().cardUid("AA11").action("DOOR_IN").build();
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> svc.issueChallenge(req));
        assertTrue(e.getMessage().contains("PIN"));
        req.setPinVerified(true);
        assertNotNull(svc.issueChallenge(req).getChallengeHex());
    }

    @Test
    void swipeWithoutPinRejected() {
        assertThrows(IllegalArgumentException.class, () -> svc.swipeViaBridge(card, "DOOR_IN", null, "  ", null));
        verifyNoInteractions(bridge);
    }

    @Test
    void wrongPinDeniedAndLogged() {
        when(bridge.verifyPin("AA11", "0000")).thenThrow(new CardBridgeException(422, "Sai PIN", "63C3", 3));
        var r = svc.swipeViaBridge(card, "LOCKER_OPEN", null, "0000", null);
        assertFalse(r.getGranted());
        assertEquals(3, r.getPinTriesRemaining());
        assertTrue(r.getMessage().contains("còn 3 lần"));
        ArgumentCaptor<CardAccessLog> log = ArgumentCaptor.forClass(CardAccessLog.class);
        verify(logs).save(log.capture());
        assertFalse(log.getValue().getGranted());
        assertEquals(Enum.CardAccessAction.LOCKER_OPEN, log.getValue().getAction());
        verify(bridge, never()).sign(anyString(), anyString()); // không ký challenge khi sai PIN
    }

    @Test
    void blockedPinMessage() {
        when(bridge.verifyPin("AA11", "0000")).thenThrow(new CardBridgeException(422, "Blocked", "6983", 0));
        var r = svc.swipeViaBridge(card, "DOOR_IN", null, "0000", null);
        assertFalse(r.getGranted());
        assertTrue(r.getMessage().contains("khóa PIN"));
    }

    @Test
    void bridgeOfflineIsRealError() {
        when(bridge.verifyPin(anyString(), anyString())).thenThrow(new CardBridgeException(503, "Bridge offline"));
        assertThrows(CardBridgeException.class, () -> svc.swipeViaBridge(card, "DOOR_IN", null, "2703", null));
        verifyNoInteractions(logs);
    }

    @Test
    void reportPinFailedFromTerminal() {
        var r = svc.reportPinFailed(new CardGatewayDTO.PinFailedRequest("aa11", "DOOR_OUT", "GATE-01", null, 2));
        assertFalse(r.getGranted());
        assertEquals(2, r.getPinTriesRemaining());
        verify(logs).save(any());
    }

    @Test
    void invalidAction() {
        assertThrows(IllegalArgumentException.class, () -> svc.swipeViaBridge(card, "FLY", null, "2703", null));
    }
}
