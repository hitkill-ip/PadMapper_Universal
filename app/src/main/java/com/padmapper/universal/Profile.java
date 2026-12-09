package com.padmapper.universal;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Perfil = para cada saída Xbox, até 2 bindings.
 * Formato do binding:  K:<keycode>:<scancode>   ou   A:<axis>:<+|-|*>
 */
final class Profile {
    private static final Pattern VALID = Pattern.compile("^(K:\\d{1,4}:\\d{1,4}|A:\\d{1,3}:[+\\-*])?$");

    String name;
    final Map<String, String[]> b = new LinkedHashMap<>();

    Profile(String name) { this.name = name; }

    static boolean valid(String s) { return s != null && VALID.matcher(s).matches(); }

    String[] get(String id) {
        String[] v = b.get(id);
        if (v == null) {
            v = new String[]{"", ""};
            b.put(id, v);
        }
        return v;
    }

    Profile copy(String newName) {
        Profile p = new Profile(newName);
        for (Map.Entry<String, String[]> e : b.entrySet()) {
            p.b.put(e.getKey(), new String[]{e.getValue()[0], e.getValue()[1]});
        }
        return p;
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("app", "PadMapper Universal");
        o.put("version", 1);
        o.put("name", name);
        JSONObject bb = new JSONObject();
        for (Actions.Def d : Actions.ALL) {
            String[] v = get(d.id);
            JSONArray a = new JSONArray();
            a.put(v[0]);
            a.put(v[1]);
            bb.put(d.id, a);
        }
        o.put("bindings", bb);
        return o;
    }

    static Profile fromJson(JSONObject o) throws JSONException {
        String n = o.optString("name", "Importado").trim();
        if (n.isEmpty()) n = "Importado";
        if (n.length() > 40) n = n.substring(0, 40);
        Profile p = new Profile(n);
        JSONObject bb = o.getJSONObject("bindings");
        for (Actions.Def d : Actions.ALL) {
            JSONArray a = bb.optJSONArray(d.id);
            if (a == null) continue;
            String[] v = p.get(d.id);
            String s0 = a.optString(0, "");
            String s1 = a.optString(1, "");
            v[0] = valid(s0) ? s0 : "";
            v[1] = valid(s1) ? s1 : "";
        }
        return p;
    }
}
