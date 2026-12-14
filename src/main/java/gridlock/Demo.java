package gridlock;

import gridlock.ledger.Cents;
import gridlock.ledger.Ledger;
import gridlock.rtgs.Payment;
import gridlock.rtgs.SettlementEngine;

// 3 banks, ends stuck. p2+p4 together would settle
public final class Demo {
    public static void main(String[] args) {
        Ledger ledger = new Ledger();
        for (String b : new String[] {"ALFA", "BETA", "GAMA"}) ledger.open(b);
        ledger.issue("ALFA", 50_000, "opening");
        ledger.issue("BETA", 10_000, "opening");

        SettlementEngine rtgs = new SettlementEngine(ledger);
        print(rtgs.submit(Payment.normal("p1", "ALFA", "GAMA", 30_000)));
        print(rtgs.submit(Payment.normal("p2", "BETA", "ALFA", 40_000)));
        print(rtgs.submit(Payment.normal("p3", "GAMA", "BETA", 60_000)));
        print(rtgs.submit(Payment.normal("p4", "ALFA", "BETA", 30_000)));

        for (var a : ledger.accounts()) System.out.printf("%-12s %12s%n", a.id(), Cents.format(a.balance()));
        System.out.printf("queued: %d payments, %s%n", rtgs.queuedCount(), Cents.format(rtgs.queuedValue()));
        System.out.printf("ledger total: %s%n", Cents.format(ledger.total()));
    }

    private static void print(Object o) { System.out.println(o); }
}
