import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.Executors;

final class Api {
    static final Gson JSON = new GsonBuilder().serializeNulls().create();
    static final String EQUIPMENT = "/api/v1/equipment";
    record Reply(int status, Object body) {}
    interface Handler { Reply handle(HttpExchange exchange) throws Exception; }
    static class Problem extends RuntimeException {
        final int status;
        final String field;
        Problem(int status, String field, String message) {
            super(message);
            this.status = status;
            this.field = field;
        }
    }

    static void start(Handler handler) throws IOException {
        var server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/", x -> {
            try (x) {
                String path = x.getRequestURI().getPath();
                Reply reply;
                try {
                    reply = path.equals("/health") && x.getRequestMethod().equals("GET")
                            ? new Reply(200, Map.of("status", "ok")) : handler.handle(x);
                } catch (Problem e) {
                    var code = switch (e.status) {
                        case 400 -> "validation_error";
                        case 404 -> "not_found";
                        case 503 -> "unavailable";
                        default -> "request_error";
                    };
                    reply = new Reply(e.status, Map.of("error",code, "message",e.getMessage(),
                            "details", e.field.isEmpty() ? Map.of() : Map.of(e.field, e.getMessage())));
                } catch (Exception e) {
                    e.printStackTrace(System.err);
                    reply = new Reply(500, Map.of("error","internal_error","message","Ошибка сервиса","details",Map.of()));
                }
                x.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
                if (reply.status() == 204) {
                    x.sendResponseHeaders(204,-1);
                } else {
                    byte[] data = JSON.toJson(reply.body()).getBytes(StandardCharsets.UTF_8);
                    x.sendResponseHeaders(reply.status(),data.length);
                    x.getResponseBody().write(data);
                }
                if (!path.equals("/health")) System.out.printf("%s %s -> %d%n", x.getRequestMethod(), path, reply.status());
            }
        });
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    static Connection db() throws SQLException {
        return DriverManager.getConnection(System.getenv("DB_URL"), System.getenv("DB_USER"), System.getenv("DB_PASSWORD"));
    }
    static void verifyDatabase(String query) throws SQLException {
        try (var connection = db(); var check = connection.createStatement()) {
            check.executeQuery(query).close();
        }
    }
    static Problem invalid(String field) { return new Problem(400, field, "Проверь поле " + field); }
    static Problem missing() { return new Problem(404, "", "Запись не найдена"); }
    static String[] parts(HttpExchange x) {
        return x.getRequestURI().getPath().substring(1).split("/",-1);
    }
    static UUID id(String s) {
        try {
            var value = UUID.fromString(s);
            if (value.toString().equalsIgnoreCase(s)) return value;
        } catch (IllegalArgumentException ignored) {}
        throw invalid("id");
    }
    static JsonObject body(HttpExchange x, Set<String> allowed) throws IOException {
        byte[] raw = x.getRequestBody().readNBytes(16385);
        if (raw.length > 16384) throw new Problem(413,"","Слишком большой запрос");
        try {
            var reader = new com.google.gson.stream.JsonReader(new StringReader(new String(raw, StandardCharsets.UTF_8)));
            reader.setStrictness(Strictness.STRICT);
            JsonElement value = JsonParser.parseReader(reader);
            if (!value.isJsonObject() || reader.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT) throw invalid("body");
            for (String key : value.getAsJsonObject().keySet()) if (!allowed.contains(key)) throw invalid(key);
            return value.getAsJsonObject();
        } catch (JsonParseException | com.google.gson.stream.MalformedJsonException e) { throw invalid("body"); }
    }
    static String text(JsonObject obj, String key, int max, boolean emptyAllowed) {
        JsonElement v = obj.get(key);
        if (v == null || !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isString()) throw invalid(key);
        String s = v.getAsString().strip();
        if (s.length() > max || s.indexOf(0) >= 0 || !emptyAllowed && s.isEmpty()) throw invalid(key);
        return s;
    }
    static Reply created(HttpExchange x, String path, Object body) {
        x.getResponseHeaders().set("Location",path);
        return new Reply(201,body);
    }
}
