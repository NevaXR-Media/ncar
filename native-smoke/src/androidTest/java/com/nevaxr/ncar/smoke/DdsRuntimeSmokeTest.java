package com.nevaxr.ncar.smoke;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertThrows;

/** Loads every JNI dependency without Rive or opening DDS topics/network contexts. */
@RunWith(AndroidJUnit4.class)
public class DdsRuntimeSmokeTest {
    @Test public void loadsDdsWithoutRive() throws Exception {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("app.rive.RiveFile"));
        Class.forName("tr.com.togg.jdds.DdsContext", true, getClass().getClassLoader());
    }
}
