package t9.app;

import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Nokia-style input. T9 mode: one press per letter, * steps through the matching words.
 * Multi-tap mode: press 2 three times for "c".
 */
public class KeypadService extends InputMethodService implements KeypadView.Listener {
    private static final int LOWER = 0, ONCE = 1, CAPS = 2;
    private static final int NEXT_LETTER_MS = 1000;
    static final String PREFS = "t9", PREDICT = "predict";

    private final MultiTap tap = new MultiTap();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private KeypadView view;
    private int letterCase = LOWER;
    private boolean manualCase;    // chosen with #, so auto-capitals must not undo it
    private boolean pendingUpper;
    private boolean digits;
    private int inputType, imeOptions;

    private boolean predict;       // T9 rather than multi-tap
    private String word = "";      // digits of the T9 word being typed
    private Dictionary.Match match;
    private int choice;
    private StringBuilder spelling;  // non-null while spelling a word T9 doesn't know

    private final Runnable timeout = new Runnable() { public void run() { commitPending(); refresh(); }};

    // ---- lifecycle ----

    @Override public void onCreate() {
        super.onCreate();
        AppLog.start(getFilesDir());
        AppLog.add("keyboard started");
        new Thread(new Runnable() { public void run() { dictionary(); }}).start();
    }

    private Dictionary dictionary() { return Dictionary.get(getAssets()); }

    @Override public View onCreateInputView() {
        view = new KeypadView(this, this);
        refresh();
        return view;
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        dropPending();
        boolean wasNumeric = numericField();
        inputType = info.inputType;
        imeOptions = info.imeOptions;
        spelling = null;
        if (!restarting) predict = !plainField() && prefs().getBoolean(PREDICT, true);
        if (numericField()) digits = true;
        else if (!restarting || wasNumeric) digits = false;
        if (!restarting) letterCase = LOWER;
        manualCase = false;
        autoCapital();
        refresh();
        colorNavigationBar();
        if (!restarting) AppLog.add("field type=0x" + Integer.toHexString(inputType)
                + " options=0x" + Integer.toHexString(imeOptions) + " " + modeName());
    }

    private String modeName() { return digits ? "123" : predict ? "T9" : "multi-tap"; }

    /** Makes the system bar under the keyboard match its light or dark colours. */
    private void colorNavigationBar() {
        Window w = getWindow().getWindow();
        if (w == null || view == null) return;
        w.setNavigationBarColor(view.background());
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        int light = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(view.isDark() ? flags & ~light : flags | light);
    }

    @Override public void onFinishInputView(boolean finishing) {
        if (view != null) view.cancelTouch();
        super.onFinishInputView(finishing);  // keeps the pending letter in the editor
        dropPending();
        refresh();
    }

