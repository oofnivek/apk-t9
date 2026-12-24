package t9.app;

import android.app.Activity;
import android.content.Intent;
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

/** Setup screen: enable the keyboard, select it, try it. */
public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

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
                + "🌐: previous keyboard, hold to choose\n\n"
                + "Tap a word in the green strip to pick it. Tap the T9 label there to switch "
                + "between T9 and pressing repeatedly for each letter.\n\n"
                + "Skip apostrophes: 3668 gives don't.");
        root.addView(help);

        Button forget = new Button(this);
        forget.setText("Forget learned words");
        forget.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            getSharedPreferences(KeypadService.PREFS, MODE_PRIVATE).edit().remove(KeypadService.LEARNED).apply();
            Toast.makeText(MainActivity.this, "Learned words forgotten", Toast.LENGTH_SHORT).show();
        }});
        root.addView(forget);

        // targetSdk 35+ forces edge-to-edge: wrap so system bars don't cover the UI
        ScrollView outer = new ScrollView(this);
        outer.setFitsSystemWindows(true);
        outer.addView(root);
        setContentView(outer);
    }
}
