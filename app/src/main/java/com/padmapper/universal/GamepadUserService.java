package com.padmapper.universal;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Roda como usuário "shell" via Shizuku (sem root).
 * Lê /dev/input/eventX, converte para o espaço Android (keycode/axis),
 * aplica o perfil e injeta eventos Xbox (KeyEvent/MotionEvent).
 */
public class GamepadUserService extends IGamepadService.Stub {

    /** scancode evdev -> KeyEvent keycode (tabela do Generic.kl do Android) */
    private static final Map<Integer, Integer> KT = new HashMap<>();
    /** ABS evdev -> AXIS Android (eixos "conhecidos") */
    private static final Map<Integer, Integer> KNOWN_ABS = new HashMap<>();

    static {
        for (int i = 0; i < 16; i++) KT.put(288 + i, KeyEvent.KEYCODE_BUTTON_1 + i);
        KT.put(304, KeyEvent.KEYCODE_BUTTON_A);
        KT.put(305, KeyEvent.KEYCODE_BUTTON_B);
        KT.put(306, KeyEvent.KEYCODE_BUTTON_C);
        KT.put(307, KeyEvent.KEYCODE_BUTTON_X);
        KT.put(308, KeyEvent.KEYCODE_BUTTON_Y);
        KT.put(309, KeyEvent.KEYCODE_BUTTON_Z);
        KT.put(310, KeyEvent.KEYCODE_BUTTON_L1);
        KT.put(311, KeyEvent.KEYCODE_BUTTON_R1);
        KT.put(312, KeyEvent.KEYCODE_BUTTON_L2);
        KT.put(313, KeyEvent.KEYCODE_BUTTON_R2);
        KT.put(314, KeyEvent.KEYCODE_BUTTON_SELECT);
        KT.put(315, KeyEvent.KEYCODE_BUTTON_START);
        KT.put(316, KeyEvent.KEYCODE_BUTTON_MODE);
        KT.put(317, KeyEvent.KEYCODE_BUTTON_THUMBL);
        KT.put(318, KeyEvent.KEYCODE_BUTTON_THUMBR);
        KT.put(544, KeyEvent.KEYCODE_DPAD_UP);
        KT.put(545, KeyEvent.KEYCODE_DPAD_DOWN);
        KT.put(546, KeyEvent.KEYCODE_DPAD_LEFT);
        KT.put(547, KeyEvent.KEYCODE_DPAD_RIGHT);

        KNOWN_ABS.put(0, MotionEvent.AXIS_X);
        KNOWN_ABS.put(1, MotionEvent.AXIS_Y);
        KNOWN_ABS.put(2, MotionEvent.AXIS_Z);
        KNOWN_ABS.put(3, MotionEvent.AXIS_RX);
        KNOWN_ABS.put(4, MotionEvent.AXIS_RY);
        KNOWN_ABS.put(5, MotionEvent.AXIS_RZ);
        KNOWN_ABS.put(6, MotionEvent.AXIS_THROTTLE);
        KNOWN_ABS.put(7, MotionEvent.AXIS_RUDDER);
        KNOWN_ABS.put(8, MotionEvent.AXIS_WHEEL);
        KNOWN_ABS.put(9, MotionEvent.AXIS_GAS);
        KNOWN_ABS.put(10, MotionEvent.AXIS_BRAKE);
        KNOWN_ABS.put(16, MotionEvent.AXIS_HAT_X);
        KNOWN_ABS.put(17, MotionEvent.AXIS_HAT_Y);
    }

    private volatile boolean running = false;
    private volatile String status = "parado";
    private FileInputStream in;
    private Thread thread;
    private Object im;
    private Method injectMethod;

    private final Map<Integer, Integer> absMap = new HashMap<>();
    private final Map<Integer, float[]> ranges = new HashMap<>();
    private final Map<String, String[]> bindings = new HashMap<>();

    private final Set<Integer> pressedScan = new HashSet<>();
    private final Set<Integer> pressedKeys = new HashSet<>();
    private final Map<Integer, Float> sv = new HashMap<>(); // valor com sinal (-1..1)
    private final Map<Integer, Float> uv = new HashMap<>(); // valor sem sinal (0..1)

    private final Map<String, Boolean> btnOut = new HashMap<>();
    private final Map<String, Integer> btnCode = new HashMap<>();
    private Map<Integer, Float> lastAxes = new HashMap<>();

    public GamepadUserService() {}

