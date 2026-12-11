package dev.david.tessel.platform.store

import android.app.AlertDialog
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.david.tessel.core.stats.Ledger
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PreBetaEpochTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun file(name: String) = File(context.filesDir, name)

    @Test fun legacyRemainsUntilConsentAndPaidWalletSurvivesExactlyOnce() {
        val old = Ledger().apply { openPurchaseWallet() }
        val wallet = checkNotNull(old.purchaseWallet)
        assertTrue(old.applyPurchaseTotals(wallet, 60, 9))
        old.grantTestCurrency(200, 30)
        file("ledger.dat").writeBytes(old.write())
        val oldRun = file("solo-1.save").apply { writeText("old run") }
        val session = File(context.noBackupFilesDir, "social.session").apply { writeText("protected") }
        val store = context.getSharedPreferences("tessel", Context.MODE_PRIVATE)
        store.edit().putLong("player_id", 710).putBoolean("dev_infinite_gold", true).commit()
        val updates = context.getSharedPreferences("test-updates", Context.MODE_PRIVATE)
        updates.edit().putString("channel", "EXPERIMENTAL").commit()

        val epoch = PreBetaEpoch(context)
        assertEquals(PreBetaEpoch.Status.CONSENT, epoch.status())
        assertTrue(oldRun.exists())
        assertTrue(file("ledger.dat").exists())

        epoch.accept()
        val profile = LocalProfile(context, false)
        val newFile = File(profile.directory, "ledger.dat")
        val reset = checkNotNull(Ledger.read(newFile.readBytes()))
        assertEquals(wallet, reset.purchaseWallet)
        assertEquals(60, reset.gold)
        assertEquals(9, reset.gems)
        assertTrue(reset.applyPurchaseTotals(wallet, 60, 9))
        assertEquals(60, reset.gold)
        assertFalse(oldRun.exists())
        assertFalse(file("ledger.dat").exists())
        assertFalse(store.contains("dev_infinite_gold"))
        assertEquals(710L, store.getLong("player_id", 0))
        assertEquals("protected", session.readText())
        assertEquals("EXPERIMENTAL", updates.getString("channel", ""))
        reset.grantTestCurrency(1, 0)
        newFile.writeBytes(reset.write())
        // An older device backup can still arrive with legacy files. The new profile never reads them.
        file("ledger.dat").writeBytes(old.write())
        assertEquals(PreBetaEpoch.Status.READY, PreBetaEpoch(context).status())
        PreBetaEpoch(context).accept()
        assertEquals(61, checkNotNull(Ledger.read(newFile.readBytes())).gold)
    }

    @Test fun acceptedMigrationCanFinishAfterMarkerAndBeforeOldFilesWereRemoved() {
        val epoch = PreBetaEpoch(context)
        val profile = LocalProfile(context, false)
        File(profile.directory, "epoch").writeText("prebeta-1:accepted")
        val old = file("coop.save").apply { writeText("old team") }
        assertEquals(PreBetaEpoch.Status.RESUME, epoch.status())
        epoch.accept()
        assertFalse(old.exists())
        assertEquals(PreBetaEpoch.Status.READY, epoch.status())
    }

    @Test fun upgradeOffersAnExplicitExitBeforeAnyOldDataIsErased() {
        val old = file("ledger.dat").apply { writeBytes(Ledger().write()) }
        val activity = Robolectric.buildActivity(dev.david.tessel.MainActivity::class.java).setup().get()
        val notice = checkNotNull(ShadowAlertDialog.getLatestAlertDialog())
        assertEquals("Reset and continue", notice.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertTrue(old.isFile)
        notice.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(activity.isFinishing)
        assertTrue(old.isFile)
        assertEquals(PreBetaEpoch.Status.CONSENT, PreBetaEpoch(context).status())
    }

    @Test fun freshInstallationDoesNotNeedResetConsent() {
        assertEquals(PreBetaEpoch.Status.READY, PreBetaEpoch(context).status())
        assertFalse(File(LocalProfile(context, false).directory, "ledger.dat").exists())
    }
}
