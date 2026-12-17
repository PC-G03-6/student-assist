package ro.studentassist.community.model;

import java.util.Locale;

public enum ConnectionStatus {
    NONE,
    PENDING,
    INCOMING,
    CONNECTED;

    /** Serialized lowercase value expected by the frontend API contract. */
    public String toApiValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
