package gridlock.rtgs;

import gridlock.ledger.Ledger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SettlementEngineTest {
    Ledger ledger;
    SettlementEngine rtgs;

    @BeforeEach
    void setUp() {
        ledger = new Ledger();
        for (String b : new String[] {"ALFA", "BETA", "GAMA"}) ledger.open(b);
        rtgs = new SettlementEngine(ledger);
    }

    @Test
    void settlesWhenSenderHasFunds() {
        ledger.issue("ALFA", 1_000, "opening");
        SubmitResult r = rtgs.submit(Payment.normal("p1", "ALFA", "BETA", 600));
        assertEquals(PaymentStatus.SETTLED, r.status());
        assertEquals(400, ledger.balance("ALFA"));
        assertEquals(600, ledger.balance("BETA"));
    }

    @Test
    void queuesWhenSenderLacksFunds() {
        ledger.issue("ALFA", 100, "opening");
        SubmitResult r = rtgs.submit(Payment.normal("p1", "ALFA", "BETA", 600));
        assertEquals(PaymentStatus.QUEUED, r.status());
        assertEquals(100, ledger.balance("ALFA"));
        assertEquals(1, rtgs.queuedCount());
    }

    @Test
    void smallPaymentWaitsBehindQueuedHead() {
        ledger.issue("ALFA", 100, "opening");
        rtgs.submit(Payment.normal("big", "ALFA", "BETA", 600));
        SubmitResult small = rtgs.submit(Payment.normal("small", "ALFA", "BETA", 10));
        assertEquals(PaymentStatus.QUEUED, small.status());
        assertEquals(List.of("big", "small"), rtgs.queueOf("ALFA").stream().map(Payment::id).toList());
    }

    @Test
    void incomingFundsReleaseQueueAndCascade() {
        ledger.issue("GAMA", 1_000, "opening");
        rtgs.submit(Payment.normal("a1", "ALFA", "BETA", 500));
        rtgs.submit(Payment.normal("b1", "BETA", "GAMA", 300));
        SubmitResult r = rtgs.submit(Payment.normal("g1", "GAMA", "ALFA", 500));
        assertEquals(PaymentStatus.SETTLED, r.status());
        assertEquals(List.of("a1", "b1"), r.released());
        assertEquals(0, rtgs.queuedCount());
        assertEquals(0, ledger.balance("ALFA"));
        assertEquals(200, ledger.balance("BETA"));
        assertEquals(800, ledger.balance("GAMA"));
        assertEquals(0, ledger.total());
    }

    @Test
    void rejectsBadPaymentsAndDuplicates() {
        ledger.issue("ALFA", 1_000, "opening");
        assertEquals("NON_POSITIVE_AMOUNT", rtgs.submit(Payment.normal("x1", "ALFA", "BETA", 0)).reason());
        assertEquals("SELF_PAYMENT", rtgs.submit(Payment.normal("x2", "ALFA", "ALFA", 5)).reason());
        assertEquals("UNKNOWN_RECEIVER", rtgs.submit(Payment.normal("x3", "ALFA", "ZETA", 5)).reason());
        assertEquals("UNKNOWN_SENDER", rtgs.submit(Payment.normal("x4", Ledger.ISSUANCE, "ALFA", 5)).reason());
        assertEquals(PaymentStatus.SETTLED, rtgs.submit(Payment.normal("ok", "ALFA", "BETA", 5)).status());
        assertEquals("DUPLICATE_ID", rtgs.submit(Payment.normal("ok", "ALFA", "BETA", 5)).reason());
        assertEquals(995, ledger.balance("ALFA"));
    }

    // together they net to zero, but one at a time neither fits -> stuck.
    // flip this once the LSM exists
    @Test
    void grossSettlementAloneCannotBreakACycle() {
        rtgs.submit(Payment.normal("ab", "ALFA", "BETA", 1_000));
        rtgs.submit(Payment.normal("ba", "BETA", "ALFA", 1_000));
        assertEquals(PaymentStatus.QUEUED, rtgs.statusOf("ab"));
        assertEquals(PaymentStatus.QUEUED, rtgs.statusOf("ba"));
        assertEquals(2_000, rtgs.queuedValue());
    }
}
