package gridlock.rtgs;

import java.util.List;

// released = queued payments that settled because of this one, in order
public record SubmitResult(String paymentId, PaymentStatus status, String reason, List<String> released) {
    static SubmitResult rejected(String id, String reason) {
        return new SubmitResult(id, PaymentStatus.REJECTED, reason, List.of());
    }
}
