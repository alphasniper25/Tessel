package dev.david.tessel

import android.content.Context
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.LocalProfile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityStartupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun freshAndCompletedEpochStartTheNormalActivity() {
        fun launch() {
            Robolectric.buildActivity(MainActivity::class.java).setup().use { controller ->
                val activity = controller.get()
                assertFalse(activity.isFinishing)
                val root = activity.findViewById<FrameLayout>(android.R.id.content)
                assertEquals(2, (root.getChildAt(0) as FrameLayout).childCount)
            }
        }

        launch()
        val ledger = File(LocalProfile(context, false).directory, "ledger.dat")
        val prior = checkNotNull(Ledger.read(ledger.readBytes()))
        prior.grantTestCurrency(91, 4)
        ledger.writeBytes(prior.write())
        launch()
        assertEquals(prior.gold, checkNotNull(Ledger.read(ledger.readBytes())).gold)
    }
}
