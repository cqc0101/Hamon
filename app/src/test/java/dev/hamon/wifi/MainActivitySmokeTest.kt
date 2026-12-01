package dev.hamon.wifi

import org.junit.Assert.assertNotNull
import androidx.core.content.ContextCompat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class MainActivitySmokeTest {
    @Test fun startsAndStopsWithoutLocationPermission() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            assertNotNull(controller.get())
            assertNotNull(ContextCompat.getDrawable(controller.get(), R.mipmap.ic_launcher))
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
