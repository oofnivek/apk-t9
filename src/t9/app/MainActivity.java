package t9.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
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
    private Button words;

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

        TextView help = new TextView(this);
        help.setPadding(0, pad, 0, 0);
        help.setText("T9: press each key once per letter. 4663 gives good, "
                + "then * steps to home, gone…\n\n"
                + "0: accept the word and add a space\n"
                + "1: punctuation\n"
                + "*: next word, hold to spell a new word (it is remembered). "
                + "With no word: symbols, hold for more\n"
                + "#: abc / Abc / ABC, hold for 123\n"
                + "⌫: delete, hold to repeat\n"
                + "▶: accept the word or letter\n"
                + "Hold any number key for its digit\n"
                + "T9 on/off: hold to switch to pressing repeatedly for each letter\n"
                + "↵: enter, hold to change keyboard\n\n"
                + "Tap a word in the strip above the keys to pick it.\n\n"
                + "Skip apostrophes: 3668 gives don't.");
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

    /** Nothing here or in AppLog contains typed text or learned words. */
    private void copyLogs() {
        SharedPreferences prefs = getSharedPreferences(KeypadService.PREFS, MODE_PRIVATE);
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
                + "\nLearned words: " + new LearnedWords(prefs).all().size()
                + "\n\n" + AppLog.read();
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("T9 Keypad logs", text));
        Toast.makeText(this, "Logs copied. Paste them into the chat.", Toast.LENGTH_LONG).show();
    }

    @Override protected void onResume() {
        super.onResume();
        int n = new LearnedWords(getSharedPreferences(KeypadService.PREFS, MODE_PRIVATE)).all().size();
        words.setText("My learned words (" + n + ")");
    }
}
