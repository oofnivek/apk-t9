package t9.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Enable, select and try the keyboard; manage learned words. */
public class MainActivity extends Activity
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    private SharedPreferences prefs;
    private LearnedWords learned;
    private LinearLayout wordList;
    private EditText newWord;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(KeypadService.PREFS, MODE_PRIVATE);
        learned = new LearnedWords(prefs);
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

        addLearnedWords(root, pad);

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

        // targetSdk 35+ forces edge-to-edge: wrap so system bars don't cover the UI
        ScrollView outer = new ScrollView(this);
        outer.setFitsSystemWindows(true);
        outer.addView(root);
        setContentView(outer);
    }

    // ---- learned words ----

    private void addLearnedWords(LinearLayout root, int pad) {
        TextView title = new TextView(this);
        title.setText("Learned words");
        title.setTextSize(20);
        title.setPadding(0, pad, 0, 0);
        root.addView(title);

        LinearLayout row = new LinearLayout(this);
        newWord = new EditText(this);
        newWord.setHint("Add a word");
        newWord.setSingleLine(true);
        // Not really a password: this turns off autocorrect, and T9 in our own keyboard.
        newWord.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        newWord.setImeOptions(EditorInfo.IME_ACTION_DONE);
        newWord.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) addWord();
                return true;
            }
        });
        row.addView(newWord, new LinearLayout.LayoutParams(0, -2, 1));
        Button add = new Button(this);
        add.setText("Add");
        add.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { addWord(); }});
        row.addView(add);
        root.addView(row);

        wordList = new LinearLayout(this);
        wordList.setOrientation(LinearLayout.VERTICAL);
        root.addView(wordList);
    }

    private void addWord() {
        String w = newWord.getText().toString().trim().replace('\u2019', '\'');
        if (w.isEmpty()) return;
        if (!LearnedWords.valid(w)) { say("Use two or more letters A–Z, no digits or symbols"); return; }
        if (learned.contains(w)) say("“" + w + "” is already in your list");
        else if (Dictionary.get(getAssets()).contains(w, true)) say("T9 already knows “" + w + "”");
        else { learned.add(w); say("Added “" + w + "”"); }
        newWord.setText("");
    }

    private void showWords() {
        wordList.removeAllViews();
        List<String> words = learned.all();
        if (words.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("None yet. Add one here, or spell it on the keyboard.");
            wordList.addView(none);
            return;
        }
        for (final String w : words) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(this);
            t.setText(w);
            t.setTextSize(18);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            Button delete = new Button(this);
            delete.setText("Delete");
            delete.setContentDescription("Delete " + w);
            delete.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { learned.remove(w); }});
            row.addView(delete);
            wordList.addView(row);
        }
        Button all = new Button(this);
        all.setText("Delete all learned words");
        all.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            new AlertDialog.Builder(MainActivity.this)
                    .setMessage("Delete all learned words?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int which) { learned.clear(); }
                    }).show();
        }});
        wordList.addView(all);
    }

    // Also catches words learned by the keyboard while this screen is open.
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (key == null || key.equals(LearnedWords.KEY)) showWords();
    }

    @Override protected void onResume() {
        super.onResume();
        prefs.registerOnSharedPreferenceChangeListener(this);
        showWords();
    }

    @Override protected void onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
