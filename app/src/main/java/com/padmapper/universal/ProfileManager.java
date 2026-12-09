package com.padmapper.universal;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;
import android.view.MotionEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class ProfileManager {
    private ProfileManager() {}

    static final String PS2 = "PS2 Genérico";
    static final String XBOX = "Xbox Clone";
    static final String EMPTY = "Vazio";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("padmapper", Context.MODE_PRIVATE);
    }

    // ---------- persistência ----------

    static List<Profile> loadAll(Context c) {
        List<Profile> out = new ArrayList<>();
        String s = sp(c).getString("profiles", null);
        if (s != null) {
            try {
                JSONArray arr = new JSONArray(s);
                for (int i = 0; i < arr.length(); i++) out.add(Profile.fromJson(arr.getJSONObject(i)));
            } catch (Throwable ignored) {
                out.clear();
            }
        }
        if (out.isEmpty()) {
            out.add(defaultPs2());
            out.add(defaultXbox());
            out.add(defaultEmpty());
            saveAll(c, out);
        }
        return out;
    }

    static void saveAll(Context c, List<Profile> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Profile p : list) arr.put(p.toJson());
            sp(c).edit().putString("profiles", arr.toString()).apply();
        } catch (Throwable ignored) {}
    }

    static String activeName(Context c) { return sp(c).getString("active", PS2); }

    static void setActive(Context c, String name) { sp(c).edit().putString("active", name).apply(); }

    static Profile pick(List<Profile> all, String name) {
        for (Profile p : all) if (p.name.equals(name)) return p;
        return all.get(0);
    }

    static Profile active(Context c) { return pick(loadAll(c), activeName(c)); }

    static String unique(List<Profile> all, String base) {
        String n = base;
        int i = 2;
        while (true) {
            boolean taken = false;
            for (Profile p : all) if (p.name.equals(n)) { taken = true; break; }
            if (!taken) return n;
            n = base + " " + i++;
        }
    }

    // ---------- serialização pro serviço (shell) ----------

    static String serialize(Profile p) {
        StringBuilder sb = new StringBuilder();
        for (Actions.Def d : Actions.ALL) {
            String[] v = p.get(d.id);
            if (v[0].isEmpty() && v[1].isEmpty()) continue;
            sb.append(d.id).append('|').append(v[0]).append('|').append(v[1]).append('\n');
        }
        return sb.toString();
    }

    // ---------- texto bonito do binding ----------

    static String display(String b) {
        if (b == null || b.isEmpty()) return "+";
        try {
            String[] p = b.split(":");
            if (p[0].equals("K")) {
                String n = KeyEvent.keyCodeToString(Integer.parseInt(p[1])).replace("KEYCODE_", "");
                return "pad1.[" + n + "]";
            }
            if (p[0].equals("A")) {
                String n = MotionEvent.axisToString(Integer.parseInt(p[1])).replace("AXIS_", "");
                String sg = p[2].equals("*") ? "" : p[2].equals("+") ? " +" : " -";
                return "pad1." + n + sg;
            }
        } catch (Throwable ignored) {}
        return "?";
    }

    // ---------- perfis prontos ----------

    private static String K(int code) { return "K:" + code + ":0"; }
    private static String BN(int n) { return K(KeyEvent.KEYCODE_BUTTON_1 + (n - 1)); }
    private static String A(int axis, char sign) { return "A:" + axis + ":" + sign; }

    private static void set(Profile p, String id, String b1, String b2) {
        String[] v = p.get(id);
        v[0] = b1;
        v[1] = b2;
    }

    private static void sticksAndDpad(Profile p) {
        set(p, "LSX", A(MotionEvent.AXIS_X, '*'), "");
        set(p, "LSY", A(MotionEvent.AXIS_Y, '*'), "");
        set(p, "RSX", A(MotionEvent.AXIS_Z, '*'), "");
        set(p, "RSY", A(MotionEvent.AXIS_RZ, '*'), "");
        set(p, "DUP", K(KeyEvent.KEYCODE_DPAD_UP), A(MotionEvent.AXIS_HAT_Y, '-'));
        set(p, "DDOWN", K(KeyEvent.KEYCODE_DPAD_DOWN), A(MotionEvent.AXIS_HAT_Y, '+'));
        set(p, "DLEFT", K(KeyEvent.KEYCODE_DPAD_LEFT), A(MotionEvent.AXIS_HAT_X, '-'));
        set(p, "DRIGHT", K(KeyEvent.KEYCODE_DPAD_RIGHT), A(MotionEvent.AXIS_HAT_X, '+'));
    }

    static Profile defaultPs2() {
        Profile p = new Profile(PS2);
        set(p, "Y", BN(1), "");
        set(p, "B", BN(2), "");
        set(p, "A", BN(3), "");
        set(p, "X", BN(4), "");
        set(p, "LB", BN(5), "");
        set(p, "RB", BN(6), "");
        set(p, "LT", BN(7), "");
        set(p, "RT", BN(8), "");
        set(p, "SELECT", BN(9), "");
        set(p, "START", BN(10), "");
        set(p, "L3", BN(11), "");
        set(p, "R3", BN(12), "");
        sticksAndDpad(p);
        return p;
    }

    static Profile defaultXbox() {
        Profile p = new Profile(XBOX);
        set(p, "A", K(KeyEvent.KEYCODE_BUTTON_A), "");
        set(p, "B", K(KeyEvent.KEYCODE_BUTTON_B), "");
        set(p, "X", K(KeyEvent.KEYCODE_BUTTON_X), "");
        set(p, "Y", K(KeyEvent.KEYCODE_BUTTON_Y), "");
        set(p, "LB", K(KeyEvent.KEYCODE_BUTTON_L1), "");
        set(p, "RB", K(KeyEvent.KEYCODE_BUTTON_R1), "");
        set(p, "LT", A(MotionEvent.AXIS_LTRIGGER, '*'), K(KeyEvent.KEYCODE_BUTTON_L2));
        set(p, "RT", A(MotionEvent.AXIS_RTRIGGER, '*'), K(KeyEvent.KEYCODE_BUTTON_R2));
        set(p, "SELECT", K(KeyEvent.KEYCODE_BUTTON_SELECT), "");
        set(p, "START", K(KeyEvent.KEYCODE_BUTTON_START), "");
        set(p, "L3", K(KeyEvent.KEYCODE_BUTTON_THUMBL), "");
        set(p, "R3", K(KeyEvent.KEYCODE_BUTTON_THUMBR), "");
        sticksAndDpad(p);
        return p;
    }

    static Profile defaultEmpty() {
        Profile p = new Profile(EMPTY);
        for (Actions.Def d : Actions.ALL) p.get(d.id);
        return p;
    }
}
