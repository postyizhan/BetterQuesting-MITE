package com.github.postyizhan.betterquesting.network.standard;

public enum CheckboxStatus {
    CHECKED(0),
    DUPLICATE(1),
    FORBIDDEN(2),
    UNKNOWN_TASK(3),
    NOT_CLICKABLE(4),
    ALREADY_COMPLETED(5),
    RATE_LIMITED(6),
    INVALID_REQUEST(7),
    SAVE_FAILED(8),
    UNAVAILABLE(9),
    OPERATION_REJECTED(10),
    SAVE_PENDING(11);

    private final int code;

    CheckboxStatus(int code) {
        this.code = code;
    }

    int code() {
        return code;
    }

    static CheckboxStatus fromCode(int code) {
        for (CheckboxStatus status : values()) {
            if (status.code == code) return status;
        }
        return null;
    }
}
