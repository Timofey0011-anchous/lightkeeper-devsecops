import com.google.gson.*;
import java.util.UUID;

public class Briefing {
    record Summary(UUID equipmentId, String name, String status, boolean readyForTrip, JsonElement lastInspection) {}

    static Summary summarize(UUID id, JsonObject card, JsonArray history) {
        String status = card.get("status").getAsString();
        JsonElement last = history.isEmpty() ? JsonNull.INSTANCE : history.get(history.size()-1);
        return new Summary(id,card.get("name").getAsString(),status,status.equals("ready") && !history.isEmpty(),last);
    }

    public static void main(String[] args) throws Exception {
        var catalog = new ServiceClient(System.getenv("CATALOG_URL"));
        var journal = new ServiceClient(System.getenv("JOURNAL_URL"));
        Api.start(x -> {
            String[] path = Api.parts(x);
            if (!x.getRequestMethod().equals("GET") || path.length != 4 ||
                    !x.getRequestURI().getPath().startsWith("/api/v1/briefings/")) throw Api.missing();
            UUID id = Api.id(path[3]);
            String cardPath = Api.EQUIPMENT + "/" + id;
            var card = catalog.get(cardPath);
            var history = journal.get(cardPath + "/maintenance").getAsJsonArray("items");
            return new Api.Reply(200,summarize(id,card,history));
        });
    }
}
