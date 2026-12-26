package com.eefung.rootleap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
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

import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity implements Shizuku.OnRequestPermissionResultListener {

    private static final int REQUEST_PERMISSION = 1;

    private static final RunState state = new RunState();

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
            if (state.rootReady()) {
                openPackage(DeviceStatus.MANAGER_PACKAGE);
            } else {
                confirmRun();
            }
        });
        checkButton.setOnClickListener(v -> startCheck());
    }

    @Override
    protected void onStart() {
        super.onStart();
        state.attach(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderLog();
        refresh();
    }

    @Override
    protected void onStop() {
        state.detach(this);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(this);
        Shizuku.removeBinderReceivedListener(binderReceived);
        Shizuku.removeBinderDeadListener(binderDead);
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionResult(int requestCode, int grantResult) {
        refresh();
    }

    private void refresh() {
        if (renderStatus()) {
            probe(null);
        }
    }

    private boolean renderStatus() {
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
        if (state.busy()) {
            runButton.setEnabled(false);
            checkButton.setVisibility(View.GONE);
            stateText.setText(R.string.state_running);
            return false;
        }
        boolean rootReady = state.rootReady();
        runButton.setEnabled(shellAvailable && status.ready()
                && (rootReady || state.exploitState() == RunState.ExploitState.ABSENT));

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
            return true;
        }
        return false;
    }

    private void probe(String failure) {
        state.execute(() -> {
            boolean loaded = Rooting.moduleLoaded(shell);
            boolean running = Rooting.exploitRunning(shell);
            state.onMain(() -> {
                if (state.busy()) {
                    return;
                }
                state.setRootReady(loaded);
                state.setExploitState(running
                        ? RunState.ExploitState.ALIVE
                        : RunState.ExploitState.ABSENT);
                MainActivity current = state.screen();
                if (current != null) {
                    current.probed(failure);
                }
            });
        });
    }

    private void probed(String failure) {
        boolean loaded = state.rootReady();
        boolean running = state.exploitState() == RunState.ExploitState.ALIVE;
        if (loaded) {
            stateText.setText(R.string.state_root_ready);
            runButton.setText(R.string.action_open_manager);
            runButton.setEnabled(true);
            return;
        }
        runButton.setText(R.string.action_run);
        if (running) {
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
        if (state.busy() || state.exploitState() != RunState.ExploitState.ABSENT) {
            return;
        }
        state.setBusy(true);
        RunLog log = RunLog.session(logDir, "run");
        runButton.setEnabled(false);
        stateText.setText(R.string.state_running);
        state.clearLog();
        renderLog();
        appendLog(log, sessionHeader("run"));
        state.execute(() -> {
            boolean[] ok = {false};
            String[] detail = {"run aborted"};
            try {
                rooting.run(new Rooting.Listener() {
                    @Override
                    public void log(String line) {
                        appendLog(log, line);
                    }

                    @Override
                    public void finished(boolean success, String message) {
                        ok[0] = success;
                        detail[0] = message;
                    }
                });
            } finally {
                boolean result = ok[0];
                String message = detail[0];
                appendLog(log, "[run] finished ok=" + result + " detail=" + message);
                state.onMain(() -> {
                    state.setBusy(false);
                    if (result) {
                        state.setRootReady(true);
                    }
                    MainActivity current = state.screen();
                    if (current != null) {
                        current.runFinished(result, message);
                    }
                });
            }
        });
    }

    private void runFinished(boolean ok, String detail) {
        if (ok) {
            stateText.setText(R.string.state_root_ready);
            runButton.setText(R.string.action_open_manager);
            runButton.setEnabled(true);
            openPackage(DeviceStatus.MANAGER_PACKAGE);
            probe(null);
        } else {
            probe(detail);
        }
    }

    private void checkFinished(String detail) {
        renderStatus();
        stateText.setText(getString(R.string.state_check_done, detail));
    }

    private void appendLog(RunLog log, String line) {
        log.line(line);
        state.appendLog(line);
        state.onScreen(MainActivity::renderLog);
    }

    private void renderLog() {
        logView.setText(state.logText());
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void startCheck() {
        if (state.busy() || state.exploitState() != RunState.ExploitState.ABSENT) {
            return;
        }
        state.setBusy(true);
        RunLog log = RunLog.session(logDir, "check");
        runButton.setEnabled(false);
        checkButton.setVisibility(View.GONE);
        appendLog(log, sessionHeader("check"));
        state.execute(() -> {
            boolean[] ok = {false};
            String[] detail = {"check aborted"};
            try {
                rooting.check(new Rooting.Listener() {
                    @Override
                    public void log(String line) {
                        appendLog(log, line);
                    }

                    @Override
                    public void finished(boolean success, String message) {
                        ok[0] = success;
                        detail[0] = message;
                    }
                });
            } finally {
                boolean result = ok[0];
                String message = detail[0];
                appendLog(log, "[check] finished ok=" + result + " detail=" + message);
                state.onMain(() -> {
                    state.setBusy(false);
                    MainActivity current = state.screen();
                    if (current != null) {
                        current.checkFinished(message);
                    }
                });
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
