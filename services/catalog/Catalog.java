import com.sun.net.httpserver.HttpExchange;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

public class Catalog {
    public static void main(String[] args) throws Exception {
        Api.verifyDatabase("SELECT id FROM equipment LIMIT 0");
        Api.start(Catalog::handle);
    }

    static Api.Reply handle(HttpExchange x) throws Exception {
        String path = x.getRequestURI().getPath();
        String method = x.getRequestMethod();
        if (path.equals(Api.EQUIPMENT)) {
            if (method.equals("GET")) return list(x);
            if (method.equals("POST")) {
                var item = Equipment.parse(UUID.randomUUID(),Api.body(x, Equipment.FIELDS));
                try (var db = Api.db(); var p = db.prepareStatement("""
                        INSERT INTO equipment(kind,name,model,power_type,capacity_mah,status,id) VALUES (?,?,?,?,?,?,?)
                        """)) {
                    item.bind(p);
                    p.executeUpdate();
                }
                return Api.created(x,path + "/" + item.id(),item);
            }
        }
        String[] parts = Api.parts(x);
        if (!path.startsWith(Api.EQUIPMENT + "/") || parts.length != 4) throw Api.missing();
        UUID id = Api.id(parts[3]);
        try (var db = Api.db()) {
            switch (method) {
                case "GET": return new Api.Reply(200,find(db,id,false));
                case "PATCH":
                    var patch = Api.body(x,Set.of("name","model","powerType","capacityMah","status"));
                    if (patch.isEmpty()) throw Api.invalid("body");
                    db.setAutoCommit(false);
                    var current = Api.JSON.toJsonTree(find(db,id,true)).getAsJsonObject();
                    patch.entrySet().forEach(e -> current.add(e.getKey(),e.getValue()));
                    var item = Equipment.parse(id,current);
                    try (var p = db.prepareStatement("""
                            UPDATE equipment SET kind=?,name=?,model=?,power_type=?,capacity_mah=?,status=? WHERE id=?
                            """)) {
                        item.bind(p);
                        p.executeUpdate();
                    }
                    db.commit();
                    return new Api.Reply(200,item);
                case "DELETE":
                    try (var p = db.prepareStatement("DELETE FROM equipment WHERE id=?")) {
                        p.setObject(1,id);
                        if (p.executeUpdate() == 0) throw Api.missing();
                    }
                    return new Api.Reply(204,null);
                default: throw Api.missing();
            }
        }
    }

    static Equipment find(Connection db, UUID id, boolean lock) throws SQLException {
        String sql = "SELECT * FROM equipment WHERE id=?" + (lock ? " FOR UPDATE" : "");
        try (var p = db.prepareStatement(sql)) {
            p.setObject(1,id);
            try (var rows = p.executeQuery()) {
                if (!rows.next()) throw Api.missing();
                return Equipment.row(rows);
            }
        }
    }

    static Api.Reply list(HttpExchange x) throws SQLException {
        var params = new HashMap<String,String>();
        String query = x.getRequestURI().getRawQuery();
        if (query != null && !query.isEmpty()) {
            for (String pair : query.split("&",-1)) {
                String[] kv = pair.split("=",2);
                if (kv.length != 2 || !Set.of("kind","status","limit","offset").contains(kv[0])) throw Api.invalid("query");
                if (params.put(kv[0],URLDecoder.decode(kv[1],StandardCharsets.UTF_8)) != null) throw Api.invalid(kv[0]);
            }
        }
        int limit = number(params,"limit",20,1,100);
        int offset = number(params,"offset",0,0,Integer.MAX_VALUE);
        String kind = params.get("kind"), status = params.get("status");
        if (kind != null && !Equipment.KINDS.contains(kind)) throw Api.invalid("kind");
        if (status != null && !Equipment.STATES.contains(status)) throw Api.invalid("status");
        var clauses = new ArrayList<String>();
        var args = new ArrayList<String>();
        if (kind != null) { clauses.add("kind=?"); args.add(kind); }
        if (status != null) { clauses.add("status=?"); args.add(status); }
        String filter = clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ",clauses);
        try (var db = Api.db()) {
            db.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            db.setAutoCommit(false);
            try (var count = db.prepareStatement("SELECT count(*) FROM equipment" + filter);
                 var page = db.prepareStatement("SELECT * FROM equipment" + filter + " ORDER BY id LIMIT ? OFFSET ?")) {
                for (int i=0; i<args.size(); i++) {
                    count.setString(i+1,args.get(i)); page.setString(i+1,args.get(i));
                }
                page.setInt(args.size()+1,limit); page.setInt(args.size()+2,offset);
                var items = new ArrayList<Equipment>();
                try (var r = page.executeQuery()) { while (r.next()) items.add(Equipment.row(r)); }
                long total;
                try (var r = count.executeQuery()) { r.next(); total = r.getLong(1); }
                db.commit();
                return new Api.Reply(200,Map.of("items",items,"total",total,"limit",limit,"offset",offset));
            }
        }
    }

    static int number(Map<String,String> params, String key, int fallback, int min, int max) {
        if (!params.containsKey(key)) return fallback;
        try {
            int value = Integer.parseInt(params.get(key));
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {}
        throw Api.invalid(key);
    }
}
