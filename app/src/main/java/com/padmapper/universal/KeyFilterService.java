package com.padmapper.universal;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * OPCIONAL. Descarta os botões ORIGINAIS do controle enquanto o remap está
 * ativo, para o jogo não receber cada botão duas vezes (original + injetado).
 * Não lê nem grava nada da tela. Se o remap falhar, deixa de bloquear.
 */
public class KeyFilterService extends AccessibilityService {

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        if (!MapperService.active) return false;
        if (BaseActivity.appVisible()) return false;   // dentro do app: deixa passar (mapear/testar)
        if (e.getDeviceId() == -1) return false;       // evento injetado por nós
        return InputUtil.isPadSource(e.getSource());   // true = consome o original
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
