package t9.app;

import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/** Looks up words by keypad digits in assets/words.txt (format: see tools/make_dict.py). */
final class Dictionary {
    private static final String KEY_OF = "22233344455566677778889999";  // a..z
    private static final char OFFENSIVE = '!';

    private static Dictionary shared;

    private final byte[] data;
    private final int[] lines;  // start offset of each line, plus the end of the data

    Dictionary(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 21);
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        data = out.toByteArray();
        int count = 0;
        for (byte b : data) if (b == '\n') count++;
        lines = new int[count + 1];
        for (int i = 0, line = 0; i < data.length; i++) if (data[i] == '\n') lines[++line] = i + 1;
    }

    /** Loads the word list on first use. */
    static synchronized Dictionary get(AssetManager assets) {
        if (shared == null) {
            try (InputStream in = assets.open("words.txt")) { shared = new Dictionary(in); }
            catch (IOException e) { throw new IllegalStateException(e); }
        }
        return shared;
    }

    /** Result of a lookup. words is never empty. */
    static final class Match {
        final List<String> words;
        /** False if words holds only a guess: the start of a longer word, or worse. */
        final boolean exact;
        /** True if no known word even starts with these digits. */
        final boolean unknown;
        Match(List<String> words, boolean exact, boolean unknown) {
            this.words = words; this.exact = exact; this.unknown = unknown;
        }
    }

    Match find(String digits, Collection<String> learned) {
        LinkedHashSet<String> words = new LinkedHashSet<String>();
        List<String> offensive = new ArrayList<String>();
        String longer = null;
        int best = OFFENSIVE;
        for (int i = lowerBound(digits); i < lines.length - 1; i++) {
            int rest = compare(i, digits);
            if (rest < 0) break;
            int freq = data[lines[i]];
            if (rest == 0) { if (freq == OFFENSIVE) offensive.add(word(i)); else words.add(word(i)); }
            else if (!words.isEmpty() || !offensive.isEmpty()) break;  // exact matches come first
            else if (freq > best) { best = freq; longer = word(i); }
        }
        for (String w : learned) {
            String d = digitsOf(w);
            if (d.equals(digits)) words.add(w);
            else if (longer == null && d.startsWith(digits)) longer = w;
        }
        words.addAll(offensive);
        if (digits.length() == 1)
            for (char c : MultiTap.lettersFor(digits.charAt(0)).toCharArray())
                if (Character.isLetter(c) && !words.contains(String.valueOf(c).toUpperCase()))
                    words.add(String.valueOf(c));
        if (!words.isEmpty()) return new Match(new ArrayList<String>(words), true, false);
        if (longer != null) return new Match(Arrays.asList(cut(longer, digits.length())), false, false);
        // Nothing fits: keep the last sensible guess and add the new key's first letter.
        int n = digits.length() - 1;
        String guess = find(digits.substring(0, n), learned).words.get(0)
                + MultiTap.lettersFor(digits.charAt(n)).charAt(0);
        return new Match(Arrays.asList(guess), false, true);
    }

    boolean contains(String word, boolean matchCase) {
        String digits = digitsOf(word);
        for (int i = lowerBound(digits); i < lines.length - 1 && compare(i, digits) == 0; i++)
            if (matchCase ? word(i).equals(word) : word(i).equalsIgnoreCase(word)) return true;
        return false;
    }

    static String digitsOf(String word) {
        StringBuilder s = new StringBuilder();
        for (char c : word.toLowerCase(java.util.Locale.ROOT).toCharArray())
            if (c >= 'a' && c <= 'z') s.append(KEY_OF.charAt(c - 'a'));
        return s.toString();
    }

    /** The first n letters of word; apostrophes don't count. */
    private static String cut(String word, int n) {
        int i = 0;
        while (n > 0) if (word.charAt(i++) != '\'') n--;
        return word.substring(0, i);
    }

    private String word(int line) {
        int start = lines[line] + 1;
        return new String(data, start, lines[line + 1] - 1 - start, java.nio.charset.StandardCharsets.US_ASCII);
    }

    private int lowerBound(String digits) {
        int lo = 0, hi = lines.length - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (compareOrder(mid, digits) < 0) lo = mid + 1; else hi = mid;
        }
        return lo;
    }

    /** 0 if the line's digits equal the given ones, 1 if they only start with them, else -1. */
    private int compare(int line, String digits) {
        int k = 0;
        for (int i = lines[line] + 1; data[i] != '\n'; i++) {
            if (data[i] == '\'') continue;
            if (k == digits.length()) return 1;
            if (KEY_OF.charAt((data[i] | 32) - 'a') != digits.charAt(k++)) return -1;
        }
        return k == digits.length() ? 0 : -1;
    }

    /** Sort order of the line's digits against the given ones. */
    private int compareOrder(int line, String digits) {
        int k = 0;
        for (int i = lines[line] + 1; data[i] != '\n'; i++) {
            if (data[i] == '\'') continue;
            if (k == digits.length()) return 1;
            int d = KEY_OF.charAt((data[i] | 32) - 'a') - digits.charAt(k++);
            if (d != 0) return d;
        }
        return k == digits.length() ? 0 : -1;
    }
}
