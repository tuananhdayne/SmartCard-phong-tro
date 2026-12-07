package com.example.QLPT.TheThongMinh.KetNoiThe;

import lombok.Getter;

/** Lỗi khi làm việc với Card Bridge / thẻ (sai PIN, thẻ khóa, bridge offline, sai thẻ...). */
@Getter
public class CardBridgeException extends RuntimeException {

    private final int httpStatus;
    private final String sw;
    private final Integer pinTriesRemaining;

    public CardBridgeException(int httpStatus, String message, String sw, Integer pinTriesRemaining) {
        super(message);
        this.httpStatus = httpStatus;
        this.sw = sw;
        this.pinTriesRemaining = pinTriesRemaining;
    }

    public CardBridgeException(int httpStatus, String message) {
        this(httpStatus, message, null, null);
    }
}
