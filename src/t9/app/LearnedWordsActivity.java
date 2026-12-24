package t9.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Lists the learned words; add or delete them here. */
public class LearnedWordsActivity extends Activity
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    private SharedPreferences prefs;
    private LearnedWords learned;
    private LinearLayout wordList;
    private EditText newWord;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        AppLog.start(getFilesDir());
        prefs = getSharedPreferences(KeypadService.PREFS, MODE_PRIVATE);
        learned = new LearnedWords(prefs);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        build(root);
        // targetSdk 35+ forces edge-to-edge: wrap so system bars don't cover the UI
        ScrollView outer = new ScrollView(this);
        outer.setFitsSystemWindows(true);
        outer.addView(root);
        setContentView(outer);
    }

    private void build(LinearLayout root) {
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
        String size = "add word, " + w.length() + " letters: ";
        if (!LearnedWords.valid(w)) {
            AppLog.add(size + "not a valid word");
            say("Use two or more letters A–Z, no digits or symbols");
            return;
        }
        if (learned.contains(w)) {
            AppLog.add(size + "already in list");
            say("“" + w + "” is already in your list");
        } else if (Dictionary.get(getAssets()).contains(w, true)) {
            AppLog.add(size + "in built-in dictionary");
            say("“" + w + "” is in the built-in dictionary, so you can already type it. No need to add it.");
        } else {
            learned.add(w);
            AppLog.add(size + "added, total " + learned.all().size());
            say("Added “" + w + "”");
        }
        newWord.setText("");
    }

    private void showWords() {
        wordList.removeAllViews();
        List<String> words = learned.all();
        if (words.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("None yet. This list only holds words you teach T9. "
                    + "Ordinary words are in the built-in dictionary and don't appear here.");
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
            new AlertDialog.Builder(LearnedWordsActivity.this)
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

    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
