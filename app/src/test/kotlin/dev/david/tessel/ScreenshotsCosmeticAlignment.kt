package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import dev.david.tessel.core.content.*
import dev.david.tessel.platform.game.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35])
class ScreenshotsCosmeticAlignment {
    private val slots = IntArray(FinishSlot.entries.size) { -1 }
    private val body = Color.rgb(118,207,138)
    private val facet = Color.rgb(146,229,169)
    private val ground = Color.rgb(18,23,26)

    @Test fun stripeAndTrimFollowTheHullThroughTurnsIndependentlyOfAim() {
        val image = Bitmap.createBitmap(160,160,Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        val tank = TankArt()
        val finish = FinishArt()
        val look = TankLook(body=1,skin=GarageCatalog.items.first { it.pattern==SkinVisual.STRIPE }.id)
        slots[FinishSlot.TRIM.ordinal] = 0
        for (degrees in listOf(0f,45f,90f,180f,270f)) {
            image.eraseColor(Color.TRANSPARENT)
            tank.draw(c,80f,80f,40f,0f,-1f,CharacterDef.BALANCED,look,body,facet,ground,hullHeading=degrees)
            finish.body(c,slots,80f,80f,40f,degrees)
            val a = Math.toRadians(degrees.toDouble())
            fun pixel(d: Int) = image.getPixel(Math.round(80+d*Math.cos(a)).toInt(), Math.round(80+d*Math.sin(a)).toInt())
            for (d in listOf(-18,0,18)) assertEquals("stripe at $degrees/$d",ground,pixel(d))
            for (d in listOf(-36,36)) assertTrue("trim at $degrees/$d",Color.red(pixel(d))>200)
        }
        for (index in Workshop.items.indices.filter { Workshop.items[it].slot==FinishSlot.CHARM }) {
            slots.fill(-1)
            slots[FinishSlot.CHARM.ordinal]=index
            image.eraseColor(0)
            finish.body(c,slots,80f,80f,40f,0f,75)
            val pixels=IntArray(160*160)
            image.getPixels(pixels,0,160,0,0,160,160)
            // Antenna and panel details can overlap. A single opaque patch reveals the tank.
            assertTrue("stealth fitting $index",pixels.maxOf { Color.alpha(it) } in 20..200)
        }

    }

    @Test fun everyFinishFitsWideSquareAndNarrowCards() {
        val portrait = WorkshopPortrait()
        for ((w,h) in listOf(180 to 70,100 to 100,68 to 145)) {
            val image = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val c = Canvas(image)
            val pixels = IntArray(w*h)
            for ((index,item) in Workshop.items.withIndex()) {
                slots.fill(-1)
                slots[item.slot.ordinal] = index
                val phases = when (item.slot) {
                    FinishSlot.MUZZLE -> listOf(0f,.10f)
                    FinishSlot.HIT,FinishSlot.BREAK -> listOf(.43f,.57f,.77f)
                    FinishSlot.DRONE,FinishSlot.TRAIL -> listOf(.06f,.42f,.98f)
                    else -> listOf(0f)
                }
                for (phase in phases) {
                    image.eraseColor(Color.TRANSPARENT)
                    portrait.draw(c,w.toFloat(),h.toFloat(),CharacterDef.BALANCED,TankLook(body=28),slots,body,facet,ground,phase)
                    image.getPixels(pixels,0,w,0,0,w,h)
                    assertTrue("missing ${item.id}",pixels.any { Color.alpha(it)>80 })
                    for (i in 0 until w) assertTrue("vertical clip ${item.id}",pixels[i]==0 && pixels[(h-1)*w+i]==0)
                    for (i in 0 until h) assertTrue("horizontal clip ${item.id}",pixels[i*w]==0 && pixels[i*w+w-1]==0)
                }
            }
        }
    }

    @Test fun projectileTrailDropsOutAtIdleAndHitsReadAtCombatScale() {
        val art = FinishArt()
        val image = Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        val pixels = IntArray(10000)
        fun painted(): IntArray {
            image.getPixels(pixels,0,100,0,0,100,100)
            return pixels.indices.filter { Color.alpha(pixels[it])>20 }.toIntArray()
        }
        val trace = Workshop.items.indexOfFirst { it.slot==FinishSlot.DRONE }
        art.shotTrail(c,trace,50f,50f,0f,-1f,3f)
        assertTrue(painted().let { it.isNotEmpty() && it.all { p -> p%100 in 47..52 && p/100 >= 48 } && it.any { p -> p/100>54 } && it.all { p -> p/100<62 } })
        for (index in Workshop.items.indices.filter { Workshop.items[it].slot==FinishSlot.HIT } + FinishArt.STANDARD_HIT) {
            val pool=CosmeticBursts()
            pool.add(index,50f,50f,10)
            image.eraseColor(0)
            pool.draw(c,art,Viewport(),12)
            val hit=painted()
            assertTrue("impact $index",hit.size>12 && hit.maxOf { it%100 }-hit.minOf { it%100 }>=9)
            image.eraseColor(0)
            pool.draw(c,art,Viewport(),29)
            assertTrue(painted().isEmpty())
        }
        val portrait=WorkshopPortrait()
        val sheet=Bitmap.createBitmap(900,200,Bitmap.Config.ARGB_8888)
        val out=Canvas(sheet)
        out.drawColor(ground)
        slots[FinishSlot.TRIM.ordinal]=2
        slots[FinishSlot.MUZZLE.ordinal]=Workshop.items.indexOfFirst { it.id==226 }
        slots[FinishSlot.HIT.ordinal]=Workshop.items.indexOfFirst { it.id==252 }
        slots[FinishSlot.DRONE.ordinal]=trace
        val look=TankLook(body=28,skin=GarageCatalog.items.first { it.pattern==SkinVisual.STRIPE }.id)
        val idle=Bitmap.createBitmap(225,200,Bitmap.Config.ARGB_8888)
        val idleWithoutTrail=Bitmap.createBitmap(225,200,Bitmap.Config.ARGB_8888)
        portrait.draw(Canvas(idle),225f,200f,CharacterDef.BALANCED,look,slots,body,facet,ground,.9f)
        val plain=slots.copyOf().apply { set(FinishSlot.DRONE.ordinal,-1) }
        portrait.draw(Canvas(idleWithoutTrail),225f,200f,CharacterDef.BALANCED,look,plain,body,facet,ground,.9f)
        assertTrue("no detached mark at idle",idle.sameAs(idleWithoutTrail))
        for ((i,t) in listOf(.03f,.34f,.57f,.9f).withIndex()){
            out.save()
            out.translate(i*225f,0f)
            portrait.draw(out,225f,200f,CharacterDef.BALANCED,look,slots,body,facet,ground,t)
            out.restore()
        }
        val file=File(System.getProperty("shots.dir"),"tank-geometry/cosmetic-cycle.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG,100,it) }
    }
}
