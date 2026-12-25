package com.eefung.rootleap.rooting;

import java.util.List;

public final class DeviceStatus {

    public static final List<String> SUPPORTED_RELEASES = List.of(
            "6.1.124-android14-11-maybe-dirty",
            "6.1.57-android14-11-maybe-dirty");
    public static final String MANAGER_PACKAGE = "com.rifsxd.ksunext";
    // The kernel addresses the exploit plants come from this device's boot image.
    public static final String SUPPORTED_DEVICE = "PD2352";

    public enum ManagerState {
        OK,
        NOT_INSTALLED,
        NO_KSUD
    }

    public final String release;
    public final boolean deviceSupported;
    public final boolean kernelSupported;
    public final String managerPackage;
    public final ManagerState managerState;

    public DeviceStatus(String release, String device, ManagerState managerState) {
        this.release = release;
        this.deviceSupported = SUPPORTED_DEVICE.equals(device);
        this.kernelSupported = targetProfile(release) != null;
        this.managerPackage = managerState == ManagerState.OK ? MANAGER_PACKAGE : null;
        this.managerState = managerState;
    }

    public boolean ready() {
        return deviceSupported && kernelSupported && managerPackage != null;
    }

    public static String targetProfile(String release) {
        if (!SUPPORTED_RELEASES.contains(release)) {
            return null;
        }
        int split = release.indexOf('-');
        return split > 0 ? release.substring(0, split) : null;
    }
}