    @Override
    public void destroy() {
        stop();
        System.exit(0);
    }

    @Override
    public String listDevices() {
        File[] fs = new File("/dev/input").listFiles();
        if (fs == null) return "sem acesso a /dev/input";
        Arrays.sort(fs);
        StringBuilder sb = new StringBuilder();
        for (File f : fs) {
            if (!f.getName().startsWith("event")) continue;
            sb.append(f.getPath()).append(" | ").append(readName(f.getName())).append('\n');
        }
        return sb.toString();
    }

    @Override
    public synchronized boolean start(String nameHint, String rangeSpec, String profile) {
        stop();
        try {
            parseRanges(rangeSpec);
            parseProfile(profile);
            initInjector();
            String path = findPath(nameHint);
            if (path == null) {
                status = "erro: controle '" + nameHint + "' não encontrado em /dev/input";
                return false;
            }
            buildAbsMap(path.substring(path.lastIndexOf('/') + 1));
            in = new FileInputStream(path);
            running = true;
            final FileInputStream s = in;
            thread = new Thread(() -> loop(s), "padmapper-loop");
            thread.start();
            status = "ativo em " + path;
            return true;
        } catch (Throwable t) {
            running = false;
            status = "erro: " + t;
            return false;
        }
    }

    @Override
    public synchronized void stop() {
        running = false;
        try { if (in != null) in.close(); } catch (Throwable ignored) {}
        in = null;
        try { if (thread != null) thread.join(300); } catch (Throwable ignored) {}
        thread = null;
        if (injectMethod != null) {
            for (Map.Entry<String, Boolean> e : new HashMap<>(btnOut).entrySet()) {
                if (e.getValue()) sendKey(btnCode.get(e.getKey()), false);
            }
        }
        btnOut.clear();
        pressedScan.clear();
        pressedKeys.clear();
        sv.clear();
        uv.clear();
        lastAxes = new HashMap<>();
        status = "parado";
    }

    @Override
    public String status() { return status; }

    // ------------------------------------------------------------ leitura

    private void loop(FileInputStream s) {
        final int size = android.os.Process.is64Bit() ? 24 : 16;
        byte[] buf = new byte[size];
        ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        try {
            while (running) {
                int off = 0;
                while (off < size) {
                    int n = s.read(buf, off, size - off);
                    if (n < 0) throw new EOFException();
                    off += n;
                }
                int type = bb.getShort(size - 8) & 0xFFFF;
                int code = bb.getShort(size - 6) & 0xFFFF;
                int value = bb.getInt(size - 4);
                if (type == 1) onKey(code, value);
                else if (type == 3) onAbs(code, value);
                else if (type == 0 && code == 0) update();
            }
        } catch (Throwable t) {
            if (running) status = "leitura parou: " + t;
        }
    }

    private void onKey(int scan, int value) {
        if (value == 2) return;
        Integer kc = KT.get(scan);
        if (value == 1) {
            pressedScan.add(scan);
            if (kc != null) pressedKeys.add(kc);
        } else {
            pressedScan.remove(scan);
            if (kc != null) pressedKeys.remove(kc);
        }
    }

    private void onAbs(int code, int value) {
        Integer ax = absMap.get(code);
        if (ax == null) return;
        if (ax == MotionEvent.AXIS_HAT_X || ax == MotionEvent.AXIS_HAT_Y) {
            float h = Math.max(-1f, Math.min(1f, value));
            sv.put(ax, h);
            uv.put(ax, Math.max(0f, h));
            return;
        }
        float[] r = ranges.get(ax);
        if (r == null) {
            r = new float[]{0f, 255f};
            ranges.put(ax, r);
        }
        if (value < r[0]) r[0] = value;
        if (value > r[1]) r[1] = value;
        float span = r[1] - r[0];
        if (span <= 0) return;
        float f = (value - r[0]) / span;
        float s = f * 2f - 1f;
        if (Math.abs(s) < 0.08f) s = 0f;
        sv.put(ax, s);
        uv.put(ax, f);
    }

    // ------------------------------------------------------------ perfil

