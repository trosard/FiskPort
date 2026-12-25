package com.fiskmods.heroes.pack.js;

import com.google.gson.*;
import org.openjdk.nashorn.api.scripting.ScriptObjectMirror;

import java.util.Collection;
import java.util.Map;

public class JSJsonHelper {
    private static final Gson GSON = new Gson();

    public static JsonElement toJsonElement(Object obj) {
        if (obj == null) return JsonNull.INSTANCE;
        if (obj instanceof JsonElement el) return el;
        if (obj instanceof Boolean b) return new JsonPrimitive(b);
        if (obj instanceof Number n) return new JsonPrimitive(n);
        if (obj instanceof String s) return new JsonPrimitive(s);
        if (obj instanceof ScriptObjectMirror mirror) {
            if (mirror.isArray()) {
                JsonArray arr = new JsonArray();
                for (int i = 0; i < mirror.size(); i++) {
                    arr.add(toJsonElement(mirror.getSlot(i)));
                }
                return arr;
            }
            JsonObject json = new JsonObject();
            for (String key : mirror.getOwnKeys(false)) {
                json.add(key, toJsonElement(mirror.get(key)));
            }
            return json;
        }
        if (obj instanceof Map<?, ?> map) {
            JsonObject json = new JsonObject();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                json.add(String.valueOf(e.getKey()), toJsonElement(e.getValue()));
            }
            return json;
        }
        if (obj instanceof Collection<?> col) {
            JsonArray arr = new JsonArray();
            for (Object item : col) {
                arr.add(toJsonElement(item));
            }
            return arr;
        }
        return GSON.toJsonTree(obj);
    }

    public static String toJsonString(Object obj) {
        return GSON.toJson(toJsonElement(obj));
    }
}
