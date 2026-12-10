package com.padmapper.universal;

import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** "Gamepad Tester": mostra em tempo real o código de cada botão e eixo do SEU controle. */
public class TesterActivity extends BaseActivity {

    private TextView tvDev, tvKeys, tvAxes, tvInj, tvLast;
    private java.util.Map<Integer, android.widget.TextView> genViews = new java.util.HashMap<>();
    private java.util.Map<Integer, android.widget.TextView> xboxViews = new java.util.HashMap<>();
    private android.widget.TextView tvMapeado;
    private android.widget.TextView tvLeft, tvRight;
    private final Map<String, String> pressed = new LinkedHashMap<>();
    private final Map<Integer, Float> axes = new TreeMap<>();
    private final Map<Integer, Float> inj = new TreeMap<>();


    private android.widget.TextView makeBtn(String txt) {
        android.widget.TextView v = new android.widget.TextView(this);
        v.setText(txt); v.setTextSize(13); v.setTextColor(android.graphics.Color.WHITE);
        v.setPadding(18,18,18,18); v.setBackgroundColor(android.graphics.Color.parseColor("#333333"));
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(6,6,6,6); v.setLayoutParams(lp);
        return v;
    }
    private String nomeGen(int kc) {
        if (kc==96) return "BOTAO 1";
        if (kc==97) return "BOTAO 2";
        if (kc==99) return "BOTAO 3";
        if (kc==100) return "BOTAO 4";
        if (kc==102) return "L1 GEN";
        if (kc==103) return "R1 GEN";
        if (kc==104) return "L2 GEN";
        if (kc==105) return "R2 GEN";
        return "BTN "+kc;
    }
    private String nomeXbox(int kc) {
        if (kc==96) return "A";
        if (kc==97) return "B";
        if (kc==99) return "X";
        if (kc==100) return "Y";
        if (kc==102) return "LB";
        if (kc==103) return "RB";
        if (kc==104) return "LT";
        if (kc==105) return "RT";
        return ""+kc;
    }
    private android.widget.TextView makeStick(String nome) { android.widget.TextView v = new android.widget.TextView(this); v.setText(nome + "\n(0%, 0%)"); v.setTextSize(14); v.setTextColor(android.graphics.Color.WHITE); v.setGravity(android.view.Gravity.CENTER); v.setPadding(20,20,20,20); v.setBackgroundColor(android.graphics.Color.parseColor("#222222")); return v; }
    private void acende(int kc, boolean on) {
        android.widget.TextView g = genViews.get(kc);
        if (g!=null) g.setBackgroundColor(on ? android.graphics.Color.parseColor("#2196F3") : android.graphics.Color.parseColor("#333333"));
        android.widget.TextView x = xboxViews.get(kc);
        if (x!=null) x.setBackgroundColor(on ? android.graphics.Color.parseColor("#4CAF50") : android.graphics.Color.parseColor("#333333"));
        if (on && tvMapeado!=null) tvMapeado.setText("VIRA: " + nomeGen(kc) + " -> " + nomeXbox(kc) + " do Xbox");
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
    // GAMEPAD DUPLO 1.5
    android.widget.TextView tTop = new android.widget.TextView(this); tTop.setText("EM CIMA - GENERICO (o que voce apertou)"); tTop.setTextColor(android.graphics.Color.parseColor("#2196F3")); root.addView(tTop);
    int[] keys = new int[]{100,99,97,96,102,103,104,105};
    android.widget.LinearLayout r1 = new android.widget.LinearLayout(this); r1.setOrientation(android.widget.LinearLayout.HORIZONTAL); r1.setGravity(android.view.Gravity.CENTER);
    for (int k : keys) { android.widget.TextView v = makeBtn(nomeGen(k)); genViews.put(k, v); r1.addView(v); } root.addView(r1);
    tvMapeado = new android.widget.TextView(this); tvMapeado.setText("VIRA: aperte um botao"); tvMapeado.setTextColor(android.graphics.Color.YELLOW); tvMapeado.setGravity(android.view.Gravity.CENTER); tvMapeado.setPadding(0,20,0,20); root.addView(tvMapeado);
    tvLeft = makeStick("LEFT STICK"); root.addView(tvLeft);
    tvRight = makeStick("RIGHT STICK"); root.addView(tvRight);
    android.widget.TextView tBot = new android.widget.TextView(this); tBot.setText("EMBAIXO - XBOX INJETADO (o que o jogo vai ver)"); tBot.setTextColor(android.graphics.Color.parseColor("#4CAF50")); root.addView(tBot);
    android.widget.LinearLayout r2 = new android.widget.LinearLayout(this); r2.setOrientation(android.widget.LinearLayout.HORIZONTAL); r2.setGravity(android.view.Gravity.CENTER);
    for (int k : keys) { android.widget.TextView v = makeBtn(nomeXbox(k)); xboxViews.put(k, v); r2.addView(v); } root.addView(r2);
        int p = dp(12);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        root.addView(tv("Testar controle", 22, false));
        tvDev = tv("", 12, true);
        root.addView(tvDev);
        root.addView(tv("Botões apertados agora:", 15, false));
        tvKeys = tv("(aperte um botão)", 13, true);
        root.addView(tvKeys);
        root.addView(tv("Eixos do controle (valor ao vivo):", 15, false));
        tvAxes = tv("(mexa um analógico / gatilho / D-pad)", 12, true);
        root.addView(tvAxes);
        root.addView(tv("Saída injetada pelo PadMapper (Xbox):", 15, false));
        tvInj = tv("(só aparece com o remap ativo)", 12, true);
        root.addView(tvInj);
        tvLast = tv("", 12, true);
        root.addView(tvLast);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        StringBuilder sb = new StringBuilder();
        List<InputDevice> pads = InputUtil.pads();
        if (pads.isEmpty()) sb.append("Nenhum controle detectado");
        for (InputDevice d : pads) sb.append("• ").append(InputUtil.describe(d)).append('\n');
        tvDev.setText(sb.toString());
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) { acende(e.getKeyCode(), e.getAction()==KeyEvent.ACTION_DOWN);
        boolean injected = e.getDeviceId() == -1;
        boolean mine = injected ? KeyEvent.isGamepadButton(e.getKeyCode()) || isDpad(e.getKeyCode())
                : InputUtil.isScanKey(e);
        if (!mine) return super.dispatchKeyEvent(e);

        String name = KeyEvent.keyCodeToString(e.getKeyCode()).replace("KEYCODE_", "");
        String key = injected ? name + "  (injetado)" : name + "  keycode=" + e.getKeyCode() + " scan=" + e.getScanCode();
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) pressed.put(key, "");
        } else if (e.getAction() == KeyEvent.ACTION_UP) {
            pressed.remove(key);
        }
        tvLast.setText("Último: " + (e.getAction() == KeyEvent.ACTION_DOWN ? "DOWN " : "UP ") + key
                + (injected ? "" : "  [" + (e.getDevice() != null ? e.getDevice().getName() : "?") + "]"));
        StringBuilder sb = new StringBuilder();
        for (String k : pressed.keySet()) sb.append("● ").append(k).append('\n');
        tvKeys.setText(sb.length() == 0 ? "(nenhum)" : sb.toString());
        return true;
    }

    private static boolean isDpad(int k) {
        return k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (!InputUtil.isPadSource(e.getSource()) || e.getAction() != MotionEvent.ACTION_MOVE) {
            return super.dispatchGenericMotionEvent(e);
        }
        if (e.getDeviceId() == -1) {
            int[] show = {MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
                    MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
                    MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y};
            for (int a : show) inj.put(a, e.getAxisValue(a));
            tvInj.setText(format(inj));
            return true;
        }
        InputDevice d = e.getDevice();
        if (d != null) {
            for (InputDevice.MotionRange r : d.getMotionRanges()) {
                if ((r.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) continue;
                axes.put(r.getAxis(), e.getAxisValue(r.getAxis()));
            }
        }
        if (tvLeft != null) tvLeft.setText(String.format("LEFT STICK\n(%.0f%%, %.0f%%)", event.getAxisValue(android.view.MotionEvent.AXIS_X)*100, event.getAxisValue(android.view.MotionEvent.AXIS_Y)*100));
        if (tvRight != null) tvRight.setText(String.format("RIGHT STICK\n(%.0f%%, %.0f%%)", event.getAxisValue(android.view.MotionEvent.AXIS_Z)*100, event.getAxisValue(android.view.MotionEvent.AXIS_RZ)*100));
        tvAxes.setText(format(axes));
        return true;
    }

    private String format(Map<Integer, Float> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, Float> en : m.entrySet()) {
            String n = MotionEvent.axisToString(en.getKey()).replace("AXIS_", "");
            float v = en.getValue();
            sb.append(String.format(Locale.US, "%-12s %+.2f %s\n", n, v, Math.abs(v) > 0.1f ? "◄" : ""));
        }
        return sb.toString();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView tv(String s, int sp, boolean mono) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setPadding(0, dp(6), 0, dp(2));
        if (mono) t.setTypeface(android.graphics.Typeface.MONOSPACE);
        return t;
    }
}
