package have.approval;

import have.common.code.DeliveryState;

public final class OutboxEvent {

    private final Long eventId;
    private final long certificateId;
    private final DeliveryState deliveryState;
    private final int retryCount;

    public OutboxEvent(Long eventId, long certificateId, DeliveryState deliveryState, int retryCount) {
        this.eventId = eventId;
        this.certificateId = certificateId;
        this.deliveryState = deliveryState;
        this.retryCount = retryCount;
    }

    public Long getEventId() {
        return eventId;
    }

    public long getCertificateId() {
        return certificateId;
    }

    public DeliveryState getDeliveryState() {
        return deliveryState;
    }

    public int getRetryCount() {
        return retryCount;
    }
}
