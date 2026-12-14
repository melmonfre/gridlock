package gridlock.server;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

class ServerTest {
    static int port;
    static final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void boot() throws Exception {
        try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
        new Server().start(port);
    }

    static HttpResponse<String> post(String path, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    static String get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString()).body();
    }

    @Test
    void endToEnd() throws Exception {
        assertEquals(200, post("/banks", "id=alfa&opening=100.00").statusCode());
        assertEquals(200, post("/banks", "id=BETA").statusCode());

        String r1 = post("/payments", "id=x1&from=BETA&to=ALFA&amount=30").body();
        assertTrue(r1.contains("\"QUEUED\""), r1);

        String r2 = post("/payments", "id=x2&from=ALFA&to=BETA&amount=50.00").body();
        assertTrue(r2.contains("\"SETTLED\""), r2);
        assertTrue(r2.contains("\"released\":[\"x1\"]"), r2);

        String state = get("/state");
        assertTrue(state.contains("{\"id\":\"ALFA\",\"balance\":\"80.00\""), state);
        assertTrue(state.contains("{\"id\":\"BETA\",\"balance\":\"20.00\""), state);
        assertTrue(state.contains("\"total\":\"0.00\""), state);

        assertEquals(400, post("/payments", "from=ALFA&to=BETA&amount=1.234").statusCode());
        assertEquals(400, post("/banks", "id=ALFA").statusCode());
        assertTrue(get("/").contains("<h1>gridlock</h1>"));
    }
}
