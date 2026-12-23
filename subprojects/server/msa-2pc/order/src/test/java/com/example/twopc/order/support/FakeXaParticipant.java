package com.example.twopc.order.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 테스트용 HTTP XA 참여자. 받은 요청을 기록하고, 경로별로 정해진 응답을 돌려준다.
 * 기본 응답: prepare 경로는 테스트가 지정, {@code /xa/commit}·{@code /xa/rollback} 은 200, {@code /xa/recover} 는 빈 배열.
 */
public class FakeXaParticipant implements AutoCloseable {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final HttpServer server;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final Map<String, Response> responses = new ConcurrentHashMap<>();

    public record Request(String path, JsonNode body) {

    }

    public record Response(int status, String body) {

    }

    public FakeXaParticipant() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    public String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void respond(String path, int status, String body) {
        responses.put(path, new Response(status, body));
    }

    public void reset() {
        requests.clear();
        responses.clear();
    }

    public List<Request> requests() {
        return List.copyOf(requests);
    }

    public List<Request> requestsTo(String path) {
        return requests.stream().filter(request -> request.path().equals(path)).toList();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        JsonNode body = requestBody.length == 0 ? null : OBJECT_MAPPER.readTree(requestBody);
        if (!path.equals("/xa/recover")) {
            requests.add(new Request(path, body));
        }

        Response response = responses.getOrDefault(path, defaultResponse(path));
        byte[] bytes = response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(response.status(), bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
        exchange.close();
    }

    private static Response defaultResponse(String path) {
        return path.equals("/xa/recover") ? new Response(200, "[]") : new Response(200, "");
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
