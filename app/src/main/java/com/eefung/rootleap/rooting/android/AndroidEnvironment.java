package com.eefung.rootleap.rooting.android;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import com.eefung.rootleap.rooting.DeviceStatus;
import com.eefung.rootleap.rooting.Rooting;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class AndroidEnvironment implements Rooting.Payloads {

    private static final String KSUD_ENTRY = "lib/arm64-v8a/libksud.so";

    private final Context context;

    public AndroidEnvironment(Context context) {
        this.context = context.getApplicationContext();
    }

    public DeviceStatus readStatus() {
        String release = System.getProperty("os.version", "");
        PackageInfo manager = managerInfo();
        DeviceStatus.ManagerState state = manager == null
                ? DeviceStatus.ManagerState.NOT_INSTALLED
                : hasKsud(manager) ? DeviceStatus.ManagerState.OK : DeviceStatus.ManagerState.NO_KSUD;
        return new DeviceStatus(release, Build.DEVICE, state);
    }

    public String managerLabel(String packageName) {
        PackageManager manager = context.getPackageManager();
        try {
            return manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    @Override
    public byte[] timer() {
        String profile = DeviceStatus.targetProfile(System.getProperty("os.version", ""));
        if (profile == null) {
            return null;
        }
        try (InputStream in = context.getAssets().open("timer-" + profile)) {
            return readBytes(in);
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public byte[] managerKsud() throws IOException {
        PackageInfo info = managerInfo();
        if (info == null) {
            return null;
        }
        try (ZipFile apk = new ZipFile(info.applicationInfo.sourceDir)) {
            ZipEntry entry = apk.getEntry(KSUD_ENTRY);
            if (entry == null) {
                return null;
            }
            try (InputStream in = apk.getInputStream(entry)) {
                return readBytes(in);
            }
        }
    }

    private PackageInfo managerInfo() {
        try {
            return context.getPackageManager().getPackageInfo(DeviceStatus.MANAGER_PACKAGE, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private static boolean hasKsud(PackageInfo info) {
        try (ZipFile apk = new ZipFile(info.applicationInfo.sourceDir)) {
            return apk.getEntry(KSUD_ENTRY) != null;
        } catch (IOException e) {
            return false;
        }
    }

    private static byte[] readBytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1 << 16];
        int read;
        while ((read = in.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
