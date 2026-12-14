package gridlock.ledger;

// money is always long cents, never double
public final class Cents {
    private Cents() {}

    public static long add(long a, long b) {
        return Math.addExact(a, b);
    }

    public static long sub(long a, long b) {
        return Math.subtractExact(a, b);
    }

    public static long requirePositive(long amount) {
        if (amount <= 0) throw new IllegalArgumentException("amount must be positive: " + amount);
        return amount;
    }

    // "1234.5" -> 123450. at most 2 decimals, no sign games
    public static long parse(String s) {
        s = s.trim();
        if (!s.matches("\\d+(\\.\\d{1,2})?")) throw new IllegalArgumentException("bad amount: " + s);
        int dot = s.indexOf('.');
        if (dot < 0) return Math.multiplyExact(Long.parseLong(s), 100);
        String frac = (s.substring(dot + 1) + "0").substring(0, 2);
        return Math.addExact(Math.multiplyExact(Long.parseLong(s.substring(0, dot)), 100), Long.parseLong(frac));
    }

    public static String format(long cents) {
        String sign = cents < 0 ? "-" : "";
        long abs = Math.abs(cents);
        return String.format("%s%d.%02d", sign, abs / 100, abs % 100);
    }
}
