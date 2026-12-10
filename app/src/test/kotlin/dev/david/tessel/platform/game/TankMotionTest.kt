package dev.david.tessel.platform.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TankMotionTest {
    @Test fun stationaryAimUsesShortestTurnAcrossTheWrapAndSettlesAtRest() {
        val pose = TankMotion()
        sample(pose, 0, yaw = 171f)
        sample(pose, 16, yaw = -171f, aiming = true)
        assertTrue(TankMotion.shortestTurn(171f, pose.hullHeading) in 0f..18f)
        assertTrue(TankMotion.shortestTurn(171f, pose.weaponHeading) in 0f..18f)
        for (frame in 2..82) sample(pose, frame * 16L, yaw = -171f)
        assertEquals(-171f, pose.hullHeading, .11f)
        assertEquals(-171f, pose.weaponHeading, .11f)
        assertFalse(pose.moving)
        val resting = pose.hullHeading
        repeat(30) { i -> sample(pose, 1_330L + 16L * i, x = if (i % 2 == 0) .04f else -.04f, yaw = -171f) }
        assertEquals(resting, pose.hullHeading, .001f)
    }

    @Test fun hullFollowsAcceptedTravelAndReturnsTowardAimOnlyWhenAiming() {
        val pose = TankMotion()
        sample(pose, 0)
        for (frame in 1..36) sample(pose, frame * 16L, y = frame * 3f)
        assertTrue(pose.moving)
        assertEquals(90f, pose.hullHeading, .2f)
        assertEquals(0f, pose.weaponHeading, .01f)

        for (frame in 37..70) sample(pose, frame * 16L, y = 108f)
        assertFalse(pose.moving)
        assertEquals(90f, pose.hullHeading, .2f)
        sample(pose, 71 * 16L, y = 108f, aiming = true)
        assertTrue(pose.hullHeading in 0f..89f)
        for (frame in 72..108) sample(pose, frame * 16L, y = 108f, aiming = true)
        assertEquals(0f, pose.hullHeading, .2f)
    }

    @Test fun deadZoneUsesDifferentStartsAndStopsAndAShortGracePeriod() {
        val pose = TankMotion()
        sample(pose, 0)
        sample(pose, 20, x = .32f)
        assertFalse("16 u/s cannot start moving", pose.moving)
        sample(pose, 40, x = .82f)
        assertTrue("25 u/s starts moving", pose.moving)
        sample(pose, 60, x = 1.14f)
        assertTrue("16 u/s sustains already active motion", pose.moving)
        sample(pose, 80, x = 1.17f)
        sample(pose, 100, x = 1.14f)
        assertTrue("A brief pause cannot switch orientation modes", pose.moving)
        sample(pose, 120, x = 1.17f)
        assertFalse(pose.moving)
    }

    @Test fun dampingIsConsistentAcrossFrameRatesAndLaunchUsesExactAim() {
        fun after(step: Int): TankMotion {
            val pose = TankMotion()
            sample(pose, 0)
            for (time in step..480 step step) sample(pose, time.toLong(), y = time * .24f, yaw = -110f, aiming = true)
            return pose
        }
        val slow = after(32)
        val fast = after(8)
        assertEquals(slow.hullHeading, fast.hullHeading, .035f)
        assertEquals(slow.weaponHeading, fast.weaponHeading, .035f)

        val pose = TankMotion()
        sample(pose, 0)
        pose.launch(1, 0f, -1f)
        sample(pose, 16, y = 4f, yaw = 145f, tick = 1)
        assertEquals(-90f, pose.weaponHeading, .001f)
        assertEquals(-1f, pose.weaponY, .001f)
        assertTrue("A launch must not steer the hull", pose.hullHeading in 0f..30f)
        sample(pose, 32, y = 8f, yaw = 145f, tick = 2)
        assertTrue(abs(TankMotion.shortestTurn(-90f, pose.weaponHeading)) in 1f..125f)
    }

    private fun sample(
        motion: TankMotion, millis: Long, x: Float = 0f, y: Float = 0f,
        yaw: Float = 0f, aiming: Boolean = false, tick: Int = (millis * 60L / 1_000L).toInt(),
    ) {
        val angle = Math.toRadians(yaw.toDouble())
        motion.update(millis * 1_000_000L, tick, x, y, cos(angle).toFloat(), sin(angle).toFloat(), aiming)
    }
}
