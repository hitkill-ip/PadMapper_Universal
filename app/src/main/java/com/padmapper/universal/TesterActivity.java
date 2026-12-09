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
    private final Map<String, String> pressed = new LinkedHashMap<>();
    private final Map<Integer, Float> axes = new TreeMap<>();
    private final Map<Integer, Float> inj = new TreeMap<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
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
    public boolean dispatchKeyEvent(KeyEvent e) {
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
