package dev.david.tessel.core.sim

import dev.david.tessel.core.content.EvolutionPreviewGeometry
import dev.david.tessel.core.content.HullVisual
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.platform.game.ArsenalBodyShape
import dev.david.tessel.platform.game.ArsenalBodyVisual
import dev.david.tessel.platform.game.ArsenalGearMounts
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArsenalGearMountsTest {
    @Test fun allFramesUseNativeBarrelWidthsAxesAndPhysicalTips() {
        assertEquals(33, TankEvolution.entries.size)
        val headings = (0..7).map { Math.toRadians(it * 45.0).toFloat() } + listOf(.19f, -.61f, 4.93f)
        for (frame in TankEvolution.entries) {
            val base = TankWeaponGeometry.baseRadius(frame)
            for (caliber in listOf(base, base * 2.8f)) {
                val mounts = TankWeaponGeometry.projectileMounts(frame, projectileRadius = caliber)
                assertEquals(frame.label, mounts.isNotEmpty(), ArsenalGearMounts.hasProjectileMounts(frame))
                for (mount in mounts) for (heading in headings) {
                    val aimX = cos(heading)
                    val aimY = sin(heading)
                    val rootX = ArsenalGearMounts.rotateX(mount.rootX, mount.rootY, aimX, aimY)
                    val rootY = ArsenalGearMounts.rotateY(mount.rootX, mount.rootY, aimX, aimY)
                    val dx = mount.directionX(aimX, aimY)
                    val dy = mount.directionY(aimX, aimY)
                    assertEquals(1f, hypot(dx, dy), .00001f)
                    for (scale in listOf(.7f, 14f, 125f)) {
                        assertEquals(mount.muzzleX(aimX, aimY) * scale, (rootX + dx * mount.length) * scale, .0001f)
                        assertEquals(mount.muzzleY(aimX, aimY) * scale, (rootY + dy * mount.length) * scale, .0001f)
                    }
                    for (back in listOf(ArsenalGearMounts.BARREL_BACK, ArsenalGearMounts.RAIL_BACK)) {
                        assertTrue(frame.label, back > 0f && back < mount.length)
                        val cx = mount.muzzleX(aimX, aimY) - dx * back - rootX
                        val cy = mount.muzzleY(aimX, aimY) - dy * back - rootY
                        assertEquals(0f, cx * dy - cy * dx, .00001f)
                        val width = ArsenalGearMounts.barrelWidth(mount, back)
                        assertTrue(frame.label, width in minOf(mount.width, mount.tipWidth)..maxOf(mount.width, mount.tipWidth))
                    }
                }
            }
        }
    }

    @Test fun allBodyVariantsAreSymmetricAndIndependentOfRarity() {
        val seen = (1L..6L).map { id ->
            val base = ArsenalItem(id, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON, 3)
            val upgraded = base.copy(rarity = ArsenalRarity.MYTHIC, percent = ArsenalRarity.MYTHIC.rollRange.first)
            val visual = ArsenalBodyVisual.of(base)
            assertEquals(visual, ArsenalBodyVisual.of(upgraded))
            val vertices = visual.shape.vertices.toList().chunked(2)
            assertTrue(vertices.all { (x, y) ->
                abs(hypot(x, y) - 1f) < .00001f &&
                    vertices.any { (sx, sy) -> abs(sx - x) < .00001f && abs(sy + y) < .00001f }
            })
            visual
        }
        assertEquals(ArsenalBodyShape.entries.filter { it.legacy }.toSet(), seen.map { it.shape }.toSet())
        assertEquals(6, seen.map { it.color }.toSet().size)
        for (frame in TankEvolution.entries) for (shape in ArsenalBodyShape.entries) {
            val hull = ArsenalGearMounts.hull(frame, HullVisual.CIRCLE, shape)
            assertTrue(hypot(abs(hull.trackX) + hull.trackHalfLength, hull.trackY + hull.trackHalfWidth) <= ArsenalGearMounts.MAX_HULL_EXTENT)
            assertTrue(hull.engineX + .17f * hull.engineScale < 0f)
        }
    }

    @Test fun newBodyIdsSurviveRarityChangesAndOldItemsKeepTheirSixShapeCycle() {
        val legacy = ArsenalBodyShape.entries.filter { it.legacy }
        val fresh = ArsenalBodyShape.entries.filterNot { it.legacy }
        assertEquals(6, legacy.size)
        assertEquals((6..20).toList(), fresh.map { it.id })
        for (id in 1L..128L) {
            val item = ArsenalItem(id, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON, 3)
            assertEquals(legacy[((id - 1) % 6).toInt()], ArsenalBodyVisual.of(item).shape)
            for (shape in fresh) {
                val shown = item.copy(visualId = shape.id)
                val improved = shown.copy(rarity = ArsenalRarity.MYTHIC, percent = ArsenalRarity.MYTHIC.rollRange.first)
                assertEquals(shape, ArsenalBodyVisual.of(improved).shape)
                assertEquals(ArsenalBodyVisual.of(shown), ArsenalBodyVisual.of(improved))
            }
        }
        assertEquals(ArsenalBodyShape.entries.toSet(), (0L..1_024L).map { ArsenalBodyShape.forRoll(it) }.toSet())
    }

    @Test fun visualLabMountsRemainAttachedAcrossAllTankTypes() {
        for (shape in ArsenalBodyShape.entries.filterNot { it.legacy }) {
            for (frame in TankEvolution.entries) {
                val mounts = ArsenalGearMounts.hull(frame, HullVisual.CIRCLE, shape)
                val context = "${shape.title} on ${frame.label}"
                assertTrue(context, inside(shape, mounts.trackX, mounts.trackY - mounts.trackHalfWidth * .76f))
                assertTrue(context, inside(shape, mounts.engineX - .23f * mounts.engineScale, .218f * mounts.engineScale))
                assertTrue(context, inside(shape, mounts.engineX + .17f * mounts.engineScale, .218f * mounts.engineScale))
                assertTrue(context, inside(shape, mounts.ventX - .124f * mounts.ventScale, .318f * mounts.ventScale))
                assertTrue(context, inside(shape, mounts.ventX + .088f * mounts.ventScale, .318f * mounts.ventScale))
                assertTrue(context, inside(shape, -.20f * mounts.moduleScale, .487f * mounts.moduleScale))
                assertTrue(context, inside(shape, .055f * mounts.moduleScale, .487f * mounts.moduleScale))
            }
        }
    }

    private fun inside(shape: ArsenalBodyShape, x: Float, y: Float): Boolean {
        val points = shape.vertices
        var result = false
        var previous = points.size - 2
        for (index in points.indices step 2) {
            val y1 = points[previous + 1]
            val y2 = points[index + 1]
            if ((y1 > y) != (y2 > y)) {
                val edge = points[previous] + (points[index] - points[previous]) * ((y - y1) / (y2 - y1))
                if (x < edge) result = !result
            }
            previous = index
        }
        return result
    }

    @Test fun pairedHullMountsAndFortyFiveDegreePortraitsFitEveryFrame() {
        val aim = ArsenalGearMounts.PREVIEW_AIM
        for (frame in TankEvolution.entries) {
            for (shape in HullVisual.entries) {
                val hull = ArsenalGearMounts.hull(frame, shape)
                val corner = hypot(hull.trackHalfLength, hull.trackY + hull.trackHalfWidth)
                assertTrue(frame.label, corner <= ArsenalGearMounts.MAX_HULL_EXTENT)
                assertTrue(hull.trackHalfWidth in 0f..hull.trackY)
                assertTrue(hull.engineX < -0.28f)
            }
            val bounds = EvolutionPreviewGeometry.bounds(frame,
                aimX = aim, aimY = -aim, minimumHullExtent = ArsenalGearMounts.MAX_HULL_EXTENT)
            for ((width, height) in listOf(145f to 55f, 270f to 200f, 360f to 180f)) {
                val pose = bounds.fit(width, height)
                assertTrue(pose.radius > 0f)
                assertTrue(pose.x + bounds.left * pose.radius > 0f)
                assertTrue(pose.y + bounds.top * pose.radius > 0f)
                assertTrue(pose.x + bounds.right * pose.radius < width)
                assertTrue(pose.y + bounds.bottom * pose.radius < height)
            }
        }
    }
}
