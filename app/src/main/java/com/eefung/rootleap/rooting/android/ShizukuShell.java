package com.eefung.rootleap.rooting.android;

import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.util.Log;

import com.eefung.rootleap.rooting.Rooting;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;

/**
 * Borrows the shell Shizuku already holds.
 *
 * <p>The process runs at uid 2000, which is the identity the vulnerability
 * expects. The api's own {@code newProcess} is not public in 13.1.5, so the
 * service is reached the way the library reaches it internally: the received
 * binder, wrapped for the service's transact protocol, and the
 * {@code IShizukuService} stub over it.
 */
public final class ShizukuShell implements Rooting.Shell {

    private static final String TAG = "Rootleap";

    private final Object sinkLock = new Object();

    public ShizukuShell() {
    }

    public static boolean available() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable notRunning) {
            return false;
        }
    }

    @Override
    public int exec(String command, byte[] stdin, Rooting.Sink sink) throws IOException {
        Process process = new RemoteProcess(launch(command));
        AtomicReference<IOException> streamFailure = new AtomicReference<>();
        Consumer<IOException> collectFailure = error -> streamFailure.compareAndSet(null, error);
        Thread output = pump(process.getInputStream(), sink, collectFailure);
        Thread errors = pump(process.getErrorStream(), sink, collectFailure);
        output.start();
        errors.start();
        AtomicReference<IOException> feederFailure = new AtomicReference<>();
        Thread feeder = null;
        if (stdin != null) {
            byte[] bytes = stdin;
            feeder = new Thread(() -> {
                try (OutputStream toProcess = process.getOutputStream()) {
                    toProcess.write(bytes);
                    toProcess.flush();
                } catch (IOException error) {
                    feederFailure.compareAndSet(null, error);
                }
            }, "rootleap-stdin");
            feeder.start();
        } else {
            closeQuietly(process.getOutputStream());
        }

        int exit;
        try {
            exit = process.waitFor();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            process.destroy();
            throw new IOException("shizuku: interrupted", interrupted);
        }
        join(output);
        join(errors);
        join(feeder);
        IOException failure = feederFailure.get();
        if (failure == null) {
            failure = streamFailure.get();
        }
        if (failure != null && exit == 0) {
            throw failure;
        }
        return exit;
    }

    @Override
    public void start(String command, Rooting.Sink sink) throws IOException {
        Process process = new RemoteProcess(launch(command));
        Consumer<IOException> logFailure = error -> Log.w(TAG, "shizuku output stream failed", error);
        Thread output = pump(process.getInputStream(), sink, logFailure);
        Thread errors = pump(process.getErrorStream(), sink, logFailure);
        output.start();
        errors.start();
        closeQuietly(process.getOutputStream());
    }

    private static IRemoteProcess launch(String command) throws IOException {
        try {
            return service().newProcess(new String[]{"sh", "-c", command}, null, null);
        } catch (RemoteException e) {
            throw new IOException("shizuku: could not start the shell: " + e.getMessage(), e);
        } catch (SecurityException denied) {
            throw new IOException("shizuku: permission denied", denied);
        }
    }

    private static void closeQuietly(OutputStream stream) {
        try {
            stream.close();
        } catch (IOException ignored) {
        }
    }

    private static IShizukuService service() throws RemoteException {
        IBinder binder = Shizuku.getBinder();
        if (binder == null) {
            throw new RemoteException("shizuku: no binder (not running)");
        }
        return IShizukuService.Stub.asInterface(new ShizukuBinderWrapper(binder));
    }

    private Thread pump(InputStream from, Rooting.Sink sink, Consumer<IOException> onFailure) {
        Thread thread = new Thread(() -> {
            try (BufferedReader reader =
                         new BufferedReader(new InputStreamReader(from, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (sink != null) {
                        synchronized (sinkLock) {
                            sink.line(line);
                        }
                    }
                }
            } catch (IOException error) {
                onFailure.accept(error);
            }
        }, "rootleap-output");
        thread.setDaemon(true);
        return thread;
    }

    private static void join(Thread thread) {
        if (thread == null) {
            return;
        }
        try {
            thread.join(10_000);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class RemoteProcess extends Process {

        private final IRemoteProcess remote;
        private final OutputStream toProcess;
        private final InputStream fromProcess;
        private final InputStream errors;

        RemoteProcess(IRemoteProcess remote) throws IOException {
            this.remote = remote;
            try {
                toProcess =
                        new ParcelFileDescriptor.AutoCloseOutputStream(remote.getOutputStream());
                fromProcess =
                        new ParcelFileDescriptor.AutoCloseInputStream(remote.getInputStream());
                errors = new ParcelFileDescriptor.AutoCloseInputStream(remote.getErrorStream());
            } catch (RemoteException e) {
                throw new IOException("shizuku: could not open the process streams", e);
            }
        }

        @Override
        public OutputStream getOutputStream() {
            return toProcess;
        }

        @Override
        public InputStream getInputStream() {
            return fromProcess;
        }

        @Override
        public InputStream getErrorStream() {
            return errors;
        }

        @Override
        public int waitFor() throws InterruptedException {
            try {
                return remote.waitFor();
            } catch (RemoteException e) {
                throw new IllegalStateException("shizuku: waitFor failed", e);
            }
        }

        @Override
        public int exitValue() {
            try {
                return remote.exitValue();
            } catch (RemoteException e) {
                throw new IllegalStateException("shizuku: exitValue failed", e);
            }
        }

        @Override
        public void destroy() {
            try {
                remote.destroy();
            } catch (RemoteException ignored) {
            }
        }
    }
}
