package com.eefung.rootleap.rooting;

import java.io.IOException;

/**
 * The exploit parent parks after the fake endgame and on failure, and its socket
 * buffers hold the memory the rooted child uses as its credential. The run
 * therefore starts the parent without waiting for it: it goes on when the
 * parent writes its completion marker, and a reboot cleans up whatever is
 * still parked.
 */
public final class Rooting {

    public interface Listener {
        void log(String line);

        /** {@code ok} is true when the run reached root, or when a check ran cleanly. */
        void finished(boolean ok, String detail);
    }

    public interface Shell {
        int exec(String command, byte[] stdin, Sink sink) throws IOException;

        /** Starts the command and returns at once; its output keeps streaming to the sink. */
        void start(String command, Sink sink) throws IOException;
    }

    public interface Sink {
        void line(String text);
    }

    public interface Payloads {
        byte[] timer() throws IOException;

        byte[] managerKsud() throws IOException;
    }

    private static final String DIR = "/data/local/tmp";
    private static final String TIMER = DIR + "/timer";
    private static final String KSUD = DIR + "/rootleap-mgr";
    private static final String KSUD_PATH = DIR + "/rootleap-mgr_path";
    // Older builds left the payload under these names, which Duck Detector
    // flags as a temp-root artifact; remove them before staging the new one.
    private static final String[] LEGACY_STAGING = {DIR + "/ksud", DIR + "/ksud_path"};
    private static final String DONE = DIR + "/rootleap.done";
    private static final String TIMER_RUNNING = "rootleap-timer-running";
    // Shizuku kills only the shell it started when the app process dies, so the
    // timer keeps running: the next process has to ask the device instead of
    // its own memory.
    private static final String TIMER_LOOKUP = "for p in $(pidof timer 2>/dev/null); do "
            + "case \"$(readlink /proc/$p/exe 2>/dev/null)\" in " + TIMER + "*) echo " + TIMER_RUNNING
            + ";; esac; done";
    private static final int WAIT_SECONDS = 300;
    private static final String RUN = "cd " + DIR + " && TIMERZ9_COMPLETION_PATH=" + DONE + " ./timer fake";
    private static final String WAIT = "timeout " + WAIT_SECONDS
            + " sh -c 'while [ ! -s " + DONE + " ]; do sleep 1; done'";

    private final Shell shell;
    private final Payloads payloads;

    public Rooting(Shell shell, Payloads payloads) {
        this.shell = shell;
        this.payloads = payloads;
    }

    /** Runs the non-triggering ids diagnostic. */
    public void check(Listener listener) {
        try {
            byte[] timer = payloads.timer();
            if (timer == null) {
                listener.finished(false, "timer asset missing");
                return;
            }
            listener.log("[check] push timer");
            push(timer, TIMER, listener);
            listener.log("[check] diagnose");
            int code = shell.exec("cd " + DIR + " && timeout 60 ./timer ids", null, listener::log);
            listener.finished(code == 0, "check exit=" + code);
        } catch (Exception e) {
            listener.finished(false, String.valueOf(e.getMessage()));
        }
    }

    public void run(Listener listener) {
        try {
            byte[] timer = payloads.timer();
            if (timer == null) {
                listener.finished(false, "timer asset missing");
                return;
            }
            listener.log("[run] push timer");
            push(timer, TIMER, listener);
            byte[] ksud = payloads.managerKsud();
            if (ksud == null) {
                listener.finished(false, "manager ksud missing");
                return;
            }
            listener.log("[run] push ksud");
            push(ksud, KSUD, listener);
            shell.exec("rm -f " + String.join(" ", LEGACY_STAGING), null, null);
            listener.log("[run] write su_manager_pkg");
            write(DIR + "/su_manager_pkg", DeviceStatus.MANAGER_PACKAGE);
            listener.log("[run] write ksud_path");
            write(KSUD_PATH, KSUD);
            listener.log("[run] reset completion marker");
            require(shell.exec(": > " + DONE, null, null), "reset " + DONE);
            listener.log("[run] exploit");
            shell.start(RUN, listener::log);
            if (shell.exec(WAIT, null, listener::log) != 0) {
                listener.log("[run] exploit still running after " + WAIT_SECONDS + "s, left alone");
            }
            listener.log("[run] verify id");
            String id = capture("su -c id");
            boolean root = id.contains("uid=0(root)");
            listener.log("[run] verify module");
            String modules = capture("grep -c kernelsu /proc/modules").trim();
            listener.finished(root, root ? "u:r:ksu:s0, kernelsu=" + modules : id.trim());
        } catch (Exception e) {
            listener.finished(false, String.valueOf(e.getMessage()));
        }
    }

    public static boolean moduleLoaded(Shell shell) {
        String count = capture(shell, "grep -c kernelsu /proc/modules").trim();
        return !count.isEmpty() && !count.equals("0");
    }

    /** True while a timer started by this or an earlier app process is still alive. */
    public static boolean exploitRunning(Shell shell) {
        return capture(shell, TIMER_LOOKUP).contains(TIMER_RUNNING);
    }

    private void push(byte[] bytes, String path, Listener listener) throws IOException {
        require(shell.exec("cat > " + path + " && chmod 755 " + path, bytes, listener::log), "push " + path);
    }

    private void write(String path, String text) throws IOException {
        require(shell.exec("printf '%s\\n' " + text + " > " + path, null, null), "write " + path);
    }

    private static void require(int code, String what) throws IOException {
        if (code != 0) {
            throw new IOException(what + " rc=" + code);
        }
    }

    private String capture(String command) {
        return capture(shell, command);
    }

    private static String capture(Shell shell, String command) {
        // Standard output and standard error arrive on two threads.
        StringBuffer text = new StringBuffer();
        try {
            shell.exec(command, null, line -> {
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append(line);
            });
        } catch (IOException e) {
            return "";
        }
        return text.toString();
    }
}
