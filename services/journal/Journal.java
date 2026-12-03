import com.sun.net.httpserver.HttpExchange;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;

public class Journal {
    record Entry(UUID id, UUID equipmentId, String performedOn, String operation, String note) {}
    public static void main(String[] args) throws Exception {
        Api.verifyDatabase("SELECT id FROM maintenance LIMIT 0");
        Api.start(Journal::handle);
    }

    static Api.Reply handle(HttpExchange x) throws Exception {
        String[] path = Api.parts(x);
        if ((path.length != 5 && path.length != 6) || !x.getRequestURI().getPath().startsWith(Api.EQUIPMENT + "/")
                || !path[4].equals("maintenance")) throw Api.missing();
        UUID item = Api.id(path[3]);
        String method = x.getRequestMethod();
        if (method.equals("GET")) return read(item,path.length == 6 ? Api.id(path[5]) : null);
        if (!method.equals("POST") || path.length != 5) throw Api.missing();
        var body = Api.body(x,Set.of("performedOn","operation","note"));
        String date = Api.text(body,"performedOn",10,false);
        try {
            if (!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || LocalDate.parse(date).getYear() < 1) throw Api.invalid("performedOn");
        } catch (DateTimeParseException e) { throw Api.invalid("performedOn"); }
        var entry = new Entry(UUID.randomUUID(),item,date,Api.text(body,"operation",100,false),
                body.has("note") ? Api.text(body,"note",1000,true) : "");
        try (var db = Api.db(); var p = db.prepareStatement("""
                INSERT INTO maintenance(id,equipment_id,performed_on,operation,note) VALUES (?,?,?,?,?)
                """)) {
            p.setObject(1,entry.id()); p.setObject(2,item); p.setObject(3,LocalDate.parse(date));
            p.setString(4,entry.operation()); p.setString(5,entry.note());
            p.executeUpdate();
        } catch (SQLException e) {
            if ("23503".equals(e.getSQLState())) throw Api.missing();
            throw e;
        }
        return Api.created(x,x.getRequestURI().getPath() + "/" + entry.id(),entry);
    }

    static Api.Reply read(UUID item, UUID entryId) throws SQLException {
        // LEFT JOIN distinguishes a missing card from a card with no inspections.
        String sql = """
                SELECT m.* FROM equipment e LEFT JOIN maintenance m ON m.equipment_id=e.id
                WHERE e.id=?
                """ + (entryId == null ? "" : " AND m.id=?") + " ORDER BY m.performed_on,m.id";
        try (var db = Api.db(); var p = db.prepareStatement(sql)) {
            p.setObject(1,item);
            if (entryId != null) p.setObject(2,entryId);
            try (var r = p.executeQuery()) {
                if (!r.next()) throw Api.missing();
                var entries = new ArrayList<Entry>();
                do {
                    if (r.getObject("id") != null) entries.add(new Entry(r.getObject("id",UUID.class),item,
                            r.getObject("performed_on",LocalDate.class).toString(),r.getString("operation"),r.getString("note")));
                } while (r.next());
                return new Api.Reply(200,entryId == null ? Map.of("items",entries) : entries.getFirst());
            }
        }
    }
}
