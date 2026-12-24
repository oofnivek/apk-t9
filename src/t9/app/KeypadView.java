package t9.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

/** Draws the keypad and turns touches into key events. Knows nothing about text. */
final class KeypadView extends View {
    static final char LEFT = '<', RIGHT = '>', CLEAR = 'C', ENTER = 'E', T9 = 'T';

    interface Listener {
        void onPress(char key);
        void onTap(char key);
        void onHold(char key);
        /** Always follows onPress, after any onTap/onHold. */
        void onRelease();
        void onPick(int index);
    }

    private static final int HOLD_MS = 400, REPEAT_MS = 60;
    private static final String CONTROLS = "CE<>T", PAD = "123456789*0#";

    // Colours in the style of Samsung Keyboard's light and dark themes.
    private boolean dark;
    private int body, key, keyDown, ctrl, ctrlDown, ink, subInk, accent;

    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float dp;
    private final char[] codes = (CONTROLS + PAD).toCharArray();
    private final RectF[] rects = new RectF[codes.length];
    private final RectF lcd = new RectF();
    private float rowH;
    private int bottomInset;

    private String mode = "", starLabel = "";
    private String[] choices = {};  // characters or words in the display
    private float[] edges = {0};    // choice i spans edges[i]..edges[i + 1]
    private int selected;
    private boolean t9, upper, digits;
    private String starKey = "*", hashKey = "#";

    private int pressed = -1, pointer = -1;
    private boolean held;

    private final Runnable hold = new Runnable() { public void run() {
        if (pressed < 0) return;
        char k = codes[pressed];
        boolean repeats = k == CLEAR || k == LEFT || k == RIGHT;
        if (!held) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        held = true;
        if (repeats) { listener.onTap(k); handler.postDelayed(this, REPEAT_MS); }
        else listener.onHold(k);
    }};

