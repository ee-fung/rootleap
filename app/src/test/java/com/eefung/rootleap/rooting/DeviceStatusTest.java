package com.eefung.rootleap.rooting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class DeviceStatusTest {

    @Test
    public void onlySupportedKernelsAndUsableManagerAreReady() {
        for (String release : DeviceStatus.SUPPORTED_RELEASES) {
            DeviceStatus ready = new DeviceStatus(release, DeviceStatus.SUPPORTED_DEVICE,
                    DeviceStatus.ManagerState.OK);
            assertTrue(ready.ready());
            assertEquals(DeviceStatus.ManagerState.OK, ready.managerState);
            assertEquals(DeviceStatus.MANAGER_PACKAGE, ready.managerPackage);
        }

        assertFalse(new DeviceStatus("other", DeviceStatus.SUPPORTED_DEVICE,
                DeviceStatus.ManagerState.OK).ready());
        assertFalse(new DeviceStatus(DeviceStatus.SUPPORTED_RELEASES.get(0),
                DeviceStatus.SUPPORTED_DEVICE, DeviceStatus.ManagerState.NO_KSUD).ready());
    }

    @Test
    public void anotherDeviceIsNeverReady() {
        for (String release : DeviceStatus.SUPPORTED_RELEASES) {
            DeviceStatus status = new DeviceStatus(release, "raven", DeviceStatus.ManagerState.OK);
            assertFalse(status.deviceSupported);
            assertFalse(status.ready());
        }
    }

    @Test
    public void targetProfileSelectsTheMatchingTimerAsset() {
        assertEquals("6.1.57", DeviceStatus.targetProfile("6.1.57-android14-11-maybe-dirty"));
        assertEquals("6.1.124", DeviceStatus.targetProfile("6.1.124-android14-11-maybe-dirty"));
        assertNull(DeviceStatus.targetProfile("6.1.57-other"));
    }

    @Test
    public void managerStatesDistinguishMissingApkAndMissingKsud() {
        DeviceStatus missing = new DeviceStatus(
                DeviceStatus.SUPPORTED_RELEASES.get(0), DeviceStatus.SUPPORTED_DEVICE,
                DeviceStatus.ManagerState.NOT_INSTALLED);
        assertEquals(DeviceStatus.ManagerState.NOT_INSTALLED, missing.managerState);
        assertNull(missing.managerPackage);

        DeviceStatus noKsud = new DeviceStatus(
                DeviceStatus.SUPPORTED_RELEASES.get(0), DeviceStatus.SUPPORTED_DEVICE,
                DeviceStatus.ManagerState.NO_KSUD);
        assertEquals(DeviceStatus.ManagerState.NO_KSUD, noKsud.managerState);
        assertNull(noKsud.managerPackage);
    }
}
