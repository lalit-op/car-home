package org.swiftlauncher.core;

import android.content.Context;
import android.content.Intent;
import android.test.InstrumentationTestCase;
import org.swiftlauncher.host.Dashboard;

public class DeviceTest extends InstrumentationTestCase {
    public void testLauncherAndMapsGuards() {
        Context context = getInstrumentation().getTargetContext();
        Intent launch = new Intent(context, Dashboard.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Dashboard host = (Dashboard) getInstrumentation().startActivitySync(launch);
        try {
            assertNotNull(host.findViewById(org.swiftlauncher.R.id.drive));
            Maps maps = new Maps(host);
            assertFalse(maps.launch(Maps.Mode.WINDOW, null, ""));
            if (!host.isInMultiWindowMode()) assertFalse(maps.launch(Maps.Mode.ADJACENT, null, ""));
            assertTrue(new Audio(host).max() > 0);
            assertNotNull(new Apps(host, new Preferences(host)).installed());
        } finally {
            getInstrumentation().runOnMainSync(host::finish);
        }
    }
}
