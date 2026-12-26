package t9.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Enable, select and try the keyboard. */
public class MainActivity extends Activity {
    private static final String[] NUMPAD_NAMES = {"phone layout", "printed digits", "off"};
    private static final String[] NUMPAD_CHOICES = {
        "Phone layout: abc on 8, wxyz on 3", "Printed digits: abc on 2, wxyz on 9", "Off: ignore a physical numpad"
    };
    private Button words, numpad;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        AppLog.start(getFilesDir());
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        words = new Button(this);
        words.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(MainActivity.this, LearnedWordsActivity.class));
        }});
        root.addView(words);

        Button enable = new Button(this);
        enable.setText("1. Enable T9 Keypad");
        enable.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
        }});
        root.addView(enable);

        Button choose = new Button(this);
        choose.setText("2. Switch to T9 Keypad");
        choose.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker();
        }});
        root.addView(choose);

        EditText test = new EditText(this);
        test.setHint("3. Try it here");
        test.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        root.addView(test);

        numpad = new Button(this);
        numpad.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { chooseNumpad(); }});
        root.addView(numpad);

        TextView help = new TextView(this);
        help.setPadding(0, pad, 0, 0);
        help.setText("T9: press each key once per letter. The keys for G O O D give good, "
                + "then + steps to home, gone…\n\n"
                + "The keys work the same on screen and on a physical numpad:\n\n"
                + "0: accept the word and add a space\n"
                + "+: next word, hold to spell a new word (it is remembered). "
                + "With no word: symbols, hold for more\n"
                + ".: punctuation, hold to accept the word or move right\n"
                + "/: punctuation, hold for T9 on/off\n"
                + "*: abc / Abc / ABC, hold for 123\n"
                + "-: delete, hold to repeat. In 123 mode, hold to delete\n"
                + "Enter: enter, hold to change keyboard\n"
                + "Hold any number key for the digit on it\n"
                + "T9 on/off: hold to switch to pressing repeatedly for each letter\n\n"
                + "Tap a word in the strip above the keys to pick it.\n\n"
                + "Skip apostrophes: the keys for D O N T give don't.");
        root.addView(help);

        Button logs = new Button(this);
        logs.setText("Copy logs");
        logs.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { copyLogs(); }});
        root.addView(logs);

        // targetSdk 35+ forces edge-to-edge: wrap so system bars don't cover the UI
        ScrollView outer = new ScrollView(this);
        outer.setFitsSystemWindows(true);
        outer.addView(root);
        setContentView(outer);
    }

    private SharedPreferences prefs() { return getSharedPreferences(KeypadService.PREFS, MODE_PRIVATE); }

    private int numpadLayout() { return prefs().getInt(KeypadService.NUMPAD, KeypadService.NUMPAD_PHONE); }

    private void showNumpad() { numpad.setText("Numpad: " + NUMPAD_NAMES[numpadLayout()]); }

    private void chooseNumpad() {
        new AlertDialog.Builder(this).setTitle("Numpad letters")
                .setSingleChoiceItems(NUMPAD_CHOICES, numpadLayout(), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        prefs().edit().putInt(KeypadService.NUMPAD, which).apply();
                        showNumpad();
                        d.dismiss();
                    }
                }).show();
    }

    /** Nothing here or in AppLog contains typed text or learned words. */
    private void copyLogs() {
        SharedPreferences prefs = prefs();
        String version;
        try {
            PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = p.versionName + " (" + p.getLongVersionCode() + ")";
        } catch (PackageManager.NameNotFoundException e) { version = "?"; }
        String ime = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        String text = "T9 Keypad " + version
                + "\nPhone: " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nScreen: " + getResources().getDisplayMetrics() + ", uiMode=0x"
                + Integer.toHexString(getResources().getConfiguration().uiMode)
                + "\nT9 Keypad selected: " + (ime != null && ime.startsWith(getPackageName() + "/"))
                + "\nT9 on: " + prefs.getBoolean(KeypadService.PREDICT, true)
                + "\nNumpad: " + NUMPAD_NAMES[numpadLayout()]
                + "\nLearned words: " + new LearnedWords(prefs).all().size()
                + "\n\n" + AppLog.read();
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("T9 Keypad logs", text));
        Toast.makeText(this, "Logs copied. Paste them into the chat.", Toast.LENGTH_LONG).show();
    }

    @Override protected void onResume() {
        super.onResume();
        int n = new LearnedWords(prefs()).all().size();
        words.setText("My learned words (" + n + ")");
        showNumpad();
    }
}
