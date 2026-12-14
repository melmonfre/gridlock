package gridlock.ledger;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class LedgerTest {

    @Test
    void issuedReservesMirrorTheCentralBankSide() {
        Ledger l = new Ledger();
        l.open("ALFA");
        l.issue("ALFA", 12_345, "opening");
        assertEquals(12_345, l.balance("ALFA"));
        assertEquals(-12_345, l.balance(Ledger.ISSUANCE));
        assertEquals(0, l.total());
    }

    @Test
    void reserveAccountCannotGoBelowZero() {
        Ledger l = new Ledger();
        l.open("ALFA");
        l.open("BETA");
        l.issue("ALFA", 100, "opening");
        assertThrows(InsufficientFundsException.class, () -> l.transfer("ALFA", "BETA", 101, "x"));
        assertEquals(100, l.balance("ALFA"));
        assertEquals(0, l.balance("BETA"));
        assertEquals(1, l.journal().size());
    }

    @Test
    void rejectsZeroNegativeAndSelfTransfers() {
        Ledger l = new Ledger();
        l.open("ALFA");
        l.issue("ALFA", 100, "opening");
        assertThrows(IllegalArgumentException.class, () -> l.transfer("ALFA", "ALFA", 10, "x"));
        assertThrows(IllegalArgumentException.class, () -> l.issue("ALFA", 0, "x"));
        assertThrows(IllegalArgumentException.class, () -> l.issue("ALFA", -5, "x"));
    }

    @Test
    void journalSequenceIsGapless() {
        Ledger l = new Ledger();
        l.open("ALFA");
        l.open("BETA");
        l.issue("ALFA", 1_000, "opening");
        l.transfer("ALFA", "BETA", 400, "p1");
        l.transfer("BETA", "ALFA", 100, "p2");
        for (int i = 0; i < l.journal().size(); i++) assertEquals(i + 1, l.journal().get(i).seq());
    }

    @Test
    void randomTransfersKeepTotalAtZeroAndNoReserveNegative() {
        Random rnd = new Random(42);
        Ledger l = new Ledger();
        String[] banks = {"A", "B", "C", "D", "E"};
        for (String b : banks) {
            l.open(b);
            l.issue(b, 1 + rnd.nextInt(1_000_000), "opening");
        }
        for (int i = 0; i < 20_000; i++) {
            String from = banks[rnd.nextInt(banks.length)];
            String to = banks[rnd.nextInt(banks.length)];
            if (from.equals(to)) continue;
            long amount = 1 + rnd.nextInt(200_000);
            if (l.canSend(from, amount)) l.transfer(from, to, amount, "r" + i);
            assertEquals(0, l.total());
        }
        for (String b : banks) assertTrue(l.balance(b) >= 0, b);
    }
}
