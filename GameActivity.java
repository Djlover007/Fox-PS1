package de.foxps1.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Hier laeuft das Spiel: Bild, Tasten, Menue, Speichern. Eigener Prozess, damit ein Absturz die App nicht mitreisst. */
public class GameActivity extends Activity {
    private static final int OR = 0xFFFF7A1A;
    private static final int PAD_NORMAL = 257, PAD_ANALOG = 517; // Digital-Pad / DualShock

    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private PadView pad;
    private View menu;
    private TextView info;
    private File save;
    private String title = "Spiel";
    private JSONObject opt = new JSONObject();
    private boolean created, ready, resumed, analog, sound, dead;
    private int speed = 1;
    private long playStart;
    private byte[] lastCard = new byte[0];
    private final List<Integer> pads = new ArrayList<>();
    private boolean ltDown, rtDown;

    // ------------------------------------------------------------ Start
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String file = getIntent().getStringExtra("file");
        String dir = getIntent().getStringExtra("dir");
        if (file == null || dir == null || !new File(file).isFile()) { Toast.makeText(this, "Spieldatei nicht gefunden", Toast.LENGTH_LONG).show(); finish(); return; }
        if (getIntent().getStringExtra("title") != null) title = getIntent().getStringExtra("title");
        try { opt = new JSONObject(String.valueOf(getIntent().getStringExtra("opt"))); } catch (Exception e) { opt = new JSONObject(); }
        save = new File(dir, "save"); save.mkdirs();

        String o = opt.optString("orient", "quer");
        setRequestedOrientation("quer".equals(o) ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            : "hoch".equals(o) ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        full();

        root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        SurfaceView sv = new SurfaceView(this); root.addView(sv, match());
        pad = new PadView(this);
        pad.setup((float) opt.optDouble("padSize", 1), (float) opt.optDouble("padAlpha", .6), opt.optBoolean("haptic", true));
        analog = opt.optBoolean("analog", false); sound = opt.optBoolean("sound", true);
        pad.setAnalog(analog);
        pad.setListener(new PadView.Listener() {
            public void key(int code, boolean down) { send(code, down, 0); }
            public void stick(float x, float y) { if (ready) Emu.stick(false, x, y, 0); }
            public void menu() { openMenu(); }
        });
        root.addView(pad, match());
        info = text("Starte …", 16, true); info.setGravity(Gravity.CENTER); root.addView(info, match()); info.setClickable(false);
        setContentView(root);

        List<String> k = new ArrayList<>(), v = new ArrayList<>();
        var(k, v, "pcsx_rearmed_memcard1", "libretro"); var(k, v, "pcsx_rearmed_memcard2", "none");
        var(k, v, "pcsx_rearmed_bios", opt.optBoolean("ownBios", false) ? "auto" : "HLE");
        var(k, v, "pcsx_rearmed_region", opt.optString("region", "auto"));
        var(k, v, "pcsx_rearmed_neon_enhancement_enable", opt.optBoolean("hires", false) ? "enabled" : "disabled");
        var(k, v, "pcsx_rearmed_neon_enhancement_no_main", "disabled");
        var(k, v, "pcsx_rearmed_vibration", "enabled");
        byte[] state = getIntent().getBooleanExtra("resume", false) ? Store.read(new File(save, "auto.state")) : null;
        lastCard = Store.read(new File(save, "card1.mcd")); if (lastCard == null) lastCard = new byte[0];
        int gl = ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getDeviceConfigurationInfo().reqGlEsVersion;
        float hz = getWindowManager().getDefaultDisplay().getRefreshRate();
        try {
            Emu.create(getApplicationInfo().nativeLibraryDir + "/libpcsx_rearmed.so", file,
                new File(getFilesDir(), "system").getAbsolutePath(), save.getAbsolutePath(),
                k.toArray(new String[0]), v.toArray(new String[0]), opt.optString("filter", "normal"), gl >= 0x30000, hz > 0 ? hz : 60f,
                lastCard.length > 0 ? lastCard : null, state, Store.readInt(new File(save, "auto.disc")), this::rumble);
            created = true;
            Emu.sound(sound); Emu.attach(sv); applyViewport();
            h.post(poll); h.postDelayed(cardTimer, 20000);
        } catch (Throwable t) { fail(String.valueOf(t)); }
    }

