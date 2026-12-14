package gridlock.ledger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Central bank ledger, double entry, so total() is always 0.
// in memory only for now (journal on disk later)
public final class Ledger {
    public static final String ISSUANCE = "CB-ISSUANCE";

    private final Map<String, Account> accounts = new LinkedHashMap<>();
    private final List<JournalEntry> journal = new ArrayList<>();
    private long nextSeq = 1;

    public Ledger() {
        accounts.put(ISSUANCE, new Account(ISSUANCE, AccountKind.CENTRAL_BANK_ISSUANCE));
    }

    public Account open(String id) {
        if (accounts.containsKey(id)) throw new IllegalArgumentException("account exists: " + id);
        Account a = new Account(id, AccountKind.RESERVE);
        accounts.put(id, a);
        return a;
    }

    public JournalEntry issue(String to, long amount, String reference) {
        return transfer(ISSUANCE, to, amount, reference);
    }

    public JournalEntry transfer(String from, String to, long amount, String reference) {
        Cents.requirePositive(amount);
        if (from.equals(to)) throw new IllegalArgumentException("same account: " + from);
        Account debit = get(from);
        Account credit = get(to);
        if (debit.available() < amount) {
            throw new InsufficientFundsException(from, amount, debit.available());
        }
        debit.apply(-amount);
        credit.apply(amount);
        JournalEntry e = new JournalEntry(nextSeq++, from, to, amount, reference);
        journal.add(e);
        return e;
    }

    public boolean canSend(String from, long amount) {
        return get(from).available() >= amount;
    }

    public Account get(String id) {
        Account a = accounts.get(id);
        if (a == null) throw new IllegalArgumentException("unknown account: " + id);
        return a;
    }

    public boolean has(String id) { return accounts.containsKey(id); }

    public long balance(String id) { return get(id).balance(); }

    public long total() {
        long t = 0;
        for (Account a : accounts.values()) t = Cents.add(t, a.balance());
        return t;
    }

    public List<JournalEntry> journal() { return Collections.unmodifiableList(journal); }

    public Iterable<Account> accounts() { return Collections.unmodifiableCollection(accounts.values()); }
}
