package t9.app;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * A small event log the user can copy from the app to report a problem.
 * Never log typed text, key presses or words: only what happened.
 */
final class AppLog {
    private static final int MAX = 48 * 1024;
    private static File file;

    /** Safe to call more than once. Also records crashes. */
    static synchronized void start(File dir) {
        if (file != null) return;
        file = new File(dir, "log.txt");
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                StringWriter trace = new StringWriter();
                e.printStackTrace(new PrintWriter(trace, true));
                add("CRASH in " + t.getName() + "\n" + trace);
                if (next != null) next.uncaughtException(t, e);
            }
        });
    }

    static synchronized void add(String event) {
        if (file == null) return;
        String time = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date());
        try {
            if (file.length() > MAX) {  // keep the newer half
                String old = read();
                old = old.substring(old.length() / 2);
                write(old.substring(old.indexOf('\n') + 1), false);
            }
            write(time + " " + event + "\n", true);
        } catch (IOException e) { /* logging must never break typing */ }
    }

    static synchronized String read() {
        try { return file == null || !file.exists() ? "" : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8); }
        catch (IOException e) { return "could not read log: " + e; }
    }

    private static void write(String s, boolean append) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file, append)) { out.write(s.getBytes(StandardCharsets.UTF_8)); }
    }
}
