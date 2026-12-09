package com.padmapper.universal;

import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.ArrayList;
import java.util.List;

/** Saídas padrão Xbox. O texto de cada linha tem a dica de uso (Minecraft Bedrock). */
final class Actions {
    private Actions() {}

    static final int BTN = 0, TRIG = 1, STICK = 2, DPAD = 3;

    static final class Def {
        final String id;
        final String label;
        final int kind;
        final int out; // keycode (BTN/DPAD) ou axis (TRIG/STICK)

        Def(String id, String label, int kind, int out) {
            this.id = id;
            this.label = label;
            this.kind = kind;
            this.out = out;
        }
    }

    static final List<Def> ALL = new ArrayList<>();

    private static void add(String id, String label, int kind, int out) {
        ALL.add(new Def(id, label, kind, out));
    }

    static {
        add("LSX", "Andar - horizontal (analógico esq. X)", STICK, MotionEvent.AXIS_X);
        add("LSY", "Andar - vertical (analógico esq. Y)", STICK, MotionEvent.AXIS_Y);
        add("RSX", "Olhar - horizontal (analógico dir. X)", STICK, MotionEvent.AXIS_Z);
        add("RSY", "Olhar - vertical (analógico dir. Y)", STICK, MotionEvent.AXIS_RZ);
        add("A", "Pular  [A]", BTN, KeyEvent.KEYCODE_BUTTON_A);
        add("B", "Agachar  [B]", BTN, KeyEvent.KEYCODE_BUTTON_B);
        add("X", "Voar / usar item  [X]", BTN, KeyEvent.KEYCODE_BUTTON_X);
        add("Y", "Inventário  [Y]", BTN, KeyEvent.KEYCODE_BUTTON_Y);
        add("RT", "Atacar  [RT]", TRIG, MotionEvent.AXIS_RTRIGGER);
        add("LT", "Colocar bloco  [LT]", TRIG, MotionEvent.AXIS_LTRIGGER);
        add("RB", "Próximo item  [RB]", BTN, KeyEvent.KEYCODE_BUTTON_R1);
        add("LB", "Item anterior  [LB]", BTN, KeyEvent.KEYCODE_BUTTON_L1);
        add("L3", "Correr  [L3]", BTN, KeyEvent.KEYCODE_BUTTON_THUMBL);
        add("R3", "Câmera / agachar  [R3]", BTN, KeyEvent.KEYCODE_BUTTON_THUMBR);
        add("START", "Pausar  [START]", BTN, KeyEvent.KEYCODE_BUTTON_START);
        add("SELECT", "Chat  [SELECT]", BTN, KeyEvent.KEYCODE_BUTTON_SELECT);
        add("DUP", "D-pad Cima", DPAD, KeyEvent.KEYCODE_DPAD_UP);
        add("DDOWN", "D-pad Baixo", DPAD, KeyEvent.KEYCODE_DPAD_DOWN);
        add("DLEFT", "D-pad Esquerda", DPAD, KeyEvent.KEYCODE_DPAD_LEFT);
        add("DRIGHT", "D-pad Direita", DPAD, KeyEvent.KEYCODE_DPAD_RIGHT);
    }

    static Def get(String id) {
        for (Def d : ALL) if (d.id.equals(id)) return d;
        return null;
    }
}
