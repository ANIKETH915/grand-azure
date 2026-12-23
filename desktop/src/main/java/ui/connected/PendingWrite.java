package ui.connected;

import java.util.UUID;

/**
 * Remembers a change whose answer never arrived. Sending the same thing again reuses its request id
 * and reference, so the server can refuse a payment it has already recorded.
 */
final class PendingWrite {
    private String operation, requestId, reference;

    String requestIdFor(String next) {
        if (!next.equals(operation)) {
            operation = next;
            requestId = UUID.randomUUID().toString();
        }
        return requestId;
    }

    String reference() {
        if (reference == null) reference = "GA-" + UUID.randomUUID();
        return reference;
    }

    /** The server accepted or refused it, so the result is no longer in doubt. */
    void settled() {
        operation = requestId = reference = null;
    }
}
