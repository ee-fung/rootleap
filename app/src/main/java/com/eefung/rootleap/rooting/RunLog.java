package com.eefung.rootleap.rooting;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * One line per record, appended and synced to the disk before the call
 * returns.
 *
 * <p>A file that cannot be opened or written turns the log into a no-op instead
 * of an error, because logging must never break the run.
 */
public final class RunLog {

    private static final String PREFIX = "rootleap-";
    private static final String SUFFIX = ".log";
    private static final int KEPT_EARLIER_SESSIONS = 4;
    private static final String SESSION_PATTERN = "yyyyMMdd-HHmmss-SSS";
    private static final int SESSION_STAMP_WIDTH = 19;

    private final SimpleDateFormat stamp =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private final FileOutputStream file;

    public RunLog(File path) {
        this.file = open(path);
    }

    /**
     * Deletes all but the newest four earlier sessions in {@code dir}, then
     * opens a new file named for a strictly increasing instant and
     * {@code action}.
     */
    public static RunLog session(File dir, String action) {
        List<String> names = new ArrayList<>();
        File[] existing = dir.listFiles();
        if (existing != null) {
            for (File file : existing) {
                String name = file.getName();
                if (name.startsWith(PREFIX) && name.endsWith(SUFFIX)) {
                    names.add(name);
                }
            }
        }
        Collections.sort(names);
        for (int i = 0; i < names.size() - KEPT_EARLIER_SESSIONS; i++) {
            new File(dir, names.get(i)).delete();
        }
        long instant = nextInstant(names);
        String session = new SimpleDateFormat(SESSION_PATTERN, Locale.US)
                .format(new Date(instant));
        return new RunLog(new File(dir, PREFIX + session + '-' + action + SUFFIX));
    }

    private static long nextInstant(List<String> names) {
        return Math.max(System.currentTimeMillis(), newestInstant(names) + 1);
    }

    private static long newestInstant(List<String> names) {
        if (names.isEmpty()) {
            return 0L;
        }
        String name = names.get(names.size() - 1);
        if (name.length() < PREFIX.length() + SESSION_STAMP_WIDTH) {
            return 0L;
        }
        String stamped = name.substring(PREFIX.length(), PREFIX.length() + SESSION_STAMP_WIDTH);
        try {
            return new SimpleDateFormat(SESSION_PATTERN, Locale.US).parse(stamped).getTime();
        } catch (ParseException e) {
            return 0L;
        }
    }

    public synchronized void line(String text) {
        if (file == null) {
            return;
        }
        try {
            String record = stamp.format(new Date()) + '\t' + text + '\n';
            file.write(record.getBytes(StandardCharsets.UTF_8));
            file.flush();
            file.getFD().sync();
        } catch (IOException ignored) {
        }
    }

    private static FileOutputStream open(File path) {
        try {
            File parent = path.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            if (!path.exists() && !path.createNewFile()) {
                return null;
            }
            return new FileOutputStream(path, true);
        } catch (IOException e) {
            return null;
        }
    }
}
