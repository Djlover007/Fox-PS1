package de.foxps1.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Tasten auf dem Bildschirm. Mehrere Finger gleichzeitig, Rutschen von Taste zu Taste geht auch. */
public class PadView extends View {
    public interface Listener {
        void key(int code, boolean down);
        void stick(float x, float y);
        void menu();
    }

    private static class Btn {
        final int code; final String label; final boolean round; float x, y, w, h;
        Btn(int code, String label, boolean round) { this.code = code; this.label = label; this.round = round; }
        boolean hit(float px, float py, float slack) {
            if (round) return Math.hypot(px - x, py - y) < w / 2 * slack;
            return Math.abs(px - x) < w / 2 * slack && Math.abs(py - y) < h / 2 * (slack + .15f);
        }
    }

    private static final int CROSS = KeyEvent.KEYCODE_BUTTON_B, CIRCLE = KeyEvent.KEYCODE_BUTTON_A,
        SQUARE = KeyEvent.KEYCODE_BUTTON_Y, TRIANGLE = KeyEvent.KEYCODE_BUTTON_X;

    private final List<Btn> btns = new ArrayList<>();
    private final Btn menu = new Btn(0, "", true);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private Set<Integer> down = new HashSet<>();
    private float dx, dy, dr, sx, sy, sr, kx, ky, size = 1f, alpha = .6f;
    private boolean analog, haptic = true, shown = true;
    private int stickPointer = -1;
    private boolean menuDown;
    private Listener l;

    public PadView(Context c) {
        super(c);
        btns.add(new Btn(TRIANGLE, "", true)); btns.add(new Btn(CIRCLE, "", true));
        btns.add(new Btn(CROSS, "", true)); btns.add(new Btn(SQUARE, "", true));
        btns.add(new Btn(KeyEvent.KEYCODE_BUTTON_L1, "L1", false)); btns.add(new Btn(KeyEvent.KEYCODE_BUTTON_L2, "L2", false));
        btns.add(new Btn(KeyEvent.KEYCODE_BUTTON_R1, "R1", false)); btns.add(new Btn(KeyEvent.KEYCODE_BUTTON_R2, "R2", false));
        btns.add(new Btn(KeyEvent.KEYCODE_BUTTON_SELECT, "SELECT", false)); btns.add(new Btn(KeyEvent.KEYCODE_BUTTON_START, "START", false));
        setContentDescription("Spieltasten");
    }

    public void setListener(Listener l) { this.l = l; }
    public void setup(float size, float alpha, boolean haptic) { this.size = size; this.alpha = alpha; this.haptic = haptic; place(); }
    public void setAnalog(boolean on) { analog = on; place(); }
    public void setShown(boolean on) { if (shown != on) { shown = on; if (!on) release(); invalidate(); } }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { place(); }

    private void set(int i, float x, float y, float w, float h) { Btn b = btns.get(i); b.x = x; b.y = y; b.w = w; b.h = h; }

    private void place() {
        float W = getWidth(), H = getHeight(), d = getResources().getDisplayMetrics().density;
        if (W == 0) return;
        boolean land = W > H;
        // Einheit: im Querformat an der Hoehe, im Hochformat an der Breite ausgerichtet
        float u = Math.min(land ? H / 360f : W / 380f, 1.6f * d) * size;
        float m = 18 * u, bs = 56 * u, off = 46 * u;
        dr = 68 * u;
        float base = land ? H - m - dr : H * .70f;
        dx = m + dr + (land ? 14 * u : 0); dy = base;
        float ax = W - m - dr - (land ? 14 * u : 0), ay = base;
        if (land && analog) { dy -= 34 * u; ay -= 34 * u; }
        set(0, ax, ay - off, bs, bs); set(1, ax + off, ay, bs, bs); set(2, ax, ay + off, bs, bs); set(3, ax - off, ay, bs, bs);
        float sw = 62 * u, sh = 36 * u, top = land ? 28 * u : H * .70f - dr - 48 * u;
        set(4, dx - 34 * u, top, sw, sh); set(5, dx + 34 * u, top, sw, sh);
        set(6, ax + 34 * u, top, sw, sh); set(7, ax - 34 * u, top, sw, sh);
        float by = land ? H - 24 * u : H - 40 * u;
        set(8, W / 2 - 46 * u, by, 78 * u, 28 * u); set(9, W / 2 + 46 * u, by, 78 * u, 28 * u);
        sr = 44 * u; sx = land ? dx + 118 * u : W / 2; sy = land ? H - m - sr : H * .70f + dr + 52 * u;
        kx = sx; ky = sy;
        menu.w = menu.h = 40 * d; menu.x = W / 2; menu.y = (land ? 24 : 46) * d;
        invalidate();
    }

