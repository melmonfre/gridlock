package gridlock.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import gridlock.ledger.Account;
import gridlock.ledger.Cents;
import gridlock.ledger.InsufficientFundsException;
import gridlock.ledger.Ledger;
import gridlock.rtgs.Payment;
import gridlock.rtgs.Priority;
import gridlock.rtgs.SettlementEngine;
import gridlock.rtgs.SubmitResult;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

// small http front for poking at the engine by hand.
// single thread executor, so the engine never sees two requests at once.
//
//   GET  /            operator page
//   GET  /state       balances + queues as json
//   POST /banks       id=ALFA&opening=1000.00
//   POST /payments    id=p1&from=ALFA&to=BETA&amount=12.50[&priority=URGENT]
public final class Server {
    private final Ledger ledger = new Ledger();
    private final SettlementEngine rtgs = new SettlementEngine(ledger);
    private int autoId = 1;

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        Server s = new Server();
        if (args.length > 1) s.loadBanks(Path.of(args[1]));
        s.start(port);
    }

    // csv: bank,opening   (opening in reais, e.g. 1500.00). # comments ok
    void loadBanks(Path file) throws IOException {
        for (String line : Files.readAllLines(file)) {
            line = line.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split(",");
            openBank(parts[0].strip(), Cents.parse(parts[1]));
        }
    }

    void openBank(String id, long opening) {
        ledger.open(id);
        if (opening > 0) ledger.issue(id, opening, "opening " + id);
    }

    void start(int port) throws IOException {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        http.setExecutor(Executors.newSingleThreadExecutor());
        http.createContext("/", this::route);
        http.start();
        System.out.println("gridlock on http://localhost:" + port);
    }

    private void route(HttpExchange ex) throws IOException {
        // careful: try (ex) { ... } catch closes ex before the catch runs, so errors
        // never got a response. keep the catch inside.
        try (ex) {
            try {
                String path = ex.getRequestURI().getPath();
                switch (ex.getRequestMethod() + " " + path) {
                    case "GET /" -> page(ex);
                    case "GET /state" -> send(ex, 200, "application/json", stateJson());
                    case "POST /banks" -> postBank(ex);
                    case "POST /payments" -> postPayment(ex);
                    default -> send(ex, 404, "text/plain", "not found");
                }
            } catch (IllegalArgumentException | InsufficientFundsException | ArithmeticException e) {
                send(ex, 400, "application/json", "{\"error\":" + q(String.valueOf(e.getMessage())) + "}");
            } catch (RuntimeException e) {
                e.printStackTrace();
                send(ex, 500, "application/json", "{\"error\":\"internal\"}");
            }
        }
    }

    private void postBank(HttpExchange ex) throws IOException {
        Map<String, String> f = form(ex);
        String id = required(f, "id").toUpperCase();
        openBank(id, Cents.parse(f.getOrDefault("opening", "0")));
        send(ex, 200, "application/json", "{\"ok\":true}");
    }

    private void postPayment(HttpExchange ex) throws IOException {
        Map<String, String> f = form(ex);
        String id = f.getOrDefault("id", "").isBlank() ? "p" + (autoId++) : f.get("id");
        Priority prio = Priority.valueOf(f.getOrDefault("priority", "NORMAL").toUpperCase());
        Payment p = new Payment(id, required(f, "from").toUpperCase(), required(f, "to").toUpperCase(),
                Cents.parse(required(f, "amount")), prio);
        SubmitResult r = rtgs.submit(p);
        StringBuilder sb = new StringBuilder("{\"id\":").append(q(r.paymentId()))
                .append(",\"status\":").append(q(r.status().name()));
        if (r.reason() != null) sb.append(",\"reason\":").append(q(r.reason()));
        sb.append(",\"released\":[");
        for (int i = 0; i < r.released().size(); i++) sb.append(i > 0 ? "," : "").append(q(r.released().get(i)));
        sb.append("]}");
        send(ex, 200, "application/json", sb.toString());
    }

    String stateJson() {
        StringBuilder sb = new StringBuilder("{\"banks\":[");
        boolean first = true;
        for (Account a : ledger.accounts()) {
            if (a.id().equals(Ledger.ISSUANCE)) continue;
            sb.append(first ? "" : ",");
            first = false;
            sb.append("{\"id\":").append(q(a.id()))
              .append(",\"balance\":").append(q(Cents.format(a.balance())))
              .append(",\"queue\":[");
            List<Payment> queue = rtgs.queueOf(a.id());
            for (int i = 0; i < queue.size(); i++) {
                Payment p = queue.get(i);
                sb.append(i > 0 ? "," : "").append("{\"id\":").append(q(p.id()))
                  .append(",\"to\":").append(q(p.to()))
                  .append(",\"amount\":").append(q(Cents.format(p.amount()))).append("}");
            }
            sb.append("]}");
        }
        sb.append("],\"issued\":").append(q(Cents.format(-ledger.balance(Ledger.ISSUANCE))))
          .append(",\"queuedCount\":").append(rtgs.queuedCount())
          .append(",\"queuedValue\":").append(q(Cents.format(rtgs.queuedValue())))
          .append(",\"total\":").append(q(Cents.format(ledger.total())))
          .append(",\"entries\":").append(ledger.journal().size()).append("}");
        return sb.toString();
    }

    private void page(HttpExchange ex) throws IOException {
        try (InputStream in = Server.class.getResourceAsStream("/web/index.html")) {
            if (in == null) {
                send(ex, 500, "text/plain", "index.html missing from classpath");
                return;
            }
            send(ex, 200, "text/html; charset=utf-8", new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static Map<String, String> form(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> out = new HashMap<>();
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String k = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String v = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            out.put(k, v);
        }
        return out;
    }

    private static String required(Map<String, String> f, String key) {
        String v = f.get(key);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("missing " + key);
        return v.strip();
    }

    private static void send(HttpExchange ex, int code, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, bytes.length);
        ex.getResponseBody().write(bytes);
    }

    // minimal json string escape, ids and messages only
    static String q(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
