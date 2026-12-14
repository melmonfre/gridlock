package gridlock.ledger;

public final class Account {
    private final String id;
    private final AccountKind kind;
    private long balance;
    private long floor;

    Account(String id, AccountKind kind) {
        this.id = id;
        this.kind = kind;
        this.floor = kind == AccountKind.RESERVE ? 0 : Long.MIN_VALUE;
    }

    public String id() { return id; }
    public AccountKind kind() { return kind; }
    public long balance() { return balance; }
    public long floor() { return floor; }

    /** How much this account can send right now without breaking its floor. */
    public long available() {
        if (floor == Long.MIN_VALUE) return Long.MAX_VALUE;
        return Cents.sub(balance, floor);
    }

    void setFloor(long floor) { this.floor = floor; }
    void apply(long delta) { balance = Cents.add(balance, delta); }
}
