# gridlock

RTGS (real time gross settlement) for a central bank, Java 21, no frameworks. Loosely modeled on how
the STR works in Brazil, but its my own take on the general idea, not the BCB rulebook.

Banks keep reserve accounts at the central bank. A payment either settles right away, in full, or goes
to the senders queue. Simple and safe, but it jams: ALFA owes BETA, BETA owes ALFA, neither has the
cash to go first, and both sit there all day. Thats the part I actually want to solve (see TODO).

## running

```
mvn test
mvn -q compile
java -cp target/classes gridlock.server.Server 8080 banks.csv
```

open http://localhost:8080, send some payments and watch the queues. `banks.csv` is just
`bank,opening` in reais.

API, if you prefer curl:

```
curl -d "id=ALFA&opening=500" localhost:8080/banks
curl -d "from=ALFA&to=BETA&amount=120.50" localhost:8080/payments
curl localhost:8080/state
```

`gridlock.Demo` is a 3 bank morning that ends stuck.

## how it works right now

- ledger: double entry, money is `long` cents, never double. total of all accounts is always 0
  (the central bank issuance account is the other side of every reserve). reserves cant go negative.
- engine: strict FIFO per sender. only the head of a queue can settle, a new payment goes behind
  whatever is waiting even if it would fit. when a bank receives money its queue is retried, and
  that can cascade into other banks.
- priority is accepted by the API but ignored by the engine for now.
- everything is in memory. kill the process and its gone.

## TODO

- journal on disk + recovery + replay (same state hash after replay)
- priorities that mean something, bypass rule, bilateral/multilateral limits
- intraday credit against collateral (haircuts), repay at end of day or overnight loan
- LSM: find the biggest set of queued payments that can settle together. exact solver +
  heuristic, both checked against brute force on small queues
- simulated day (realistic flows, a bank hoarding liquidity, a bank going offline)
- better operator console
- benchmarks
