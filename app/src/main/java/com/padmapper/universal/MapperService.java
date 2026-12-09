package com.padmapper.universal;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;
import android.view.InputDevice;

import rikka.shizuku.Shizuku;

/**
 * Serviço em primeiro plano (só a notificação, nada na tela do jogo).
 * Liga/desliga o remapeamento sozinho quando o controle é plugado/removido.
 */
public class MapperService extends Service {

    static final String ACTION_RELOAD = "com.padmapper.universal.RELOAD";
    private static final String TEXT_ON = "PadMapper ativo";
    private static final String TEXT_WAIT = "PadMapper: aguardando controle...";
    private static final String CHANNEL = "padmapper";
    private static final int NOTIF_ID = 1;

    public static volatile boolean running = false;
    public static volatile boolean active = false;
    public static volatile String status = "parado";

    private IGamepadService svc;
    private boolean binding = false;
    private boolean started = false;
    private String lastText = "";
    private Shizuku.UserServiceArgs args;
    private InputManager im;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final Runnable health = new Runnable() {
        @Override public void run() {
            checkHealth();
            h.postDelayed(this, 1500);
        }
    };

    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            svc = IGamepadService.Stub.asInterface(binder);
            binding = false;
            evaluate();
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            svc = null;
            binding = false;
            started = false;
            setActive(false, "serviço Shizuku desconectado");
        }
    };

    private final Shizuku.OnBinderReceivedListener binderL = this::tryBind;
    private final Shizuku.OnBinderDeadListener deadL = () -> {
        svc = null;
        binding = false;
        started = false;
        setActive(false, "Shizuku parou (inicie de novo)");
    };

    private final InputManager.InputDeviceListener devL = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { evaluate(); }
        @Override public void onInputDeviceRemoved(int id) { evaluate(); }
        @Override public void onInputDeviceChanged(int id) { evaluate(); }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "PadMapper", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        startForeground(NOTIF_ID, buildNotification(TEXT_WAIT));
        args = new Shizuku.UserServiceArgs(new ComponentName(getPackageName(), GamepadUserService.class.getName()))
                .daemon(false).processNameSuffix("padmapper").debuggable(false).version(1);
        Shizuku.addBinderReceivedListenerSticky(binderL);
        Shizuku.addBinderDeadListener(deadL);
        im = (InputManager) getSystemService(INPUT_SERVICE);
        im.registerInputDeviceListener(devL, null);
        h.postDelayed(health, 1500);
        evaluate();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        if (i != null && ACTION_RELOAD.equals(i.getAction())) {
            try { if (svc != null && started) svc.stop(); } catch (Throwable ignored) {}
            started = false;
            setActive(false, "recarregando perfil");
        }
        evaluate();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        active = false;
        status = "parado";
        h.removeCallbacks(health);
        try { if (svc != null) svc.stop(); } catch (Throwable ignored) {}
        try { Shizuku.unbindUserService(args, conn, true); } catch (Throwable ignored) {}
        try { Shizuku.removeBinderReceivedListener(binderL); } catch (Throwable ignored) {}
        try { Shizuku.removeBinderDeadListener(deadL); } catch (Throwable ignored) {}
        try { im.unregisterInputDeviceListener(devL); } catch (Throwable ignored) {}
        stopForeground(true);
        super.onDestroy();
    }

    private void tryBind() {
        if (svc != null || binding) return;
        try {
            if (!Shizuku.pingBinder()) { status = "Shizuku não está rodando"; return; }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                status = "Shizuku sem permissão (abra o app e toque em Ativar)";
                return;
            }
            binding = true;
            Shizuku.bindUserService(args, conn);
        } catch (Throwable t) {
            binding = false;
            status = "erro ao conectar: " + t;
        }
    }

    private void evaluate() {
        if (svc == null) { tryBind(); return; }
        InputDevice pad = InputUtil.firstPad();
        try {
            if (pad != null && !started) {
                String prof = ProfileManager.serialize(ProfileManager.active(this));
                started = svc.start(pad.getName(), InputUtil.rangesString(pad), prof);
                setActive(started, started ? "remapeando " + pad.getName() : svc.status());
            } else if (pad == null && started) {
                svc.stop();
                started = false;
                setActive(false, "controle desconectado");
            } else if (pad == null) {
                setActive(false, "aguardando controle");
            }
        } catch (RemoteException e) {
            started = false;
            setActive(false, "erro: " + e);
        }
    }

    private void checkHealth() {
        if (svc == null || !started) { evaluate(); return; }
        try {
            String s = svc.status();
            if (s.startsWith("injeção falhou") || s.startsWith("leitura parou") || s.startsWith("erro")) {
                svc.stop();
                started = false;
                setActive(false, s);   // desativa o filtro de acessibilidade (botões voltam ao normal)
            } else if (!active && s.startsWith("ativo")) {
                setActive(true, "remapeando");
            }
        } catch (RemoteException e) {
            started = false;
            setActive(false, "erro: " + e);
        }
    }

    private void setActive(boolean a, String s) {
        active = a;
        status = s;
        String text = a ? TEXT_ON : TEXT_WAIT;
        if (!text.equals(lastText)) {
            lastText = text;
            getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification(text));
        }
    }

    private Notification buildNotification(String text) {
        PendingIntent pi = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(text)
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }
}
