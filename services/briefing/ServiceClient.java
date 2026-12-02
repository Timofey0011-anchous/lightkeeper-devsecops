import com.google.gson.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;

class ServiceClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final String base;
    ServiceClient(String base) { this.base = base; }

    JsonObject get(String path) throws InterruptedException {
        var url = URI.create(base + path);
        var req = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(12)).GET().build();
        try {
            var reply = http.send(req,HttpResponse.BodyHandlers.ofString());
            System.out.printf("GET %s -> %d%n",url,reply.statusCode());
            if (reply.statusCode() == 404) throw Api.missing();
            if (reply.statusCode() != 200) throw new Api.Problem(503,"","Нет ответа от " + url.getHost());
            return JsonParser.parseString(reply.body()).getAsJsonObject();
        } catch (IOException e) {
            throw new Api.Problem(503,"","Нет связи с " + url.getHost());
        }
    }
}
