package com.eefung.rootleap.rooting;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RootingTest {

    private static final String EXPLOIT =
            "cd /data/local/tmp && TIMERZ9_COMPLETION_PATH=/data/local/tmp/rootleap.done ./timer fake";
    private static final String WAIT =
            "timeout 300 sh -c 'while [ ! -s /data/local/tmp/rootleap.done ]; do sleep 1; done'";
    private static final String WRITE_MANAGER =
            "printf '%s\\n' com.rifsxd.ksunext > /data/local/tmp/su_manager_pkg";
    private static final String TIMER_LOOKUP =
            "for p in $(pidof timer 2>/dev/null); do "
                    + "case \"$(readlink /proc/$p/exe 2>/dev/null)\" in /data/local/tmp/timer*) "
                    + "echo rootleap-timer-running;; esac; done";

    @Test
    public void successfulRunUsesTheExpectedCommandSequence() {
        FakeShell shell = new FakeShell();
        shell.outputs.put("su -c id", "uid=0(root) gid=0(root)");
        shell.outputs.put("grep -c kernelsu /proc/modules", "1\n");
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, new byte[]{2})).run(listener);

        assertEquals(List.of(
                "cat > /data/local/tmp/timer && chmod 755 /data/local/tmp/timer",
                "cat > /data/local/tmp/rootleap-mgr && chmod 755 /data/local/tmp/rootleap-mgr",
                "rm -f /data/local/tmp/ksud /data/local/tmp/ksud_path",
                WRITE_MANAGER,
                "printf '%s\\n' /data/local/tmp/rootleap-mgr > /data/local/tmp/rootleap-mgr_path",
                "rm -f /data/local/tmp/rootleap.done",
                EXPLOIT,
                WAIT,
                "su -c id",
                "grep -c kernelsu /proc/modules"), shell.commands);
        assertArrayEquals(new byte[]{1}, shell.inputs.get(0));
        assertArrayEquals(new byte[]{2}, shell.inputs.get(1));
        assertTrue(listener.ok);
        assertEquals("u:r:ksu:s0, kernelsu=1", listener.detail);
    }

    @Test
    public void failedIdentityCheckReportsIdWithoutClaimingRoot() {
        FakeShell shell = new FakeShell();
        shell.outputs.put("su -c id", "uid=2000(shell)");
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, new byte[]{2})).run(listener);

        assertFalse(listener.ok);
        assertEquals("uid=2000(shell)", listener.detail);
    }

    @Test
    public void anExploitThatIsStillRunningIsLeftAloneAndTheRunStillVerifies() {
        FakeShell shell = new FakeShell();
        shell.exitCodes.put(WAIT, 124);
        shell.outputs.put("su -c id", "uid=0(root) gid=0(root)");
        shell.outputs.put("grep -c kernelsu /proc/modules", "1\n");
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, new byte[]{2})).run(listener);

        assertTrue(listener.ok);
        assertEquals("u:r:ksu:s0, kernelsu=1", listener.detail);
    }

    @Test
    public void missingTimerStopsBeforeAnyShellCommand() {
        FakeShell shell = new FakeShell();
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(null, new byte[]{2})).run(listener);

        assertTrue(shell.commands.isEmpty());
        assertFalse(listener.ok);
        assertEquals("timer asset missing", listener.detail);
    }

    @Test
    public void missingKsudStopsBeforeRunningTheExploit() {
        FakeShell shell = new FakeShell();
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, null)).run(listener);

        assertEquals(List.of("cat > /data/local/tmp/timer && chmod 755 /data/local/tmp/timer"),
                shell.commands);
        assertFalse(listener.ok);
        assertEquals("manager ksud missing", listener.detail);
    }

    @Test
    public void failedPushDoesNotContinueTheSequence() {
        FakeShell shell = new FakeShell();
        shell.exitCodes.put("cat > /data/local/tmp/timer && chmod 755 /data/local/tmp/timer", 1);
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, new byte[]{2})).run(listener);

        assertEquals(1, shell.commands.size());
        assertFalse(listener.ok);
        assertEquals("push /data/local/tmp/timer rc=1", listener.detail);
    }

    @Test
    public void failedWriteStopsBeforeTheExploit() {
        FakeShell shell = new FakeShell();
        shell.exitCodes.put(WRITE_MANAGER, 1);
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, new byte[]{2})).run(listener);

        assertEquals(4, shell.commands.size());
        assertFalse(listener.ok);
        assertEquals("write /data/local/tmp/su_manager_pkg rc=1", listener.detail);
    }

    @Test
    public void checkUsesOnlyTheDiagnosticCommand() {
        FakeShell shell = new FakeShell();
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, new byte[]{2})).check(listener);

        assertEquals(List.of(
                "cat > /data/local/tmp/timer && chmod 755 /data/local/tmp/timer",
                "cd /data/local/tmp && timeout 60 ./timer ids"), shell.commands);
        assertTrue(listener.ok);
        assertEquals("check exit=0", listener.detail);
    }

    @Test
    public void aFailedCheckIsNotReportedAsClean() {
        FakeShell shell = new FakeShell();
        shell.exitCodes.put("cd /data/local/tmp && timeout 60 ./timer ids", 1);
        RecordingListener listener = new RecordingListener();

        new Rooting(shell, new FakePayloads(new byte[]{1}, new byte[]{2})).check(listener);

        assertFalse(listener.ok);
        assertEquals("check exit=1", listener.detail);
    }

    @Test
    public void moduleLoadedRejectsEmptyAndZeroCounts() {
        FakeShell shell = new FakeShell();
        assertFalse(Rooting.moduleLoaded(shell));
        shell.outputs.put("grep -c kernelsu /proc/modules", "0");
        assertFalse(Rooting.moduleLoaded(shell));
        shell.outputs.put("grep -c kernelsu /proc/modules", "2");
        assertTrue(Rooting.moduleLoaded(shell));
    }

    @Test
    public void exploitRunningNeedsALiveTimerFromTheStagingDirectory() {
        FakeShell shell = new FakeShell();
        assertFalse(Rooting.exploitRunning(shell));
        shell.outputs.put(TIMER_LOOKUP, "sh: pidof: not found");
        assertFalse(Rooting.exploitRunning(shell));
        shell.outputs.put(TIMER_LOOKUP, "rootleap-timer-running");
        assertTrue(Rooting.exploitRunning(shell));
    }

    private static final class FakePayloads implements Rooting.Payloads {
        private final byte[] timer;
        private final byte[] ksud;

        FakePayloads(byte[] timer, byte[] ksud) {
            this.timer = timer;
            this.ksud = ksud;
        }

        @Override
        public byte[] timer() {
            return timer;
        }

        @Override
        public byte[] managerKsud() {
            return ksud;
        }
    }

    private static final class FakeShell implements Rooting.Shell {
        final List<String> commands = new ArrayList<>();
        final List<byte[]> inputs = new ArrayList<>();
        final Map<String, String> outputs = new HashMap<>();
        final Map<String, Integer> exitCodes = new HashMap<>();

        @Override
        public int exec(String command, byte[] stdin, Rooting.Sink sink) throws IOException {
            commands.add(command);
            inputs.add(stdin);
            emit(command, sink);
            return exitCodes.getOrDefault(command, 0);
        }

        @Override
        public void start(String command, Rooting.Sink sink) throws IOException {
            commands.add(command);
            inputs.add(null);
            emit(command, sink);
        }

        private void emit(String command, Rooting.Sink sink) {
            String output = outputs.get(command);
            if (output != null && sink != null) {
                for (String line : output.split("\\n")) {
                    sink.line(line);
                }
            }
        }
    }

    private static final class RecordingListener implements Rooting.Listener {
        boolean ok;
        String detail;

        @Override
        public void log(String line) {
        }

        @Override
        public void finished(boolean ok, String detail) {
            this.ok = ok;
            this.detail = detail;
        }
    }
}