    private boolean active(String bnd) {
        if (bnd == null || bnd.isEmpty()) return false;
        try {
            String[] p = bnd.split(":");
            if (p[0].equals("K")) {
                int kc = Integer.parseInt(p[1]);
                int sc = Integer.parseInt(p[2]);
                return (sc > 0 && pressedScan.contains(sc)) || pressedKeys.contains(kc);
            }
            if (p[0].equals("A")) {
                Float v = sv.get(Integer.parseInt(p[1]));
                if (v == null) return false;
                char sg = p[2].charAt(0);
                if (sg == '+') return v > 0.5f;
                if (sg == '-') return v < -0.5f;
                return Math.abs(v) > 0.5f;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean any(String[] b) {
        return active(b[0]) || active(b[1]);
    }

    private float trig(String[] b) {
        float best = 0f;
        for (String s : b) {
            if (s == null || s.isEmpty()) continue;
            try {
                String[] p = s.split(":");
                if (p[0].equals("K")) {
                    if (active(s)) best = 1f;
                } else if (p[0].equals("A")) {
                    int ax = Integer.parseInt(p[1]);
                    char sg = p[2].charAt(0);
                    Float u = uv.get(ax);
                    Float v = sv.get(ax);
                    float val = 0f;
                    if (sg == '*' && u != null) val = u;
                    else if (sg == '+' && v != null) val = Math.max(0f, v);
                    else if (sg == '-' && v != null) val = Math.max(0f, -v);
                    best = Math.max(best, val);
                }
            } catch (Throwable ignored) {}
        }
        return best < 0.04f ? 0f : Math.min(1f, best);
    }

    private float stick(String[] b) {
        float best = 0f;
        for (String s : b) {
            if (s == null || s.isEmpty()) continue;
            try {
                String[] p = s.split(":");
                if (p[0].equals("A")) {
                    Float v = sv.get(Integer.parseInt(p[1]));
                    if (v != null && Math.abs(v) > Math.abs(best)) best = v;
                }
            } catch (Throwable ignored) {}
        }
        return Math.max(-1f, Math.min(1f, best));
    }

    private void update() {
        Map<Integer, Float> axes = new HashMap<>();
        float hatX = 0f, hatY = 0f;
        for (Actions.Def d : Actions.ALL) {
            String[] b = bindings.get(d.id);
            if (b == null) continue;
            switch (d.kind) {
                case Actions.BTN:
                    setBtn(d.id, d.out, any(b), false);
                    break;
                case Actions.DPAD: {
                    boolean p = any(b);
                    setBtn(d.id, d.out, p, true);
                    if (p) {
                        if (d.id.equals("DUP")) hatY -= 1f;
                        else if (d.id.equals("DDOWN")) hatY += 1f;
                        else if (d.id.equals("DLEFT")) hatX -= 1f;
                        else if (d.id.equals("DRIGHT")) hatX += 1f;
                    }
                    break;
                }
                case Actions.TRIG: {
                    float v = trig(b);
                    axes.put(d.out, v);
                    if (d.out == MotionEvent.AXIS_LTRIGGER) {
                        axes.put(MotionEvent.AXIS_BRAKE, v);
                        setBtn(d.id + "_K", KeyEvent.KEYCODE_BUTTON_L2, v > 0.5f, false);
                    } else if (d.out == MotionEvent.AXIS_RTRIGGER) {
                        axes.put(MotionEvent.AXIS_GAS, v);
                        setBtn(d.id + "_K", KeyEvent.KEYCODE_BUTTON_R2, v > 0.5f, false);
                    }
                    break;
                }
                case Actions.STICK:
                    axes.put(d.out, stick(b));
                    break;
                default:
                    break;
            }
        }
        axes.put(MotionEvent.AXIS_HAT_X, hatX);
        axes.put(MotionEvent.AXIS_HAT_Y, hatY);
        if (!axes.equals(lastAxes)) {
            lastAxes = axes;
            sendMotion(axes);
        }
    }

    private void setBtn(String key, int keyCode, boolean pressed, boolean dpad) {
        Boolean prev = btnOut.get(key);
        boolean p0 = prev != null && prev;
        if (pressed == p0) return;
        btnOut.put(key, pressed);
        btnCode.put(key, keyCode);
        sendKey(keyCode, pressed);
    }

    // ------------------------------------------------------------ injeção

    private void sendKey(int keyCode, boolean down) {
        long t = SystemClock.uptimeMillis();
        int src = InputDevice.SOURCE_GAMEPAD;
        if (keyCode >= KeyEvent.KEYCODE_DPAD_UP && keyCode <= KeyEvent.KEYCODE_DPAD_RIGHT) {
            src |= InputDevice.SOURCE_DPAD;
        }
        KeyEvent e = new KeyEvent(t, t, down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                keyCode, 0, 0, -1, 0, 0, src);
        inject(e);
    }

    private void sendMotion(Map<Integer, Float> axes) {
        long t = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] pp = {new MotionEvent.PointerProperties()};
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_UNKNOWN;
        MotionEvent.PointerCoords[] pc = {new MotionEvent.PointerCoords()};
        for (Map.Entry<Integer, Float> en : axes.entrySet()) {
            pc[0].setAxisValue(en.getKey(), en.getValue());
        }
        MotionEvent e = MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, 1, pp, pc,
                0, 0, 1f, 1f, -1, 0, InputDevice.SOURCE_JOYSTICK, 0);
        inject(e);
        e.recycle();
    }

    private void inject(InputEvent e) {
        try {
            injectMethod.invoke(im, e, 0); // 0 = INJECT_INPUT_EVENT_MODE_ASYNC
        } catch (Throwable t) {
            status = "injeção falhou: " + t;
        }
    }

    private void initInjector() throws Exception {
        Class<?> c;
        try {
            c = Class.forName("android.hardware.input.InputManagerGlobal"); // Android 14+
        } catch (ClassNotFoundException e) {
            c = Class.forName("android.hardware.input.InputManager");
        }
        Method gi = c.getDeclaredMethod("getInstance");
        gi.setAccessible(true);
        im = gi.invoke(null);
        injectMethod = c.getDeclaredMethod("injectInputEvent", InputEvent.class, int.class);
        injectMethod.setAccessible(true);
    }

    // ------------------------------------------------------------ util

    private void parseRanges(String spec) {
        ranges.clear();
        if (spec == null || spec.isEmpty()) return;
        for (String part : spec.split(";")) {
            String[] p = part.split(":");
            if (p.length != 3) continue;
            try {
                ranges.put(Integer.parseInt(p[0]),
                        new float[]{Float.parseFloat(p[1]), Float.parseFloat(p[2])});
            } catch (NumberFormatException ignored) {}
        }
    }

    private void parseProfile(String prof) {
        bindings.clear();
        if (prof == null) return;
        for (String line : prof.split("\n")) {
            String[] p = line.split("\\|", -1);
            if (p.length < 3 || Actions.get(p[0]) == null) continue;
            bindings.put(p[0], new String[]{p[1], p[2]});
        }
    }

    /** Eixos conhecidos + os demais viram AXIS_GENERIC_1.. na ordem (como o Android faz). */
    private void buildAbsMap(String evName) {
        absMap.clear();
        absMap.putAll(KNOWN_ABS);
        TreeSet<Integer> codes = new TreeSet<>();
        try (BufferedReader r = new BufferedReader(
                new FileReader("/sys/class/input/" + evName + "/device/capabilities/abs"))) {
            String line = r.readLine();
            if (line != null) {
                String[] w = line.trim().split("\\s+");
                int bits = android.os.Process.is64Bit() ? 64 : 32;
                for (int i = 0; i < w.length; i++) {
                    long v = Long.parseUnsignedLong(w[w.length - 1 - i], 16);
                    for (int b = 0; b < bits; b++) {
                        if (((v >>> b) & 1L) != 0) codes.add(i * bits + b);
                    }
                }
            }
        } catch (Throwable ignored) {}
        int g = 0;
        for (int c : codes) {
            if (!KNOWN_ABS.containsKey(c) && g < 16) absMap.put(c, MotionEvent.AXIS_GENERIC_1 + g++);
        }
    }

    private String findPath(String hint) {
        File[] fs = new File("/dev/input").listFiles();
        if (fs == null || hint == null) return null;
        Arrays.sort(fs);
        String h = hint.trim().toLowerCase();
        for (File f : fs) {
            if (!f.getName().startsWith("event")) continue;
            if (readName(f.getName()).trim().toLowerCase().equals(h)) return f.getPath();
        }
        for (File f : fs) {
            if (!f.getName().startsWith("event")) continue;
            if (readName(f.getName()).trim().toLowerCase().contains(h)) return f.getPath();
        }
        return null;
    }

    private String readName(String ev) {
        try (BufferedReader r = new BufferedReader(
                new FileReader("/sys/class/input/" + ev + "/device/name"))) {
            String s = r.readLine();
            return s == null ? "?" : s;
        } catch (Throwable t) {
            return "?";
        }
    }
}
