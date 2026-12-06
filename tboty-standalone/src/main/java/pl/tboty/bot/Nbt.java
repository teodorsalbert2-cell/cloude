package pl.tboty.bot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Map;

/** NBT (z tabliczek, 1.21.4 zapisuje teksty jako JSON-string albo compound) -> JSON komponentu. */
final class Nbt {
    private Nbt() {
    }

    static String toJson(Object o) {
        return element(o).toString();
    }

    private static JsonElement element(Object o) {
        if (o == null) {
            return JsonNull.INSTANCE;
        } else if (o instanceof String s) {
            return new JsonPrimitive(s);
        } else if (o instanceof Number n) {
            return new JsonPrimitive(n);
        } else if (o instanceof Boolean b) {
            return new JsonPrimitive(b);
        } else if (o instanceof Map<?, ?> m) {
            JsonObject obj = new JsonObject();
            m.forEach((k, v) -> obj.add(String.valueOf(k), element(v)));
            return obj;
        } else if (o instanceof List<?> l) {
            JsonArray a = new JsonArray();
            l.forEach(v -> a.add(element(v)));
            return a;
        }
        return new JsonPrimitive(String.valueOf(o));
    }
}
