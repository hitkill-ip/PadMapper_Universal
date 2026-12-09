package com.padmapper.universal;

import android.app.Activity;

/** Marca quando o app está na tela (aí o filtro de acessibilidade não bloqueia nada). */
public abstract class BaseActivity extends Activity {
    private static volatile int visible = 0;

    static boolean appVisible() { return visible > 0; }

    @Override protected void onResume() { super.onResume(); visible++; }
    @Override protected void onPause() { visible--; super.onPause(); }
}
