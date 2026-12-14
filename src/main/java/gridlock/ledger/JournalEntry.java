package gridlock.ledger;

public record JournalEntry(long seq, String debit, String credit, long amount, String reference) {}
