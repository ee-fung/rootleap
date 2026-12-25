package com.eefung.rootleap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import com.eefung.rootleap.rooting.DeviceStatus;
import com.eefung.rootleap.rooting.Rooting;
import com.eefung.rootleap.rooting.RunLog;
import com.eefung.rootleap.rooting.android.AndroidEnvironment;
import com.eefung.rootleap.rooting.android.ShizukuShell;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity implements Shizuku.OnRequestPermissionResultListener {

    private static final int REQUEST_PERMISSION = 1;

    // A run outlives the screen that started it: a rotation recreates the
    // activity while the exploit keeps going, so the worker, the in-flight flag
    // and the log text belong to the process.
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final StringBuffer logText = new StringBuffer();
    private static volatile boolean busy;
    // The loaded module belongs to the device, so a new screen must not forget it.
    private static volatile boolean rootReady;
    // A timer process still alive from this or an earlier app process. A new
    // process has not asked the device yet, so it assumes one is there until
    // the first probe answers.
    private static volatile boolean exploitAlive = true;
    // Only ever read and written on the main thread.
    private static MainActivity live;

    private final ShizukuShell shell = new ShizukuShell();

    private File logDir;

    private AndroidEnvironment environment;
    private Rooting rooting;

    private TextView deviceValue;
    private TextView kernelValue;
    private TextView managerValue;
    private TextView stateText;
    private TextView logView;
    private ScrollView logScroll;
    private Button runButton;
    private Button checkButton;
    private Button grantButton;
    private Button shizukuButton;

    // The binder arrives after onResume on a cold start, so the screen refreshes
    // when it does instead of only when the activity is re-shown. The request
    // lives here too, because Shizuku's dialog is its own activity and asking on
    // every resume would reopen it after a denial.
    private final Shizuku.OnBinderReceivedListener binderReceived = () -> runOnUiThread(() -> {
        if (Shizuku.pingBinder()
                && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            requestShizuku();
        }
        refresh();
    });
    private final Shizuku.OnBinderDeadListener binderDead =
            () -> runOnUiThread(this::refresh);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        bindViews();
        live = this;
        renderLog();
        environment = new AndroidEnvironment(this);
        rooting = new Rooting(shell, environment);
        // External files live under /sdcard/Android/data/<package>/files, which
        // adb shell reads without root.
        logDir = getExternalFilesDir(null);
        if (logDir == null) {
            logDir = getFilesDir();
        }
        Shizuku.addRequestPermissionResultListener(this);
        Shizuku.addBinderReceivedListenerSticky(binderReceived);
        Shizuku.addBinderDeadListener(binderDead);
    }

    private void bindViews() {
        deviceValue = findViewById(R.id.deviceValue);
        kernelValue = findViewById(R.id.kernelValue);
        managerValue = findViewById(R.id.managerValue);
        stateText = findViewById(R.id.stateText);
        logView = findViewById(R.id.logView);
        logScroll = findViewById(R.id.logScroll);
        runButton = findViewById(R.id.runButton);
        checkButton = findViewById(R.id.checkButton);
        grantButton = findViewById(R.id.grantButton);
        shizukuButton = findViewById(R.id.shizukuButton);

        grantButton.setOnClickListener(v -> requestShizuku());
        shizukuButton.setOnClickListener(v -> openPackage("moe.shizuku.privileged.api"));
        runButton.setOnClickListener(v -> {
            if (rootReady) {
                openPackage(DeviceStatus.MANAGER_PACKAGE);
            } else {
                confirmRun();
            }
        });
        checkButton.setOnClickListener(v -> startCheck());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(this);
        Shizuku.removeBinderReceivedListener(binderReceived);
        Shizuku.removeBinderDeadListener(binderDead);
        if (live == this) {
            live = null;
        }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionResult(int requestCode, int grantResult) {
        refresh();
    }

    private void refresh() {
        DeviceStatus status = environment.readStatus();
        boolean shellAvailable = ShizukuShell.available();

        deviceValue.setText(Build.MANUFACTURER + " " + Build.MODEL);
        kernelValue.setText(status.release);
        switch (status.managerState) {
            case OK:
                managerValue.setText(environment.managerLabel(status.managerPackage));
                break;
            case NO_KSUD:
                managerValue.setText(R.string.manager_no_ksud);
                break;
            default:
                managerValue.setText(R.string.manager_not_installed);
                break;
        }

        grantButton.setVisibility(shellAvailable ? View.GONE : View.VISIBLE);
        shizukuButton.setVisibility(shellAvailable ? View.GONE : View.VISIBLE);
        if (busy) {
            // A run that started on an earlier screen still owns the buttons.
            runButton.setEnabled(false);
            checkButton.setVisibility(View.GONE);
            stateText.setText(R.string.state_running);
            return;
        }
        // Run waits for the device: it opens the manager with root, or starts
        // nothing while an earlier run is still on the phone.
        runButton.setEnabled(shellAvailable && status.ready() && (rootReady || !exploitAlive));

        if (!status.deviceSupported) {
            stateText.setText(R.string.device_unsupported);
        } else if (!shellAvailable) {
            stateText.setText(R.string.shizuku_missing);
        } else if (!status.kernelSupported) {
            stateText.setText(getString(R.string.kernel_unsupported_detail,
                    String.join(" / ", DeviceStatus.SUPPORTED_RELEASES)));
        } else if (status.managerPackage == null) {
            stateText.setText(R.string.manager_missing);
        } else {
            stateText.setText(rootReady ? R.string.state_root_ready : R.string.shizuku_ready);
            runButton.setText(rootReady ? R.string.action_open_manager : R.string.action_run);
            probe(null);
        }
    }

    /** Asks the device what an earlier run left behind, which no screen can know by itself. */
    private void probe(String failure) {
        worker.execute(() -> {
            boolean loaded = Rooting.moduleLoaded(shell);
            boolean running = Rooting.exploitRunning(shell);
            onScreen(screen -> screen.probed(loaded, running, failure));
        });
    }

    private void probed(boolean loaded, boolean running, String failure) {
        if (busy) {
            // The probe was queued before a run started; that run reports its own result.
            return;
        }
        exploitAlive = running;
        rootReady = loaded;
        if (loaded) {
            stateText.setText(R.string.state_root_ready);
            runButton.setText(R.string.action_open_manager);
            runButton.setEnabled(true);
            return;
        }
        runButton.setText(R.string.action_run);
        if (running) {
            // A failed run names its own cause; a run from another process is anonymous.
            stateText.setText(failure != null
                    ? getString(R.string.state_failed_restart, failure)
                    : getString(R.string.state_previous_run));
            runButton.setEnabled(false);
            checkButton.setVisibility(View.GONE);
            return;
        }
        stateText.setText(failure != null
                ? getString(R.string.state_failed_restart, failure)
                : getString(R.string.shizuku_ready));
        runButton.setEnabled(ShizukuShell.available() && environment.readStatus().ready());
        if (failure != null) {
            checkButton.setVisibility(View.VISIBLE);
        }
    }

    private void requestShizuku() {
        try {
            Shizuku.requestPermission(REQUEST_PERMISSION);
        } catch (Throwable t) {
            stateText.setText(R.string.shizuku_missing);
        }
    }

    private void confirmRun() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_title)
                .setMessage(R.string.confirm_message)
                .setNegativeButton(R.string.confirm_cancel, null)
                .setPositiveButton(R.string.confirm_continue, (dialog, which) -> startRun())
                .show();
    }

    private void startRun() {
        if (busy || exploitAlive) {
            return;
        }
        busy = true;
        RunLog log = RunLog.session(logDir, "run");
        runButton.setEnabled(false);
        stateText.setText(R.string.state_running);
        logText.setLength(0);
        renderLog();
        appendLog(log, sessionHeader("run"));
        worker.execute(() -> {
            try {
                rooting.run(new Rooting.Listener() {
                    @Override
                    public void log(String line) {
                        appendLog(log, line);
                    }

                    @Override
                    public void finished(boolean ok, String detail) {
                        appendLog(log, "[run] finished ok=" + ok + " detail=" + detail);
                        onScreen(screen -> screen.runFinished(ok, detail));
                    }
                });
            } finally {
                busy = false;
            }
        });
    }

    private void runFinished(boolean ok, String detail) {
        if (ok) {
            rootReady = true;
            stateText.setText(R.string.state_root_ready);
            runButton.setText(R.string.action_open_manager);
            runButton.setEnabled(true);
            openPackage(DeviceStatus.MANAGER_PACKAGE);
            probe(null);
        } else {
            // The buttons wait for the probe: a failed run may have left its timer parked.
            probe(detail);
        }
    }

    private void checkFinished(String detail) {
        // Not refresh(): the worker clears busy right after this runs, so refresh()
        // could take its busy branch and leave Run disabled until the next resume.
        runButton.setEnabled(ShizukuShell.available() && environment.readStatus().ready());
        stateText.setText(getString(R.string.state_check_done, detail));
    }

    // A rotation replaces the screen while a run keeps going, so a result goes to
    // whichever screen is showing when it is delivered.
    private static void onScreen(Consumer<MainActivity> work) {
        main.post(() -> {
            MainActivity current = live;
            if (current != null) {
                work.accept(current);
            }
        });
    }

    // A stalled process may never run the posted UI work, so the file write must
    // not wait for it.
    private void appendLog(RunLog log, String line) {
        log.line(line);
        logText.append(line).append('\n');
        if (logText.length() > 200_000) {
            logText.delete(0, logText.length() - 200_000);
        }
        onScreen(MainActivity::renderLog);
    }

    private void renderLog() {
        logView.setText(logText.toString());
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void startCheck() {
        if (busy || exploitAlive) {
            return;
        }
        busy = true;
        RunLog log = RunLog.session(logDir, "check");
        runButton.setEnabled(false);
        checkButton.setVisibility(View.GONE);
        appendLog(log, sessionHeader("check"));
        worker.execute(() -> {
            try {
                rooting.check(new Rooting.Listener() {
                    @Override
                    public void log(String line) {
                        appendLog(log, line);
                    }

                    @Override
                    public void finished(boolean ok, String detail) {
                        appendLog(log, "[check] finished ok=" + ok + " detail=" + detail);
                        onScreen(screen -> screen.checkFinished(detail));
                    }
                });
            } finally {
                busy = false;
            }
        });
    }

    private String sessionHeader(String action) {
        DeviceStatus status = environment.readStatus();
        return "[" + action + "] kernel=" + status.release
                + " manager=" + status.managerPackage;
    }

    private void openPackage(String packageName) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (intent == null) {
            return;
        }
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
        }
    }
}
