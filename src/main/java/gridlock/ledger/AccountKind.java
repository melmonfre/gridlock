package gridlock.ledger;

public enum AccountKind {
    RESERVE,               // bank reserve account, floor 0
    CENTRAL_BANK_ISSUANCE  // other side of every issued real, goes negative
}
