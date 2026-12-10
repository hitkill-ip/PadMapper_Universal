package com.padmapper.universal;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import rikka.shizuku.Shizuku;

public class MainActivity extends BaseActivity {

    private static final int REQ_SHIZUKU = 1001;
    private static final int REQ_FILE = 77;

    private TextView tvPads, tvInfo;
    private Button btnToggle;
    private Spinner spinner;
    private List<Profile> profiles;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            h.postDelayed(this, 1000);
        }
    };

    private final Shizuku.OnRequestPermissionResultListener permL = (code, result) -> {
        if (result == PackageManager.PERMISSION_GRANTED) activate();
        refresh();
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // tela preta por cima, sem fechar o app
        SharedPreferences hp = getSharedPreferences("hitkill", MODE_PRIVATE);
        if (!hp.getBoolean("seen", false)) {
            LinearLayout black = new LinearLayout(this);
            black.setBackgroundColor(0xFF000000);
            black.setGravity(Gravity.CENTER);
            black.setOrientation(LinearLayout.VERTICAL);
            TextView top = new TextView(this);
            top.setText("Segue aí, só aparece uma vez");
            top.setTextColor(0xFFFFFFFF);
            top.setTextSize(18);
            top.setGravity(Gravity.CENTER);
            black.addView(top);
            TextView htv = new TextView(this);
            htv.setText("@HITKILL.7");
            htv.setTextColor(0xFFFFFFFF);
            htv.setTextSize(28);
            htv.setGravity(Gravity.CENTER);
            black.addView(htv);
            TextView down = new TextView(this);
            down.setText("\uD83D\uDC46");
            down.setTextSize(28);
            down.setGravity(Gravity.CENTER);
            black.addView(down);
            black.setOnClickListener(v -> {
                hp.edit().putBoolean("seen", true).apply();
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/@hk7.ip.7")));
                } catch (Exception e) {}
                // tira a tela preta e mostra o app, sem recreate
                ((android.view.ViewGroup) black.getParent()).removeView(black);
            });
            // vai ser adicionado no final do onCreate
            getWindow().getDecorView().post(() -> {
                android.view.ViewGroup root = (android.view.ViewGroup) getWindow().getDecorView();
                root.addView(black, new android.view.ViewGroup.LayoutParams(-1, -1));
            });
        }
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(14);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        root.addView(tv("PadMapper Universal", 24));
        root.addView(tv("Controles detectados:", 14));
        tvPads = tv("", 13);
        root.addView(tvPads);

        root.addView(tv("Perfil ativo:", 14));
        spinner = new Spinner(this);
        root.addView(spinner);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> par, View v, int pos, long id) {
                if (profiles == null || pos >= profiles.size()) return;
                String n = profiles.get(pos).name;
                if (!n.equals(ProfileManager.activeName(MainActivity.this))) {
                    ProfileManager.setActive(MainActivity.this, n);
                    reloadService();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> par) {}
        });

        root.addView(rowOf(
                btn("Novo", v -> askName("Novo perfil", "Meu perfil", n -> {
                    Profile np = ProfileManager.defaultEmpty();
                    np.name = ProfileManager.unique(profiles, n);
                    addAndActivate(np);
                })),
                btn("Duplicar", v -> {
                    Profile cur = current();
                    addAndActivate(cur.copy(ProfileManager.unique(profiles, cur.name + " (cópia)")));
                }),
                btn("Renomear", v -> askName("Renomear perfil", current().name, n -> {
                    Profile cur = current();
                    List<Profile> rest = new ArrayList<>(profiles);
                    rest.remove(cur);
                    cur.name = ProfileManager.unique(rest, n);
                    ProfileManager.saveAll(this, profiles);
                    ProfileManager.setActive(this, cur.name);
                    reloadProfiles();
                })),
                btn("Excluir", v -> deleteProfile())));

        root.addView(rowOf(
                btn("Exportar", v -> exportProfile()),
                btn("Importar (copiado)", v -> importClipboard()),
                btn("Importar (arquivo)", v -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(i, REQ_FILE);
                })));

        root.addView(btn("Editar mapeamento", v -> startActivity(new Intent(this, MapperActivity.class))));
        root.addView(btn("Testar controle", v -> startActivity(new Intent(this, TesterActivity.class))));

        btnToggle = btn("Ativar", v -> {
            if (MapperService.running) stopService(new Intent(this, MapperService.class));
            else activate();
            refresh();
        });
        root.addView(btnToggle);

        tvInfo = tv("", 12);
        root.addView(tvInfo);

        root.addView(btn("Acessibilidade (opcional: evita botão duplicado)",
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        root.addView(tv("Requer o app Shizuku iniciado (depuração sem fio). Sem root.", 11));

        setContentView(sv);
        // VIDEO DE FUNDO PREENCHENDO A TELA
        android.widget.VideoView bgVideo = new android.widget.VideoView(this);
        bgVideo.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        String videoPath = "android.resource://" + getPackageName() + "/" + R.raw.bg_video;
        bgVideo.setVideoPath(videoPath);
        bgVideo.setOnPreparedListener(mp -> {
            mp.setLooping(true);
            mp.setVolume(0f, 0f);
            mp.setVideoScalingMode(android.media.MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
        });
        bgVideo.start();
        // Bota o video atrás de tudo
        android.view.ViewGroup rootContent = (android.view.ViewGroup) findViewById(android.R.id.content);
        rootContent.addView(bgVideo, 0);
        // Sombra pra ler os botoes
        android.view.View sombra = new android.view.View(this);
        sombra.setBackgroundColor(android.graphics.Color.parseColor("#66000000"));
        sombra.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        rootContent.addView(sombra, 1);

        // MARCA DAGUA ANTI-CREDITO - @HITKILL.7 NO MEIO
        TextView watermark = new TextView(this);
        watermark.setText("@HITKILL.7");
        watermark.setTextSize(14);
        watermark.setTypeface(null, android.graphics.Typeface.BOLD);
        watermark.setTextColor(android.graphics.Color.WHITE);
        watermark.setAlpha(0.08f);
        watermark.setRotation(0);
        watermark.setClickable(false);
        watermark.setFocusable(false);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.CENTER);
        addContentView(watermark, lp);

        Shizuku.addRequestPermissionResultListener(permL);
        reloadProfiles();
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    @Override protected void onDestroy() {
        super.onDestroy();
        Shizuku.removeRequestPermissionResultListener(permL);
    }

    // ------------------------------------------------------------ serviço

    private void activate() {
        if (!Shizuku.pingBinder()) {
            toast("Abra o app Shizuku e inicie ele (depuração sem fio)");
            return;
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(REQ_SHIZUKU);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
        startForegroundService(new Intent(this, MapperService.class));
    }

    private void reloadService() {
        if (MapperService.running) {
            startService(new Intent(this, MapperService.class).setAction(MapperService.ACTION_RELOAD));
        }
    }

    private void refresh() {
        StringBuilder sb = new StringBuilder();
        for (InputDevice d : InputUtil.pads()) sb.append("• ").append(InputUtil.describe(d)).append('\n');
        tvPads.setText(sb.length() == 0 ? "Nenhum controle detectado" : sb.toString());
        btnToggle.setText(MapperService.running ? "Desativar" : "Ativar");

        String sh;
        if (!Shizuku.pingBinder()) sh = "Shizuku: NÃO está rodando";
        else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) sh = "Shizuku: falta permissão";
        else sh = "Shizuku: OK";
        tvInfo.setText(sh + "\nServiço: " + MapperService.status);
    }

    // ------------------------------------------------------------ perfis

    private Profile current() {
        return ProfileManager.pick(profiles, ProfileManager.activeName(this));
    }

    private void reloadProfiles() {
        profiles = ProfileManager.loadAll(this);
        List<String> names = new ArrayList<>();
        for (Profile p : profiles) names.add(p.name);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(ad);
        int idx = names.indexOf(ProfileManager.activeName(this));
        spinner.setSelection(idx < 0 ? 0 : idx);
    }

    private void addAndActivate(Profile p) {
        profiles.add(p);
        ProfileManager.saveAll(this, profiles);
        ProfileManager.setActive(this, p.name);
        reloadProfiles();
        reloadService();
    }

    private void deleteProfile() {
        if (profiles.size() <= 1) { toast("Precisa existir pelo menos 1 perfil"); return; }
        final Profile cur = current();
        new AlertDialog.Builder(this)
                .setTitle("Excluir \"" + cur.name + "\"?")
                .setPositiveButton("Excluir", (d, w) -> {
                    profiles.remove(cur);
                    ProfileManager.saveAll(this, profiles);
                    ProfileManager.setActive(this, profiles.get(0).name);
                    reloadProfiles();
                    reloadService();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void exportProfile() {
        try {
            Profile cur = current();
            String json = cur.toJson().toString(2);
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("perfil", json));
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType("text/plain");
            s.putExtra(Intent.EXTRA_SUBJECT, "Perfil PadMapper: " + cur.name);
            s.putExtra(Intent.EXTRA_TEXT, json);
            startActivity(Intent.createChooser(s, "Exportar perfil"));
            toast("JSON também copiado");
        } catch (Exception e) {
            toast("Erro: " + e);
        }
    }

    private void importClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData cd = cm.getPrimaryClip();
        if (cd == null || cd.getItemCount() == 0) { toast("Nada copiado"); return; }
        importText(cd.getItemAt(0).coerceToText(this).toString());
    }

    private void importText(String txt) {
        try {
            Profile p = Profile.fromJson(new JSONObject(txt.trim()));
            p.name = ProfileManager.unique(profiles, p.name);
            addAndActivate(p);
            toast("Importado: " + p.name);
        } catch (Exception e) {
            toast("JSON de perfil inválido");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_FILE || res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n, total = 0;
            while (in != null && (n = in.read(buf)) > 0) {
                total += n;
                if (total > 200000) { toast("Arquivo grande demais"); return; }
                bo.write(buf, 0, n);
            }
            importText(bo.toString("UTF-8"));
        } catch (Exception e) {
            toast("Erro ao ler arquivo: " + e);
        }
    }

    // ------------------------------------------------------------ UI helpers

    private void askName(String title, String initial, java.util.function.Consumer<String> ok) {
        final EditText et = new EditText(this);
        et.setText(initial);
        new AlertDialog.Builder(this).setTitle(title).setView(et)
                .setPositiveButton("OK", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (n.isEmpty()) return;
                    ok.accept(n.length() > 40 ? n.substring(0, 40) : n);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private LinearLayout rowOf(Button... bs) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (Button b : bs) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(2, 22, 2, 22);
            r.addView(b, lp); };
        return r;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView tv(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setPadding(0, dp(8), 0, dp(4));
        return t;
    }

    private Button btn(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setSingleLine(true);
        b.setTextSize(13);
        b.setPadding(4, 36, 4, 36);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setOnClickListener(l);
        return b;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
