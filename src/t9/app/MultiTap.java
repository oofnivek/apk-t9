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

    static String charsFor(char key) { return key == '*' ? SYMBOLS : KEYS[key - '0']; }

    boolean active() { return chars != null; }

    boolean continues(char k) { return chars != null && key == k; }

    void start(char k, String set) { key = k; chars = set; index = 0; }

    void next() { index = (index + 1) % chars.length(); }

    String current() { return String.valueOf(chars.charAt(index)); }

    void clear() { chars = null; index = 0; }
}
