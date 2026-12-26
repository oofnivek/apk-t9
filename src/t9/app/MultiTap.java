package t9.app;

/** Multi-tap state: which key is being cycled and which of its characters is showing. */
final class MultiTap {
    static final String SYMBOLS = "@/:;()_+=&#%$*";
    static final String MORE_SYMBOLS = "<>[]{}\\|~^`€£";
    private static final String[] KEYS = {
        " 0", ".,?!'\"-1", "abc2", "def3", "ghi4", "jkl5", "mno6", "pqrs7", "tuv8", "wxyz9"
    };

    /** Characters being cycled, or null when nothing is pending. */
    String chars;
    int index;
    private char key;

    /**
     * Letter keys are named as on a phone (2 = abc), but the keys are laid out as a numpad (789 on top).
     * With phone letters the top and bottom rows swap, so the key marked 8 is letter key 2. Works both ways.
     */
    static char swapRows(char c, boolean phoneLetters) {
        if (!phoneLetters || c < '1' || c > '9') return c;
        return (char) (c >= '7' ? c - 6 : c <= '3' ? c + 6 : c);
    }

    /** The letters or punctuation on a letter key, without its digit. */
    static String lettersFor(char key) { return KEYS[key - '0'].substring(0, KEYS[key - '0'].length() - 1); }

    /** Everything a letter key cycles through, ending with the digit marked on it. */
    static String charsFor(char key, boolean phoneLetters) {
        return key == '*' ? SYMBOLS : lettersFor(key) + swapRows(key, phoneLetters);
    }

    boolean active() { return chars != null; }

    boolean continues(char k) { return chars != null && key == k; }

    void start(char k, String set) { key = k; chars = set; index = 0; }

    void next() { index = (index + 1) % chars.length(); }

    String current() { return String.valueOf(chars.charAt(index)); }

    void clear() { chars = null; index = 0; }
}
