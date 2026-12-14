package gridlock.ledger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CentsTest {
    @Test
    void parse() {
        assertEquals(12_345, Cents.parse("123.45"));
        assertEquals(12_340, Cents.parse("123.4"));
        assertEquals(12_300, Cents.parse("123"));
        assertEquals(5, Cents.parse("0.05"));
    }

    @Test
    void parseRejectsJunk() {
        for (String s : new String[] {"", "-1", "1.234", "1,50", "abc", "1e3", ".5"}) {
            assertThrows(IllegalArgumentException.class, () -> Cents.parse(s), s);
        }
    }

    @Test
    void formatRoundTrips() {
        for (long c : new long[] {0, 1, 99, 100, 123_456, 9_999_999_999L}) {
            assertEquals(c, Cents.parse(Cents.format(c)));
        }
        assertEquals("-1.05", Cents.format(-105));
    }
}
