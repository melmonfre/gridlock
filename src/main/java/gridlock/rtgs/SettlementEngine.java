package gridlock.rtgs;

import gridlock.ledger.Ledger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Gross settlement, strict FIFO per sender: only the head of a queue can settle,
// new payments go to the back even if they would fit. Receiving funds retries the
// receiver queue (and cascades).
// TODO priorities / bypass, sender limits, intraday credit, LSM
public final class SettlementEngine {
    private final Ledger ledger;
    private final Map<String, Deque<Payment>> queues = new HashMap<>();
    private final Set<String> seenIds = new HashSet<>();
    private final Map<String, PaymentStatus> status = new HashMap<>();

    public SettlementEngine(Ledger ledger) {
        this.ledger = ledger;
    }

    public SubmitResult submit(Payment p) {
        if (!seenIds.add(p.id())) return SubmitResult.rejected(p.id(), "DUPLICATE_ID");
        String reason = validate(p);
        if (reason != null) {
            status.put(p.id(), PaymentStatus.REJECTED);
            return SubmitResult.rejected(p.id(), reason);
        }

        Deque<Payment> q = queues.computeIfAbsent(p.from(), k -> new ArrayDeque<>());
        if (!q.isEmpty() || !ledger.canSend(p.from(), p.amount())) {
            q.addLast(p);
            status.put(p.id(), PaymentStatus.QUEUED);
            return new SubmitResult(p.id(), PaymentStatus.QUEUED, null, List.of());
        }

        settle(p);
        List<String> released = new ArrayList<>();
        drainFrom(p.to(), released);
        return new SubmitResult(p.id(), PaymentStatus.SETTLED, null, released);
    }

    private String validate(Payment p) {
        if (p.amount() <= 0) return "NON_POSITIVE_AMOUNT";
        if (p.from().equals(p.to())) return "SELF_PAYMENT";
        if (!ledger.has(p.from()) || p.from().equals(Ledger.ISSUANCE)) return "UNKNOWN_SENDER";
        if (!ledger.has(p.to()) || p.to().equals(Ledger.ISSUANCE)) return "UNKNOWN_RECEIVER";
        return null;
    }

    private void settle(Payment p) {
        ledger.transfer(p.from(), p.to(), p.amount(), p.id());
        status.put(p.id(), PaymentStatus.SETTLED);
    }

    private void drainFrom(String bank, List<String> released) {
        Deque<String> work = new ArrayDeque<>();
        work.add(bank);
        while (!work.isEmpty()) {
            String b = work.poll();
            Deque<Payment> q = queues.get(b);
            if (q == null) continue;
            while (!q.isEmpty() && ledger.canSend(b, q.peekFirst().amount())) {
                Payment head = q.pollFirst();
                settle(head);
                released.add(head.id());
                work.add(head.to());
            }
        }
    }

    public PaymentStatus statusOf(String paymentId) {
        return status.get(paymentId);
    }

    public List<Payment> queueOf(String bank) {
        Deque<Payment> q = queues.get(bank);
        return q == null ? List.of() : List.copyOf(q);
    }

    public int queuedCount() {
        int n = 0;
        for (Deque<Payment> q : queues.values()) n += q.size();
        return n;
    }

    public long queuedValue() {
        long v = 0;
        for (Collection<Payment> q : queues.values()) for (Payment p : q) v = Math.addExact(v, p.amount());
        return v;
    }
}
