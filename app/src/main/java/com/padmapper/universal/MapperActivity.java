package com.padmapper.universal;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tela de mapeamento estilo PPSSPP: ação | [binding 1] [binding 2]. */
public class MapperActivity extends BaseActivity {

    private List<Profile> all;
    private Profile profile;
    private final Map<String, Button[]> btns = new HashMap<>();
    private LinearLayout banner;
    private TextView bannerText;
    private String capId = null;
    private int capSlot = 0;
    private final Map<Integer, Float> base = new HashMap<>();
    private boolean changed = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        all = ProfileManager.loadAll(this);
        profile = ProfileManager.pick(all, ProfileManager.activeName(this));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101010);
        root.setPadding(dp(10), dp(10), dp(10), dp(10));

        TextView title = text("Mapeamento - " + profile.name, 20, Color.WHITE);
        root.addView(title);
        root.addView(text("Toque em \"+\" e aperte um botão ou mova um analógico do controle.", 12, 0xFF9E9E9E));

        banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.VERTICAL);
        banner.setBackgroundColor(0xFF263238);
        banner.setPadding(dp(10), dp(8), dp(10), dp(8));
        banner.setVisibility(View.GONE);
        bannerText = text("", 15, 0xFFFFEB3B);
        banner.addView(bannerText);
        LinearLayout br = new LinearLayout(this);
        br.setOrientation(LinearLayout.HORIZONTAL);
        br.addView(btn("Cancelar", v -> endCapture()), weight());
        br.addView(btn("Limpar este binding", v -> {
            if (capId != null) setBinding("");
        }), weight());
        banner.addView(br);
        root.addView(banner);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        for (Actions.Def d : Actions.ALL) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(0xFF1C1C1C);
            row.setPadding(dp(8), dp(4), dp(4), dp(4));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.setMargins(0, dp(3), 0, 0);

            TextView lbl = text(d.label, 14, Color.WHITE);
            row.addView(lbl, new LinearLayout.LayoutParams(0, -2, 1f));

            final Button b1 = btn("+", null);
            // b2 removido - agora só 1 botão por linha
            final String id = d.id;
            b1.setOnClickListener(v -> startCapture(id, 0));
//             b2.setOnClickListener(v -> startCapture(id, 1)); // removido - só 1 botão
            row.addView(b1, new LinearLayout.LayoutParams(dp(112), dp(46)));
            // row.addView(b2, removido new LinearLayout.LayoutParams(dp(112), dp(46)));
            btns.put(d.id, new Button[]{b1});
            list.addView(row, rlp);
            refreshRow(d.id);
        }
        setContentView(root);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (changed && MapperService.running) {
            startService(new Intent(this, MapperService.class).setAction(MapperService.ACTION_RELOAD));
            changed = false;
        }
    }

    // ------------------------------------------------------------ captura

    private void startCapture(String id, int slot) {
        capId = id;
        capSlot = slot;
        base.clear();
        Actions.Def d = Actions.get(id);
        bannerText.setText("Mapeando: " + d.label + "  [binding " + (slot + 1) + "]\nAperte um botão ou mova um analógico...");
        banner.setVisibility(View.VISIBLE);
    }

    private void endCapture() {
        capId = null;
        banner.setVisibility(View.GONE);
    }

    private void setBinding(String bnd) {
        if (capId == null) return;
        profile.get(capId)[capSlot] = bnd;
        ProfileManager.saveAll(this, all);
        changed = true;
        refreshRow(capId);
        endCapture();
    }

    private void refreshRow(String id) {
        String[] v = profile.get(id);
        Button[] bs = btns.get(id);
        bs[0].setText(ProfileManager.display(v[0]));
        // bs[1] removido - só 1 botão
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (!InputUtil.isScanKey(e) && e.getDeviceId() != -1) return super.dispatchKeyEvent(e);
        if (e.getDeviceId() == -1 && !KeyEvent.isGamepadButton(e.getKeyCode())) return super.dispatchKeyEvent(e);
        // Eventos de controle (e os injetados pelo remap) nunca "clicam" nos botões da tela
        if (capId != null && e.getDeviceId() != -1
                && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            setBinding("K:" + e.getKeyCode() + ":" + e.getScanCode());
        }
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (!InputUtil.isPadSource(e.getSource()) || e.getAction() != MotionEvent.ACTION_MOVE) {
            return super.dispatchGenericMotionEvent(e);
        }
        if (capId == null || e.getDeviceId() == -1) return true;
        Actions.Def def = Actions.get(capId);
        for (int axis : InputUtil.SCAN_AXES) {
            float v = e.getAxisValue(axis);
            Float b0 = base.get(axis);
            if (b0 == null) { base.put(axis, v); continue; }
            float dlt = v - b0;
            if (Math.abs(dlt) > 0.6f) {
                char sg = (def.kind == Actions.STICK || def.kind == Actions.TRIG) ? '*' : (dlt > 0 ? '+' : '-');
                setBinding("A:" + axis + ":" + sg);
                break;
            }
        }
        return true;
    }

    // ------------------------------------------------------------ UI

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private Button btn(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setSingleLine(true);
        b.setTextSize(13);
        b.setPadding(4, 8, 4, 8);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setSingleLine(true);
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1f);
    }
}