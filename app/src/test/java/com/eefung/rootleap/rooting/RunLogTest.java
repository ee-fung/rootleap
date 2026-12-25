package com.eefung.rootleap.rooting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RunLogTest {

    private static final Pattern RECORD = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3})\\t(.*)$");
    private static final Pattern SESSION = Pattern.compile(
            "^rootleap-\\d{8}-\\d{6}-\\d{3}-(run|check)\\.log$");

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void everyLineIsOneTimestampedRecord() throws IOException {
        File path = folder.newFile("rootleap.log");
        RunLog log = new RunLog(path);

        log.line("push timer");
        log.line("push ksud");

        List<String> texts = texts(read(path));
        assertEquals(List.of("push timer", "push ksud"), texts);
    }

    @Test
    public void reopeningAppendsInsteadOfOverwriting() throws IOException {
        File path = folder.newFile("rootleap.log");
        new RunLog(path).line("first");
        new RunLog(path).line("second");

        assertEquals(List.of("first", "second"), texts(read(path)));
    }

    @Test
    public void concurrentWritersKeepEveryLineWhole() throws IOException {
        File path = folder.newFile("rootleap.log");
        RunLog log = new RunLog(path);

        List<Thread> writers = new ArrayList<>();
        for (String name : List.of("a", "b")) {
            writers.add(new Thread(() -> {
                for (int i = 0; i < 200; i++) {
                    log.line(name + "-" + i);
                }
            }));
        }
        for (Thread writer : writers) {
            writer.start();
        }
        for (Thread writer : writers) {
            try {
                writer.join();
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }

        Set<String> expected = new HashSet<>();
        for (String name : List.of("a", "b")) {
            for (int i = 0; i < 200; i++) {
                expected.add(name + "-" + i);
            }
        }
        List<String> texts = texts(read(path));
        assertEquals(expected.size(), texts.size());
        assertEquals(expected, new HashSet<>(texts));
    }

    @Test
    public void eachSessionGetsItsOwnFile() throws IOException {
        File dir = folder.newFolder();
        RunLog.session(dir, "run").line("run line");
        RunLog.session(dir, "check").line("check line");

        List<String> names = sessionNames(dir);
        assertEquals(2, names.size());
        for (String name : names) {
            assertTrue("not a session file name: " + name,
                    SESSION.matcher(name).matches());
        }
        assertEquals(List.of("run line"),
                texts(read(new File(dir, nameEndingWith(names, "-run.log")))));
        assertEquals(List.of("check line"),
                texts(read(new File(dir, nameEndingWith(names, "-check.log")))));
    }

    @Test
    public void onlyTheNewestFiveSessionsSurvive() throws IOException {
        File dir = folder.newFolder();
        List<String> created = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            RunLog.session(dir, i % 2 == 0 ? "run" : "check").line("session " + i);
            List<String> names = sessionNames(dir);
            created.add(names.get(names.size() - 1));
        }

        List<String> remaining = sessionNames(dir);
        assertEquals(5, remaining.size());
        assertFalse("oldest session still there: " + created.get(0),
                remaining.contains(created.get(0)));
        for (String name : remaining) {
            assertTrue("unexpected file: " + name, created.contains(name));
        }
    }

    private static String nameEndingWith(List<String> names, String tail) {
        for (String name : names) {
            if (name.endsWith(tail)) {
                return name;
            }
        }
        throw new AssertionError("no file ending with " + tail + " in " + names);
    }

    private static List<String> sessionNames(File dir) {
        List<String> names = new ArrayList<>();
        String[] found = dir.list();
        if (found != null) {
            for (String name : found) {
                if (name.startsWith("rootleap-") && name.endsWith(".log")) {
                    names.add(name);
                }
            }
        }
        Collections.sort(names);
        return names;
    }

    private static List<String> read(File path) throws IOException {
        return new String(Files.readAllBytes(path.toPath()), StandardCharsets.UTF_8)
                .lines()
                .toList();
    }

    private static List<String> texts(List<String> records) {
        List<String> texts = new ArrayList<>();
        for (String record : records) {
            Matcher matcher = RECORD.matcher(record);
            assertTrue("not a single timestamped record: " + record, matcher.matches());
            texts.add(matcher.group(2));
        }
        return texts;
    }
}
