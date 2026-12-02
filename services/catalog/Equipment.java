import com.google.gson.*;
import java.sql.*;
import java.util.*;

record Equipment(UUID id, String kind, String name, String model, String powerType, Integer capacityMah, String status) {
    static final Set<String> FIELDS = Set.of("kind","name","model","powerType","capacityMah","status");
    static final Set<String> KINDS = Set.of("flashlight","battery");
    static final Set<String> STATES = Set.of("ready","needs_service","retired");

    static Equipment parse(UUID id, JsonObject input) {
        String kind = Api.text(input,"kind",20,false);
        String status = Api.text(input,"status",20,false);
        if (!KINDS.contains(kind)) throw Api.invalid("kind");
        if (!STATES.contains(status)) throw Api.invalid("status");
        var capacity = input.get("capacityMah");
        if (capacity == null) throw Api.invalid("capacityMah");
        Integer mah = null;
        if ("battery".equals(kind)) {
            if (!capacity.isJsonPrimitive() || !capacity.getAsJsonPrimitive().isNumber()) throw Api.invalid("capacityMah");
            try { mah = capacity.getAsBigDecimal().intValueExact(); }
            catch (ArithmeticException | NumberFormatException e) { throw Api.invalid("capacityMah"); }
            if (mah < 1) throw Api.invalid("capacityMah");
        } else if (!capacity.isJsonNull()) throw Api.invalid("capacityMah");
        return new Equipment(id,kind,Api.text(input,"name",100,false),Api.text(input,"model",100,false),
                Api.text(input,"powerType",50,false),mah,status);
    }

    static Equipment row(ResultSet r) throws SQLException {
        return new Equipment(r.getObject("id",UUID.class),r.getString("kind"),r.getString("name"),
                r.getString("model"),r.getString("power_type"),r.getObject("capacity_mah",Integer.class),r.getString("status"));
    }

    void bind(PreparedStatement p) throws SQLException {
        p.setString(1,kind); p.setString(2,name); p.setString(3,model);
        p.setString(4,powerType); p.setObject(5,capacityMah,Types.INTEGER); p.setString(6,status);
        p.setObject(7,id);
    }
}