    @Override public void onUpdateSelection(int oldStart, int oldEnd, int newStart, int newEnd,
                                            int candStart, int candEnd) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, candStart, candEnd);
        if (pending()) {
            // The user moved the cursor away: leave the text where it is.
            if (candEnd >= 0 && (newStart != candEnd || newEnd != candEnd)) {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) ic.finishComposingText();
                dropPending();
            }
        } else autoCapital();
        refresh();
    }

    // ---- keys ----

    @Override public void onPress(char key) { handler.removeCallbacks(timeout); }

    @Override public void onRelease() {
        handler.removeCallbacks(timeout);
        if (tap.active()) handler.postDelayed(timeout, NEXT_LETTER_MS);
    }

    @Override public void onTap(char key) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        switch (key) {
            case KeypadView.CLEAR:
                if (word.length() > 1) lookUp(ic, word.substring(0, word.length() - 1));
                else if (pending()) { ic.commitText("", 1); dropPending(); }
                else {
                    if (spelling != null) {
                        if (spelling.length() == 0) { spelling = null; break; }
                        spelling.setLength(spelling.length() - 1);
                    }
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
                }
                break;
            case KeypadView.LEFT:
            case KeypadView.RIGHT:
                boolean wasPending = pending();
                commitPending();
                // On the old phones, right just accepts the letter so you can use the same key again.
                if (!(wasPending && key == KeypadView.RIGHT)) moveCursor(ic, key == KeypadView.LEFT);
                break;
            case KeypadView.ENTER:
                commitPending();
                finishSpelling("");
                if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
                break;
            case KeypadView.T9:
                break;  // hold only: it is too easy to hit by accident
            case '#':
                if (digits) { type(hashKey()); break; }
                if (word.isEmpty()) commitPending();
                letterCase = (letterCase + 1) % 3;
                manualCase = true;
                if (!word.isEmpty()) ic.setComposingText(pendingText(), 1);  // re-case the word
                break;
            default:
                if (digits) type(key == '*' ? starKey() : String.valueOf(key));
                else if (key == '0') type(" ");
                else if (key == '*' && !word.isEmpty()) {
                    if (!match.exact) startSpelling(ic);
                    else {
                        choice = (choice + 1) % choices().size();
                        ic.setComposingText(pendingText(), 1);
                    }
                }
                else if (key >= '2' && key <= '9' && predict && spelling == null) {
                    ic.beginBatchEdit();
                    if (tap.active()) commitPending();
                    if (word.isEmpty()) autoCapital();
                    lookUp(ic, word + key);
                    ic.endBatchEdit();
                }
                else cycle(ic, key, MultiTap.charsFor(key));
        }
        refresh();
    }

    @Override public void onHold(char key) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (key == '#') { commitPending(); digits = !digits; }
        else if (key == KeypadView.T9) toggleT9();
        else if (key == KeypadView.ENTER) { commitPending(); showPicker(); }
        else if (key == '*' && !word.isEmpty()) startSpelling(ic);
        else if (key == '*' && !digits) { commitPending(); cycle(ic, key, MultiTap.MORE_SYMBOLS); }
        else if (key == '0' && digits) type(isClass(InputType.TYPE_CLASS_PHONE) ? "+" : numericField() ? "0" : " ");
        else if (key >= '0' && key <= '9') type(String.valueOf(key));
        else { onTap(key); return; }
        refresh();
    }

    @Override public void onPick(int index) {
        if (!pending()) return;
        if (!word.isEmpty()) {
            if (!match.exact) return;
            choice = index;
        } else tap.index = index;
        commitPending();
        refresh();
    }

    private void toggleT9() {
        commitPending();
        predict = !t9On();  // from 123 mode or spelling, this goes back to T9
        spelling = null;
        digits = false;
        // In password-like fields the change is only for now.
        if (!plainField()) prefs().edit().putBoolean(PREDICT, predict).apply();
        AppLog.add("switched to " + modeName());
        refresh();
    }

    // ---- T9 ----

    private void lookUp(InputConnection ic, String digits) {
        word = digits;
        match = dictionary().find(digits, learned().all());
        choice = 0;
        ic.setComposingText(pendingText(), 1);
    }

    /** The matching words in the current letter case. */
    private List<String> choices() {
        Set<String> out = new LinkedHashSet<String>();
        for (String w : match.words)
            out.add(letterCase == CAPS ? w.toUpperCase(Locale.ROOT)
                    : letterCase == ONCE ? w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1) : w);
        return new ArrayList<String>(out);
    }

    /** Replaces the T9 word with multi-tap entry; the word is learned when it is finished. */
    private void startSpelling(InputConnection ic) {
        ic.commitText("", 1);
        dropPending();
        spelling = new StringBuilder();
        AppLog.add("spelling started");
    }

    /** Call once the word and then `after` are in the editor. */
    private void finishSpelling(String after) {
        if (spelling == null) return;
        String w = spelling.toString();
        spelling = null;
        InputConnection ic = getCurrentInputConnection();
        String size = "spelled " + w.length() + " letters: ";
        if (ic == null || isPassword() || inputType == InputType.TYPE_NULL
                || (imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) {
            AppLog.add(size + "not learned, private field");
            return;
        }
        // Only learn it if it is really there: the cursor may have moved meanwhile.
        CharSequence before = ic.getTextBeforeCursor(w.length() + after.length(), 0);
        if (before == null || !(w + after).equalsIgnoreCase(before.toString())) {
            AppLog.add(size + "not learned, text not found before the cursor");
            return;
        }
        while (w.endsWith("'")) w = w.substring(0, w.length() - 1);
        if (!LearnedWords.valid(w)) AppLog.add(size + "not learned, not a valid word");
        else if (dictionary().contains(w, false)) AppLog.add(size + "not learned, in built-in dictionary");
        else {
            learned().add(w);
            AppLog.add(size + "learned, total " + learned().all().size());
        }
    }

    private SharedPreferences prefs() { return getSharedPreferences(PREFS, MODE_PRIVATE); }

    private LearnedWords learned() { return new LearnedWords(prefs()); }

    // ---- text ----

    private void cycle(InputConnection ic, char key, String set) {
        ic.beginBatchEdit();
        if (tap.continues(key)) tap.next();
        else {
            commitPending();
            autoCapital();  // don't rely on onUpdateSelection arriving before a fast typist
            tap.start(key, set);
            pendingUpper = letterCase != LOWER;
        }
        ic.setComposingText(pendingText(), 1);
        ic.endBatchEdit();
    }

    private boolean t9On() { return predict && !digits && spelling == null; }

    private boolean pending() { return tap.active() || !word.isEmpty(); }

    private String pendingText() {
        if (!word.isEmpty()) return choices().get(Math.min(choice, choices().size() - 1));
        return pendingUpper ? tap.current().toUpperCase(Locale.ROOT) : tap.current();
    }

    private void commitPending() {
        if (!pending()) return;
        String s = pendingText();
        dropPending();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(s, 1);
        if (Character.isLetter(s.charAt(0))) {
            boolean manual = manualCase;
            manualCase = false;
            boolean auto = letterCase == ONCE && !manual;
            if (letterCase == ONCE) letterCase = LOWER;
            // A capital that only marks the start of a sentence isn't part of the word.
            if (spelling != null) spelling.append(auto ? s.toLowerCase(Locale.ROOT) : s);
        } else if (spelling != null) {
            if (s.equals("'") && spelling.length() > 0) spelling.append(s);
            else finishSpelling(s);
        }
    }

    private void dropPending() {
        handler.removeCallbacks(timeout);
        tap.clear();
        word = "";
        match = null;
        choice = 0;
    }

    private void type(String s) {
        commitPending();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(s, 1);
        finishSpelling(s);
    }

    private void moveCursor(InputConnection ic, boolean left) {
        // At the end of a text box an arrow key would jump to another control. Terminals
        // (TYPE_NULL) have no readable text, so they always get the key.
        if (inputType != InputType.TYPE_NULL) {
            CharSequence sel = ic.getSelectedText(0);
            CharSequence next = left ? ic.getTextBeforeCursor(1, 0) : ic.getTextAfterCursor(1, 0);
            if ((sel == null || sel.length() == 0) && next != null && next.length() == 0) return;
        }
        sendDownUpKeyEvents(left ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
    }

    private void autoCapital() {
        if (manualCase || letterCase == CAPS || inputType == InputType.TYPE_NULL) return;
        InputConnection ic = getCurrentInputConnection();
        letterCase = ic != null && ic.getCursorCapsMode(inputType) != 0 ? ONCE : LOWER;
    }

    // ---- helpers ----

    private boolean isClass(int c) { return (inputType & InputType.TYPE_MASK_CLASS) == c; }

    private boolean numericField() {
        return isClass(InputType.TYPE_CLASS_NUMBER) || isClass(InputType.TYPE_CLASS_PHONE)
                || isClass(InputType.TYPE_CLASS_DATETIME);
    }

    private boolean isPassword() {
        int v = inputType & InputType.TYPE_MASK_VARIATION;
        return isClass(InputType.TYPE_CLASS_TEXT) && (v == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD);
    }

    /** Fields where dictionary words are unlikely, so they start in multi-tap. */
    private boolean plainField() {
        int v = inputType & InputType.TYPE_MASK_VARIATION;
        return inputType == InputType.TYPE_NULL || isPassword()
                || isClass(InputType.TYPE_CLASS_TEXT) && (v == InputType.TYPE_TEXT_VARIATION_URI
                || v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS);
    }

    private String starKey() {
        if (!digits) return "*";
        return isClass(InputType.TYPE_CLASS_NUMBER) ? "." : isClass(InputType.TYPE_CLASS_DATETIME) ? "/" : "*";
    }

    private String hashKey() {
        if (!digits) return "#";
        return isClass(InputType.TYPE_CLASS_NUMBER) ? "-" : isClass(InputType.TYPE_CLASS_DATETIME) ? ":" : "#";
    }

    private void showPicker() {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker();
    }

    private void refresh() {
        if (view == null) return;
        String mode = letterCase == CAPS ? "ABC" : letterCase == ONCE ? "Abc" : "abc";
        if (digits) mode = "123";

        String[] shown = {};
        int selected = -1;
        if (!word.isEmpty()) {
            if (match.exact) { shown = choices().toArray(shown); selected = Math.min(choice, shown.length - 1); }
            else shown = new String[] {match.unknown ? "? press * to spell" : pendingText() + "…"};
        } else if (tap.active()) {
            shown = new String[tap.chars.length()];
            for (int i = 0; i < shown.length; i++) {
                String c = tap.chars.substring(i, i + 1);
                shown[i] = pendingUpper ? c.toUpperCase(Locale.ROOT) : c;
            }
            selected = tap.index;
        } else if (spelling != null) shown = new String[] {"spell: " + spelling};
        String star = word.isEmpty() ? "sym" : match.exact ? "next" : "spell";
        view.show(mode, t9On(), letterCase != LOWER, digits, starKey(), hashKey(), star, shown, selected);
    }
}