    KeypadView(Context c, Listener l) {
        super(c);
        listener = l;
        dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < rects.length; i++) rects[i] = new RectF();
        loadColors(getResources().getConfiguration());
    }

    private void loadColors(Configuration c) {
        dark = (c.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        body = dark ? Color.rgb(23, 23, 26) : Color.rgb(233, 235, 239);
        key = dark ? Color.rgb(62, 62, 67) : Color.rgb(255, 255, 255);
        keyDown = dark ? Color.rgb(98, 98, 104) : Color.rgb(200, 204, 212);
        ctrl = dark ? Color.rgb(42, 42, 46) : Color.rgb(209, 213, 220);
        ctrlDown = dark ? Color.rgb(78, 78, 84) : Color.rgb(178, 183, 193);
        ink = dark ? Color.rgb(250, 250, 250) : Color.rgb(28, 28, 30);
        subInk = dark ? Color.rgb(182, 182, 188) : Color.rgb(95, 98, 105);
        accent = dark ? Color.rgb(62, 145, 255) : Color.rgb(3, 105, 220);
    }

    @Override protected void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        loadColors(c);
        invalidate();
    }

    boolean isDark() { return dark; }

    int background() { return body; }

    /** choices are shown in the display; selected is the highlighted one, or -1 for a plain message. */
    void show(String mode, boolean t9, boolean upper, boolean digits, String starKey, String hashKey,
              String starLabel, String[] choices, int selected) {
        this.mode = mode; this.t9 = t9; this.upper = upper; this.digits = digits;
        this.starKey = starKey; this.hashKey = hashKey;
        this.starLabel = starLabel; this.choices = choices; this.selected = selected;
        layoutChoices();
        invalidate();
    }

    /** Sizes each choice, then scrolls so the selected one is visible. */
    private void layoutChoices() {
        int n = choices.length;
        edges = new float[n + 1];
        float room = lcd.width() - modeWidth();
        paint.setTextSize(lcd.height() * 0.55f);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        for (int i = 0; i < n; i++) {
            float w = choices[i].length() == 1 ? Math.min(40 * dp, room / n)
                    : paint.measureText(choices[i]) + 14 * dp;
            edges[i + 1] = edges[i] + w;
        }
        int first = 0;
        while (selected >= 0 && first < selected && edges[selected + 1] - edges[first] > room) first++;
        float shift = lcd.left - edges[first];
        for (int i = 0; i <= n; i++) edges[i] += shift;
    }

    // ---- layout ----

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); requestApplyInsets(); }

    @Override protected void onDetachedFromWindow() { cancelTouch(); super.onDetachedFromWindow(); }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets in) {
        // targetSdk 35+ may draw the keyboard behind the navigation bar
        int b = in.getSystemWindowInsetBottom();
        if (b != bottomInset) { bottomInset = b; requestLayout(); }
        return in;
    }

    @Override protected void onMeasure(int ws, int hs) {
        int screenH = getResources().getDisplayMetrics().heightPixels;
        rowH = Math.min(54 * dp, screenH * 0.55f / 4.7f);
        setMeasuredDimension(MeasureSpec.getSize(ws), Math.round(rowH * 4.7f + 4 * dp) + bottomInset);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float gap = 3 * dp, y = 4 * dp;
        lcd.set(gap * 2, y, w - gap * 2, y + rowH * 0.7f - gap);
        y += rowH * 0.7f;
        // Right-hand column: delete, enter, both arrows sharing a cell, T9 on/off.
        float col4 = w * 0.75f;
        for (int i = 0; i < 5; i++) {
            int row = i < 3 ? i : i - 1;
            float l = i == 3 ? w * 0.875f : col4, r = i == 2 ? w * 0.875f : w;
            rects[i].set(l + gap, y + row * rowH + gap, r - gap, y + (row + 1) * rowH - gap);
        }
        for (int i = 0; i < 12; i++) {
            int col = i % 3, row = i / 3;
            rects[5 + i].set(w * col / 4f + gap, y + row * rowH + gap,
                    w * (col + 1) / 4f - gap, y + (row + 1) * rowH - gap);
        }
        layoutChoices();
    }

    // ---- drawing ----

    @Override protected void onDraw(Canvas c) {
        c.drawColor(body);
        drawLcd(c);
        for (int i = 0; i < codes.length; i++) {
            RectF r = rects[i];
            boolean control = i < 5, down = i == pressed;
            boolean lit = codes[i] == T9 && t9 && !down;  // highlighted while T9 is on
            paint.setColor(lit ? accent : control ? (down ? ctrlDown : ctrl) : (down ? keyDown : key));
            c.drawRoundRect(r, 10 * dp, 10 * dp, paint);
            if (control) drawControl(c, codes[i], r); else drawPadKey(c, codes[i], r);
        }
    }

    private void drawLcd(Canvas c) {
        float size = lcd.height() * 0.55f;
        text(c, mode, lcd.right - modeWidth() / 2, lcd.centerY(), size * 0.8f, subInk, false);
        c.save();
        c.clipRect(lcd.left, lcd.top, lcd.right - modeWidth(), lcd.bottom);
        for (int i = 0; i < choices.length; i++) {
            float l = edges[i], r = edges[i + 1];
            boolean on = i == selected;
            if (on) {
                paint.setColor(accent);
                c.drawRoundRect(l, lcd.top + 2 * dp, r, lcd.bottom - 2 * dp, 8 * dp, 8 * dp, paint);
            }
            text(c, choices[i], (l + r) / 2, lcd.centerY(), size, on ? Color.WHITE : ink, on);
        }
        c.restore();
    }

    private float modeWidth() { return 48 * dp; }

    private void drawControl(Canvas c, char k, RectF r) {
        float s = r.height() * 0.24f, x = r.centerX(), y = r.centerY();
        if (k == LEFT || k == RIGHT) {
            float d = k == LEFT ? -s : s;
            Path p = new Path();
            p.moveTo(x + d, y); p.lineTo(x - d * 0.7f, y - s); p.lineTo(x - d * 0.7f, y + s); p.close();
            paint.setColor(ink);
            c.drawPath(p, paint);
        } else if (k == CLEAR) {
            Path p = new Path();
            p.moveTo(x - s * 1.6f, y); p.lineTo(x - s * 0.7f, y - s); p.lineTo(x + s * 1.4f, y - s);
            p.lineTo(x + s * 1.4f, y + s); p.lineTo(x - s * 0.7f, y + s); p.close();
            paint.setColor(ink);
            c.drawPath(p, paint);
            text(c, "×", x + s * 0.3f, y, s * 2.2f, ctrl, true);
        } else if (k == ENTER) {
            // Drawn rather than typed: the font's ↵ is tiny.
            float mid = y + s * 0.4f, t = s * 0.17f, neck = x - s * 0.6f, right = x + s * 1.4f;
            Path p = new Path();
            p.moveTo(x - s * 1.6f, mid); p.lineTo(neck, mid - s * 0.8f); p.lineTo(neck, mid - t);
            p.lineTo(right - 2 * t, mid - t); p.lineTo(right - 2 * t, y - s); p.lineTo(right, y - s);
            p.lineTo(right, mid + t); p.lineTo(neck, mid + t); p.lineTo(neck, mid + s * 0.8f); p.close();
            paint.setColor(ink);
            c.drawPath(p, paint);
        } else {
            text(c, t9 ? "T9 on" : "T9 off", x, y - r.height() * 0.12f, r.height() * 0.34f, t9 ? Color.WHITE : ink, true);
            text(c, "hold", x, y + r.height() * 0.24f, r.height() * 0.24f, t9 ? Color.WHITE : subInk, false);
        }
    }

    private void drawPadKey(Canvas c, char k, RectF r) {
        String main = k == '*' ? starKey : k == '#' ? hashKey : String.valueOf(k), sub = "";
        if (!digits) {
            if (k == '1') sub = ".,?!";
            else if (k == '0') sub = "space";
            else if (k == '*') sub = starLabel;
            else if (k == '#') sub = "Aa 123";
            else {
                sub = MultiTap.charsFor(k).replace(String.valueOf(k), "");
                if (upper) sub = sub.toUpperCase(java.util.Locale.ROOT);
            }
        } else if (k == '#') sub = "abc";
        float h = r.height();
        if (sub.isEmpty()) { text(c, main, r.centerX(), r.centerY(), h * 0.46f, ink, false); return; }
        text(c, main, r.left + r.width() * 0.24f, r.centerY(), h * 0.46f, ink, false);
        text(c, sub, r.left + r.width() * 0.66f, r.centerY(), h * 0.32f, subInk, false);
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, boolean bold) {
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        c.drawText(s, x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }

    // ---- touch ----

    @Override public boolean onTouchEvent(MotionEvent e) {
        int i = e.getActionIndex();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                finishPress(true);  // fast two-thumb typing: the earlier key counts now
                press(e.getX(i), e.getY(i), e.getPointerId(i));
                return true;
            case MotionEvent.ACTION_MOVE:
                int p = pressed < 0 ? -1 : e.findPointerIndex(pointer);
                if (p >= 0) {
                    RectF r = rects[pressed];
                    float slop = 20 * dp, x = e.getX(p), y = e.getY(p);
                    if (x < r.left - slop || x > r.right + slop || y < r.top - slop || y > r.bottom + slop)
                        finishPress(false);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerId(i) == pointer) finishPress(true);
                return true;
            case MotionEvent.ACTION_CANCEL:
                finishPress(false);
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void press(float x, float y, int id) {
        if (y < lcd.bottom) {
            if (x >= lcd.right - modeWidth()) return;  // just an indicator
            for (int i = 0; i < choices.length; i++)
                if (x >= edges[i] && x < edges[i + 1]) { listener.onPick(i); return; }
            return;
        }
        for (int i = 0; i < rects.length; i++) {
            RectF r = rects[i];
            float g = 3 * dp;  // no dead gaps between keys
            if (x < r.left - g || x > r.right + g || y < r.top - g || y > r.bottom + g) continue;
            pressed = i; pointer = id; held = false;
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            listener.onPress(codes[i]);
            handler.postDelayed(hold, HOLD_MS);
            invalidate();
            return;
        }
    }

    private void finishPress(boolean tap) {
        if (pressed < 0) return;
        handler.removeCallbacks(hold);
        char k = codes[pressed];
        pressed = -1; pointer = -1;
        if (tap && !held) listener.onTap(k);
        listener.onRelease();
        invalidate();
    }

    /** Drops the current press without typing anything. */
    void cancelTouch() { finishPress(false); }
}