    private int a(float f) { return Math.max(0, Math.min(255, (int) (255 * f))); }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(a(.5f), 17, 17, 20)); c.drawCircle(menu.x, menu.y, menu.w / 2, p);
        p.setColor(Color.argb(a(.85f), 255, 122, 26));
        for (int i = -1; i <= 1; i++) { rf.set(menu.x - 9 * d, menu.y + (i * 6 - 1.2f) * d, menu.x + 9 * d, menu.y + (i * 6 + 1.2f) * d); c.drawRoundRect(rf, 2 * d, 2 * d, p); }
        if (!shown) return;
        // Steuerkreuz
        p.setColor(Color.argb(a(alpha * .45f), 30, 30, 36)); c.drawCircle(dx, dy, dr, p);
        float t = dr * .32f, q = dr * .92f;
        int[] codes = {KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT};
        for (int i = 0; i < 4; i++) {
            c.save(); c.rotate(i * 90, dx, dy);
            boolean on = down.contains(codes[i]);
            p.setColor(on ? Color.argb(a(alpha + .3f), 255, 122, 26) : Color.argb(a(alpha), 74, 74, 84));
            path.reset(); path.moveTo(dx - t, dy - q); path.lineTo(dx + t, dy - q); path.lineTo(dx + t, dy - t); path.lineTo(dx, dy - t * .15f); path.lineTo(dx - t, dy - t); path.close();
            c.drawPath(path, p);
            p.setColor(Color.argb(a(alpha + .1f), 235, 235, 240));
            path.reset(); path.moveTo(dx, dy - q * .84f); path.lineTo(dx + t * .42f, dy - q * .62f); path.lineTo(dx - t * .42f, dy - q * .62f); path.close();
            c.drawPath(path, p); c.restore();
        }
        for (Btn b : btns) {
            boolean on = down.contains(b.code);
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? Color.argb(a(alpha + .3f), 255, 122, 26) : Color.argb(a(alpha), 44, 44, 52));
            if (b.round) { c.drawCircle(b.x, b.y, b.w / 2, p); shape(c, b); }
            else {
                rf.set(b.x - b.w / 2, b.y - b.h / 2, b.x + b.w / 2, b.y + b.h / 2); c.drawRoundRect(rf, b.h / 2, b.h / 2, p);
                p.setColor(Color.argb(a(alpha + .3f), 240, 240, 245)); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true);
                p.setTextSize(b.h * .42f); c.drawText(b.label, b.x, b.y + b.h * .15f, p);
            }
        }
        if (analog) {
            p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(a(alpha * .7f), 44, 44, 52)); c.drawCircle(sx, sy, sr, p);
            p.setColor(stickPointer >= 0 ? Color.argb(a(alpha + .3f), 255, 122, 26) : Color.argb(a(alpha + .1f), 120, 120, 132)); c.drawCircle(kx, ky, sr * .55f, p);
        }
    }

    private void shape(Canvas c, Btn b) {
        float r = b.w * .2f; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(b.w * .065f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        int al = a(alpha + .35f);
        if (b.code == TRIANGLE) { p.setColor(Color.argb(al, 90, 214, 160)); path.reset(); path.moveTo(b.x, b.y - r * 1.1f); path.lineTo(b.x + r * 1.1f, b.y + r * .8f); path.lineTo(b.x - r * 1.1f, b.y + r * .8f); path.close(); c.drawPath(path, p); }
        else if (b.code == CIRCLE) { p.setColor(Color.argb(al, 255, 110, 100)); c.drawCircle(b.x, b.y, r, p); }
        else if (b.code == CROSS) { p.setColor(Color.argb(al, 130, 170, 255)); c.drawLine(b.x - r, b.y - r, b.x + r, b.y + r, p); c.drawLine(b.x + r, b.y - r, b.x - r, b.y + r, p); }
        else { p.setColor(Color.argb(al, 240, 150, 220)); c.drawRect(b.x - r, b.y - r, b.x + r, b.y + r, p); }
        p.setStyle(Paint.Style.FILL);
    }

    private void release() { for (int k : down) if (l != null) l.key(k, false); down = new HashSet<>(); stickPointer = -1; kx = sx; ky = sy; if (l != null && analog) l.stick(0, 0); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked(), ix = e.getActionIndex();
        if (act == MotionEvent.ACTION_CANCEL) { release(); invalidate(); return true; }
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            if (menu.hit(e.getX(ix), e.getY(ix), 1.3f)) menuDown = true;
            else if (!shown) setShown(true);
            else if (analog && stickPointer < 0 && Math.hypot(e.getX(ix) - sx, e.getY(ix) - sy) < sr * 1.3f) stickPointer = e.getPointerId(ix);
        }
        boolean up = act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP;
        if (up && menuDown) {
            menuDown = false;
            if (menu.hit(e.getX(ix), e.getY(ix), 1.5f)) { release(); invalidate(); if (l != null) l.menu(); return true; }
        }
        if (up && stickPointer == e.getPointerId(ix)) { stickPointer = -1; kx = sx; ky = sy; if (l != null) l.stick(0, 0); }
        Set<Integer> now = new HashSet<>();
        if (shown) for (int i = 0; i < e.getPointerCount(); i++) {
            if (up && i == ix) continue;
            float x = e.getX(i), y = e.getY(i);
            if (e.getPointerId(i) == stickPointer) {
                float vx = (x - sx) / sr, vy = (y - sy) / sr, n = (float) Math.hypot(vx, vy);
                if (n > 1) { vx /= n; vy /= n; }
                kx = sx + vx * sr; ky = sy + vy * sr; if (l != null) l.stick(vx, vy);
                continue;
            }
            double r = Math.hypot(x - dx, y - dy);
            if (r < dr * 1.35 && r > dr * .18) {
                double g = Math.toDegrees(Math.atan2(y - dy, x - dx));
                if (g > -67.5 && g < 67.5) now.add(KeyEvent.KEYCODE_DPAD_RIGHT);
                if (g > 112.5 || g < -112.5) now.add(KeyEvent.KEYCODE_DPAD_LEFT);
                if (g > 22.5 && g < 157.5) now.add(KeyEvent.KEYCODE_DPAD_DOWN);
                if (g < -22.5 && g > -157.5) now.add(KeyEvent.KEYCODE_DPAD_UP);
                continue;
            }
            for (Btn b : btns) if (b.hit(x, y, 1.18f)) now.add(b.code);
        }
        boolean fresh = false;
        for (int k : now) if (!down.contains(k)) { fresh = true; if (l != null) l.key(k, true); }
        for (int k : down) if (!now.contains(k)) if (l != null) l.key(k, false);
        down = now;
        if (fresh && haptic) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        invalidate();
        return true;
    }
}
