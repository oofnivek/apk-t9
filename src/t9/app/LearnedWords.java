package t9.app;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The user's own words, shared by the keyboard and the app screen. */
final class LearnedWords {
    static final String KEY = "learned";

    private final SharedPreferences prefs;

    LearnedWords(SharedPreferences prefs) { this.prefs = prefs; }

    /** Two or more letters; apostrophes are fine inside the word. */
    static boolean valid(String w) { return w.matches("[A-Za-z]+('?[A-Za-z]+)+"); }

    /** Alphabetical. */
    List<String> all() {
        List<String> words = new ArrayList<String>(stored());
        Collections.sort(words);
        Collections.sort(words, String.CASE_INSENSITIVE_ORDER);
        return words;
    }

    boolean contains(String w) { return stored().contains(w); }

    void add(String w) { Set<String> s = copy(); s.add(w); save(s); }

    void remove(String w) { Set<String> s = copy(); s.remove(w); save(s); }

    void clear() { save(new HashSet<String>()); }

    private Set<String> stored() { return prefs.getStringSet(KEY, Collections.<String>emptySet()); }

    // The set returned by SharedPreferences must not be modified.
    private Set<String> copy() { return new HashSet<String>(stored()); }

    private void save(Set<String> s) { prefs.edit().putStringSet(KEY, s).apply(); }
}
