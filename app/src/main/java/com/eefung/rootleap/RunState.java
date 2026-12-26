package com.eefung.rootleap;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class RunState {

    enum ExploitState {
        UNKNOWN,
        ABSENT,
        ALIVE
    }

    private static final int MAX_LOG_CHARS = 200_000;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuffer logText = new StringBuffer();

    private boolean busy;
    private boolean rootReady;
    private ExploitState exploitState = ExploitState.UNKNOWN;
    private MainActivity screen;

    void attach(MainActivity activity) {
        screen = activity;
    }

    void detach(MainActivity activity) {
        if (screen == activity) {
            screen = null;
        }
    }

    MainActivity screen() {
        return screen;
    }

    boolean busy() {
        return busy;
    }

    boolean rootReady() {
        return rootReady;
    }

    ExploitState exploitState() {
        return exploitState;
    }

    void setBusy(boolean value) {
        busy = value;
    }

    void setRootReady(boolean value) {
        rootReady = value;
    }

    void setExploitState(ExploitState value) {
        exploitState = value;
    }

    void execute(Runnable task) {
        worker.execute(task);
    }

    void onMain(Runnable action) {
        main.post(action);
    }

    void onScreen(Consumer<MainActivity> action) {
        main.post(() -> {
            MainActivity current = screen;
            if (current != null) {
                action.accept(current);
            }
        });
    }

    synchronized void clearLog() {
        logText.setLength(0);
    }

    synchronized void appendLog(String line) {
        logText.append(line).append('\n');
        if (logText.length() > MAX_LOG_CHARS) {
            logText.delete(0, logText.length() - MAX_LOG_CHARS);
        }
    }

    synchronized String logText() {
        return logText.toString();
    }
}
