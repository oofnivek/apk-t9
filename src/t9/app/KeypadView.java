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
    static final char ENTER = 'E', T9 = 'T';

    interface Listener {
        void onPress(char key);
        /** Keys are named by what is marked on them. */
        void tapPad(char key);
        /** Repeats for - and . while held; first is true once per press. */
        void holdPad(char key, boolean first);
        /** Always follows onPress, after any tapPad/holdPad. */
        void onRelease();
        void onPick(int index);
    }

    private static final int HOLD_MS = 400, REPEAT_MS = 60;
    private static final float ROWS = 5.7f;  // the display is 0.7 of a row
    private static final String KEYS = "T/*-789+456123E0.";
    /** Column, row, columns wide and rows high of each key: the shape of a real numpad. */
    private static final int[][] CELLS = {
        {0, 0, 1, 1}, {1, 0, 1, 1}, {2, 0, 1, 1}, {3, 0, 1, 1},
        {0, 1, 1, 1}, {1, 1, 1, 1}, {2, 1, 1, 1}, {3, 1, 1, 2},
        {0, 2, 1, 1}, {1, 2, 1, 1}, {2, 2, 1, 1},
        {0, 3, 1, 1}, {1, 3, 1, 1}, {2, 3, 1, 1}, {3, 3, 1, 2},
        {0, 4, 2, 1}, {2, 4, 1, 1},
    };

    // Colours in the style of Samsung Keyboard's light and dark themes.
    private boolean dark;
    private int body, key, keyDown, ctrl, ctrlDown, ink, subInk, accent;

    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float dp;
    private final char[] codes = KEYS.toCharArray();
    private final RectF[] rects = new RectF[codes.length];
    private final RectF lcd = new RectF();
    private float rowH;
    private int bottomInset;

    private String mode = "", plusLabel = "";
    private String[] choices = {};  // characters or words in the display
    private float[] edges = {0};    // choice i spans edges[i]..edges[i + 1]
    private int selected;
    private boolean t9, upper, digits, phoneLetters;
    private String slashKey = "/", starKey = "*";  // what they type in 123 mode

    private int pressed = -1, pointer = -1;
    private boolean held;

    private final Runnable hold = new Runnable() { public void run() {
        if (pressed < 0) return;
        char k = codes[pressed];
        boolean first = !held;
        if (first) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        held = true;
        listener.holdPad(k, first);
        if (k == '-' || k == '.') handler.postDelayed(this, REPEAT_MS);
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
    void show(String mode, boolean t9, boolean upper, boolean digits, boolean phoneLetters, String slashKey, String starKey,
              String plusLabel, String[] choices, int selected) {
        this.mode = mode; this.t9 = t9; this.upper = upper; this.digits = digits;
        this.phoneLetters = phoneLetters;
        this.slashKey = slashKey; this.starKey = starKey;
        this.plusLabel = plusLabel; this.choices = choices; this.selected = selected;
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
        rowH = Math.min(50 * dp, screenH * 0.55f / ROWS);
        setMeasuredDimension(MeasureSpec.getSize(ws), Math.round(rowH * ROWS + 4 * dp) + bottomInset);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float gap = 3 * dp, y = 4 * dp;
        lcd.set(gap * 2, y, w - gap * 2, y + rowH * 0.7f - gap);
        y += rowH * 0.7f;
        for (int i = 0; i < rects.length; i++) {
            int[] k = CELLS[i];
            rects[i].set(w * k[0] / 4f + gap, y + k[1] * rowH + gap,
                    w * (k[0] + k[2]) / 4f - gap, y + (k[1] + k[3]) * rowH - gap);
        }
        layoutChoices();
    }

    // ---- drawing ----

    @Override protected void onDraw(Canvas c) {
        c.drawColor(body);
        drawLcd(c);
        for (int i = 0; i < codes.length; i++) {
            RectF r = rects[i];
            boolean control = "T/*-+E".indexOf(codes[i]) >= 0, down = i == pressed;
            boolean lit = codes[i] == T9 && t9 && !down;  // highlighted while T9 is on
            paint.setColor(lit ? accent : control ? (down ? ctrlDown : ctrl) : (down ? keyDown : key));
            c.drawRoundRect(r, 10 * dp, 10 * dp, paint);
            drawKey(c, codes[i], r);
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

    private void drawKey(Canvas c, char k, RectF r) {
        float h = rowH - 6 * dp, x = r.centerX(), y = r.centerY();  // h: tall keys use normal text sizes
        if (k == T9) {
            text(c, t9 ? "T9 on" : "T9 off", x, y - h * 0.12f, h * 0.34f, t9 ? Color.WHITE : ink, true);
            text(c, "hold", x, y + h * 0.24f, h * 0.24f, t9 ? Color.WHITE : subInk, false);
        } else if (k == ENTER) drawEnter(c, x, y, h * 0.24f);
        else if (k == '-') {
            text(c, "-", r.left + r.width() * 0.24f, y, h * 0.46f, ink, false);
            float dx = r.left + r.width() * 0.66f;
            drawDelete(c, dx, digits ? y - h * 0.14f : y, h * (digits ? 0.17f : 0.24f));
            if (digits) text(c, "hold", dx, y + h * 0.24f, h * 0.24f, subInk, false);
        } else {
            String main = digits && k == '/' ? slashKey : digits && k == '*' ? starKey : String.valueOf(k);
            String sub = label(k);
            if (sub.isEmpty()) text(c, main, x, y, h * 0.46f, ink, false);
            else if (k == '+') {
                text(c, main, x, y - h * 0.24f, h * 0.46f, ink, false);
                text(c, sub, x, y + h * 0.24f, h * 0.32f, subInk, false);
            } else {
                text(c, main, r.left + r.width() * 0.24f, y, h * 0.46f, ink, false);
                text(c, sub, r.left + r.width() * 0.66f, y, h * 0.32f, subInk, false);
            }
        }
    }

    /** The small text on a key: what it does besides typing its own character. */
    private String label(char k) {
        if (digits) return k == '*' ? "abc" : "";
        if (k == '/' || k == '.') return ",?!";
        if (k == '*') return "Aa 123";
        if (k == '+') return plusLabel;
        if (k == '0') return "space";
        char letter = MultiTap.swapRows(k, phoneLetters);
        if (letter == '1') return "";
        String s = MultiTap.lettersFor(letter);
        return upper ? s.toUpperCase(java.util.Locale.ROOT) : s;
    }

    private void drawDelete(Canvas c, float x, float y, float s) {
        Path p = new Path();
        p.moveTo(x - s * 1.6f, y); p.lineTo(x - s * 0.7f, y - s); p.lineTo(x + s * 1.4f, y - s);
        p.lineTo(x + s * 1.4f, y + s); p.lineTo(x - s * 0.7f, y + s); p.close();
        paint.setColor(ink);
        c.drawPath(p, paint);
        text(c, "×", x + s * 0.3f, y, s * 2.2f, ctrl, true);
    }

    /** Drawn rather than typed: the font's ↵ is tiny. */
    private void drawEnter(Canvas c, float x, float y, float s) {
        float mid = y + s * 0.4f, t = s * 0.17f, neck = x - s * 0.6f, right = x + s * 1.4f;
        Path p = new Path();
        p.moveTo(x - s * 1.6f, mid); p.lineTo(neck, mid - s * 0.8f); p.lineTo(neck, mid - t);
        p.lineTo(right - 2 * t, mid - t); p.lineTo(right - 2 * t, y - s); p.lineTo(right, y - s);
        p.lineTo(right, mid + t); p.lineTo(neck, mid + t); p.lineTo(neck, mid + s * 0.8f); p.close();
        paint.setColor(ink);
        c.drawPath(p, paint);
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
        if (tap && !held) listener.tapPad(k);
        listener.onRelease();
        invalidate();
    }

    /** Drops the current press without typing anything. */
    void cancelTouch() { finishPress(false); }
}