    private static void var(List<String> k, List<String> v, String a, String b) { k.add(a); v.add(b); }
    private static FrameLayout.LayoutParams match() { return new FrameLayout.LayoutParams(-1, -1); }

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (dead) return;
            String s = Emu.status();
            if (s.startsWith("error")) { fail(s.substring(6)); return; }
            if (!ready && "ready".equals(s)) {
                ready = true; info.setVisibility(View.GONE);
                try { Emu.controller(0, analog ? PAD_ANALOG : PAD_NORMAL); } catch (Exception e) { /* Spiel laeuft auch mit Standard-Pad */ }
                if (resumed && menu == null) laufen(true);
            }
            h.postDelayed(this, ready ? 1500 : 60);
        }
    };

    private void fail(String m) {
        ready = false;
        String t = m.contains("code 1") ? "Das Spiel lässt sich nicht laden. Die Datei ist beschädigt, unvollständig oder kein PS1-Spiel."
            : m.contains("code 2") ? "Dieses Handy unterstützt die nötige Grafik nicht." : "Der Emulator konnte nicht starten.";
        LinearLayout box = panel("Start fehlgeschlagen");
        box.addView(text(t, 15, false)); box.addView(text("Technisch: " + m, 12, false));
        button(box, "Zurück", true, this::finish);
    }

    // ------------------------------------------------------------ Laufen und Pause
    private void laufen(boolean on) {
        if (!ready) return;
        if (on) { Emu.start(); if (playStart == 0) playStart = System.currentTimeMillis(); }
        else { Emu.stop(); countTime(); }
    }
    private void countTime() {
        if (playStart == 0) return;
        long sec = (System.currentTimeMillis() - playStart) / 1000; playStart = 0;
        try {
            File f = new File(save, "play.json"); byte[] d = Store.read(f);
            JSONObject o = d == null ? new JSONObject() : new JSONObject(new String(d, "UTF-8"));
            o.put("secs", o.optLong("secs") + sec); o.put("last", System.currentTimeMillis());
            Store.write(f, o.toString().getBytes("UTF-8"));
        } catch (Exception e) { /* nur Statistik */ }
    }
    @Override protected void onResume() { super.onResume(); resumed = true; full(); if (menu == null) laufen(true); }
    @Override protected void onPause() { resumed = false; if (ready) { pad.setShown(true); laufen(false); autosave(); } super.onPause(); }
    @Override protected void onDestroy() {
        dead = true; h.removeCallbacksAndMessages(null);
        if (created) try { Emu.destroy(); } catch (Throwable t) { /* Prozess endet ohnehin */ }
        super.onDestroy();
        // Eigener Prozess: sauber beenden, damit das naechste Spiel frisch startet
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
    }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); root.post(this::applyViewport); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) full(); }

    private void applyViewport() {
        boolean land = getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT;
        if (land) Emu.viewport(0, 0, 1, 1); else Emu.viewport(0, .07f, 1, .50f);
    }
    @SuppressWarnings("deprecation") private void full() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    // ------------------------------------------------------------ Speichern
    private final Runnable cardTimer = new Runnable() {
        @Override public void run() { if (dead) return; if (ready && resumed && menu == null) saveCard(); h.postDelayed(this, 20000); }
    };
    private void saveCard() {
        try {
            byte[] c = Emu.card();
            if (c.length > 0 && !Arrays.equals(c, lastCard)) { Store.write(new File(save, "card1.mcd"), c); lastCard = c; }
        } catch (Exception e) { android.util.Log.w("FoxPS1", "Speicherkarte", e); }
    }
    private void autosave() { saveCard(); try { writeState("auto"); } catch (Exception e) { android.util.Log.w("FoxPS1", "Autosave", e); } }
    private void writeState(String slot) throws Exception {
        byte[] d = Emu.saveState();
        if (d.length == 0) throw new Exception("leer");
        Store.write(new File(save, slot + ".state"), d);
        Store.write(new File(save, slot + ".disc"), String.valueOf(Emu.disk()).getBytes());
        try {
            Bitmap b = Emu.screenshot(); File f = new File(save, slot + ".jpg");
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 85, o); Store.write(f, o.toByteArray());
        } catch (Exception e) { /* Bild ist nur Beiwerk */ }
    }
    private void readState(String slot) throws Exception {
        byte[] d = Store.read(new File(save, slot + ".state"));
        if (d == null) throw new Exception("Kein Spielstand");
        int disc = Store.readInt(new File(save, slot + ".disc"));
        if (Emu.disks() > 1 && Emu.disk() != disc) Emu.disk(disc);
        if (!Emu.loadState(d)) throw new Exception("Der Spielstand passt nicht zu dieser App-Version");
    }

    // ------------------------------------------------------------ Menue
    private void openMenu() {
        if (!ready || menu != null) return;
        laufen(false); saveCard();
        LinearLayout b = panel(title);
        button(b, "Weiterspielen", true, this::closeMenu);
        button(b, "Speichern und beenden", false, this::finish);
        button(b, "Spielstand speichern", false, () -> slots(true));
        button(b, "Spielstand laden", false, () -> slots(false));
        button(b, "Tempo: " + speed + "×", false, () -> { speed = speed == 1 ? 2 : speed == 2 ? 4 : 1; Emu.speed(speed); reopen(); });
        button(b, "Analog-Stick: " + (analog ? "an" : "aus"), false, () -> {
            analog = !analog; pad.setAnalog(analog);
            try { Emu.stick(false, 0, 0, 0); Emu.controller(0, analog ? PAD_ANALOG : PAD_NORMAL); } catch (Exception e) { say("Umschalten ging nicht"); }
            reopen(); });
        button(b, "Ton: " + (sound ? "an" : "aus"), false, () -> { sound = !sound; Emu.sound(sound); reopen(); });
        int n = 0, cur = 0; try { n = Emu.disks(); cur = Emu.disk(); } catch (Exception e) { /* ohne Wechsel */ }
        if (n > 1) { final int nx = (cur + 1) % n; button(b, "Disc wechseln (jetzt " + (cur + 1) + " von " + n + ")", false, () -> { try { Emu.disk(nx); say("Disc " + (nx + 1) + " eingelegt"); } catch (Exception e) { say("Wechsel ging nicht"); } closeMenu(); }); }
        button(b, "Spiel neu starten", false, () -> ask("Spiel neu starten?", "Nicht gespeicherter Fortschritt geht verloren.", "Neu starten", () -> { try { Emu.reset(); } catch (Exception e) { say("Neustart ging nicht"); } closeMenu(); }));
        zweispaltig(b);
    }
    private void reopen() { dropMenu(); openMenu(); }
    private void dropMenu() { if (menu != null) { root.removeView(menu); menu = null; } }
    private void closeMenu() { dropMenu(); full(); if (resumed) laufen(true); }

    private void slots(final boolean write) {
        LinearLayout b = panel(write ? "Spielstand speichern" : "Spielstand laden");
        String[] s = write ? new String[]{"1", "2", "3", "4"} : new String[]{"auto", "1", "2", "3", "4"};
        for (final String n : s) {
            final File f = new File(save, n + ".state"); final boolean has = f.isFile();
            String name = "auto".equals(n) ? "Automatisch" : "Platz " + n;
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(10), dp(8), dp(12), dp(8)); r.setBackground(bg(0xFF232329, 14));
            ImageView im = new ImageView(this); im.setBackgroundColor(0xFF111114); im.setScaleType(ImageView.ScaleType.CENTER_CROP);
            File pic = new File(save, n + ".jpg"); if (has && pic.isFile()) { BitmapFactory.Options q = new BitmapFactory.Options(); q.inSampleSize = 4; im.setImageBitmap(BitmapFactory.decodeFile(pic.getPath(), q)); }
            r.addView(im, new LinearLayout.LayoutParams(dp(72), dp(54)));
            TextView t = text(name + "\n" + (has ? new SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.GERMANY).format(new Date(f.lastModified())) : "leer"), 14, false);
            t.setPadding(dp(12), 0, 0, 0); r.addView(t); r.setAlpha(has || write ? 1f : .45f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(8); b.addView(r, lp);
            if (!has && !write) continue;
            r.setFocusable(true);
            r.setOnClickListener(x -> {
                Runnable go = () -> {
                    try { if (write) writeState(n); else readState(n); say(write ? "Gespeichert" : "Geladen"); closeMenu(); }
                    catch (Exception e) { say((write ? "Speichern" : "Laden") + " fehlgeschlagen: " + e.getMessage()); }
                };
                if (write && has) ask(name + " überschreiben?", "Der alte Spielstand wird ersetzt.", "Überschreiben", go); else go.run();
            });
        }
        button(b, "Zurück", false, this::reopen);
        zweispaltig(b);
    }
    private boolean quer() { return getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT; }
    /** Im Querformat stehen die Knoepfe nebeneinander, damit nichts unter dem Rand verschwindet. */
    private void zweispaltig(LinearLayout b) {
        if (!quer()) return;
        List<View> v = new ArrayList<>(); for (int i = 1; i < b.getChildCount(); i++) v.add(b.getChildAt(i));
        b.removeViews(1, v.size());
        for (int i = 0; i < v.size(); i += 2) {
            LinearLayout r = new LinearLayout(this); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2); rp.topMargin = dp(8);
            for (int k = i; k < i + 2; k++) {
                View x = k < v.size() ? v.get(k) : new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, k < v.size() ? -2 : 1, 1); if (k > i) lp.leftMargin = dp(8);
                r.addView(x, lp);
            }
            b.addView(r, rp);
        }
        if (v.size() > 0) v.get(0).requestFocus();
    }
    private void ask(String t, String s, String yes, Runnable r) { LinearLayout b = panel(t); b.addView(text(s, 15, false)); button(b, yes, true, r); button(b, "Abbrechen", false, this::reopen); }

    private LinearLayout panel(String head) {
        dropMenu();
        FrameLayout dim = new FrameLayout(this); dim.setBackgroundColor(0xB3000000); dim.setClickable(true);
        ScrollView sc = new ScrollView(this); sc.setBackground(bg(0xFF18181D, 22)); sc.setVerticalScrollBarEnabled(false);
        LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(18), dp(16), dp(18), dp(18));
        TextView t = text(head, 20, true); t.setMaxLines(2); b.addView(t); sc.addView(b);
        int w = Math.min(getResources().getDisplayMetrics().widthPixels - dp(40), dp(quer() ? 600 : 400));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, -2, Gravity.CENTER); lp.topMargin = lp.bottomMargin = dp(12);
        dim.addView(sc, lp); root.addView(dim, match()); menu = dim;
        return b;
    }
    private void button(LinearLayout b, String s, boolean pri, final Runnable r) {
        TextView t = text(s, 16, true); t.setGravity(Gravity.CENTER); t.setPadding(dp(12), dp(13), dp(12), dp(13)); t.setTextColor(pri ? 0xFF1B0C02 : 0xFFF4F4F6); t.setBackground(bg(pri ? OR : 0xFF232329, 14));
        t.setFocusable(true); t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(8); b.addView(t, lp);
        if (pri) t.requestFocus();
    }
    private TextView text(String s, int sp, boolean bold) { TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(0xFFF4F4F6); if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); return t; }
    private android.graphics.drawable.Drawable bg(int col, int r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(col); g.setCornerRadius(dp(r));
        GradientDrawable f = new GradientDrawable(); f.setColor(col); f.setCornerRadius(dp(r)); f.setStroke(dp(3), 0xFFFFFFFF);
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, f); s.addState(new int[]{}, g); return s;
    }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ------------------------------------------------------------ Eingaben
    private void send(int code, boolean down, int port) { if (ready) Emu.key(down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP, code, port); }
    private void rumble(float s) {
        if (!opt.optBoolean("haptic", true)) return;
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE); if (v == null) return;
        if (s <= .01f) { v.cancel(); return; }
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(400, Math.max(1, Math.min(255, (int) (s * 255))))); else v.vibrate(120);
    }
    private static boolean isPad(InputDevice d) {
        if (d == null) return false; int s = d.getSources();
        return (s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }
    private int port(InputDevice d) { int i = pads.indexOf(d.getId()); if (i < 0) { pads.add(d.getId()); i = pads.size() - 1; } return Math.min(i, 1); }

    /** Android nennt Tasten nach Xbox-Art: A liegt unten, das ist auf der PlayStation das Kreuz. */
    private static int map(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_BUTTON_A: return KeyEvent.KEYCODE_BUTTON_B;
            case KeyEvent.KEYCODE_BUTTON_B: return KeyEvent.KEYCODE_BUTTON_A;
            case KeyEvent.KEYCODE_BUTTON_X: return KeyEvent.KEYCODE_BUTTON_Y;
            case KeyEvent.KEYCODE_BUTTON_Y: return KeyEvent.KEYCODE_BUTTON_X;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_BUTTON_R2:
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_BUTTON_THUMBL: case KeyEvent.KEYCODE_BUTTON_THUMBR:
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: return k;
            default: return 0;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_BUTTON_MODE) {
            if (!down) { if (menu != null && ready) closeMenu(); else if (menu != null || !ready) finish(); else openMenu(); }
            return true;
        }
        if (menu != null) {
            if (k == KeyEvent.KEYCODE_BUTTON_A) return super.dispatchKeyEvent(new KeyEvent(e.getAction(), KeyEvent.KEYCODE_DPAD_CENTER));
            if (k == KeyEvent.KEYCODE_BUTTON_B) { if (!down) { if (ready) closeMenu(); else finish(); } return true; }
            return super.dispatchKeyEvent(e);
        }
        if (isPad(e.getDevice()) && map(k) != 0) {
            if (down) pad.setShown(false);
            if (e.getRepeatCount() == 0) send(map(k), down, port(e.getDevice()));
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (menu == null && ready && isPad(e.getDevice()) && e.getAction() == MotionEvent.ACTION_MOVE) {
            int p = port(e.getDevice());
            float x = dead(e.getAxisValue(MotionEvent.AXIS_X)), y = dead(e.getAxisValue(MotionEvent.AXIS_Y));
            float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X), hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if (analog && p == 0) { Emu.stick(false, x, y, p); Emu.stick(true, dead(e.getAxisValue(MotionEvent.AXIS_Z)), dead(e.getAxisValue(MotionEvent.AXIS_RZ)), p); }
            else { if (hx == 0) hx = Math.abs(x) > .5f ? Math.signum(x) : 0; if (hy == 0) hy = Math.abs(y) > .5f ? Math.signum(y) : 0; }
            Emu.hat(hx, hy, p);
            boolean lt = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)) > .4f;
            boolean rt = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)) > .4f;
            if (lt != ltDown) { ltDown = lt; send(KeyEvent.KEYCODE_BUTTON_L2, lt, p); }
            if (rt != rtDown) { rtDown = rt; send(KeyEvent.KEYCODE_BUTTON_R2, rt, p); }
            if (x != 0 || y != 0 || hx != 0 || hy != 0 || lt || rt) pad.setShown(false);
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private static float dead(float v) { return Math.abs(v) < .15f ? 0 : v; }
}
