package gridlock.ledger;

public final class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException(String account, long amount, long available) {
        super("account " + account + " cannot send " + Cents.format(amount)
                + ", available " + Cents.format(available));
    }
}
