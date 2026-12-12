package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.*
import dev.david.tessel.design.Palette
import dev.david.tessel.platform.game.*
import dev.david.tessel.platform.store.EffectsQuality
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35])
class ScreenshotsWeaponEffectsPolish {
    private val palette = Palette.Dark
    private val art = ArsenalGearArt()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=palette.ink; textSize=15f }
    private val effectSlots = listOf(ArsenalSlot.IMPACT_EFFECT,ArsenalSlot.MUZZLE_EFFECT)
    private val equipped = ArsenalGearAppearance.of(ArsenalLoadout(effectSlots.map {
        ArsenalCatalog.generate(it.id+1L,801L,it,ArsenalRarity.MYTHIC)
    }))

    @Test fun allThirtyThreeNativePreviewsUseTheirOwnAttackEffects() {
        for(frame in TankEvolution.entries){
            val weapon=WeaponEffects.of(frame)
            val withEffects=draw(frame,equipped)
            val plain=draw(frame,ArsenalGearAppearance.EMPTY)
            assertEquals(frame.label,!weapon.bulletMotifs,plain.sameAs(withEffects))
            if(!weapon.mountedBarrel){
                val noFiction=Bitmap.createBitmap(220,180,Bitmap.Config.ARGB_8888)
                val untouched=Bitmap.createBitmap(220,180,Bitmap.Config.ARGB_8888)
                art.previewShot(Canvas(noFiction),equipped,frame,110f,90f,28f,1f,0f,.65f)
                assertTrue(frame.label,noFiction.sameAs(untouched))
                noFiction.recycle();untouched.recycle()
            }
            plain.recycle();withEffects.recycle()
        }
    }

    @Test fun nativeShinyStylesSleevesAndSawStatesAreProceduralAndBounded() {
        val sheet=Bitmap.createBitmap(960,640,Bitmap.Config.ARGB_8888)
        val c=Canvas(sheet).apply{drawColor(palette.ground)}
        val budget=ShinyBudget()
        val tank=TankArt()
        val frame=TankEvolution.FORTRESS
        for((i,style) in ArsenalShiny.entries.withIndex()){
            val x=80f+i*160
            val item=ArsenalCatalog.generate(i+1L,90L,ArsenalSlot.BODY,ArsenalRarity.MYTHIC)
                .copy(shiny=style)
            val gear=ArsenalGearAppearance.of(ArsenalLoadout(listOf(item)))
            c.drawText(style.title,i*160f+12f,28f,ink)
            tank.draw(c,x,92f,32f,1f,0f,CharacterDef.BALANCED,TankLook(),palette.ink,palette.coin,palette.ground,
                evolution=frame,hullHeading=0f,gear=gear,ramActivity=.85f)
            budget.reset(EffectsQuality.HIGH,true)
            art.drawShiny(c,gear,x,92f,56f,0f,9L,budget)
            art.drawIcon(c,item,x,188f,31f,shinyTime=16L,shinyBudget=budget)
        }
        for(variant in 0..6){
            val x=70f+variant*132
            val sleeve=ArsenalCatalog.generate(101L,9L,ArsenalSlot.BARREL,ArsenalRarity.MYTHIC)
                .copy(visualId=variant,shiny=null)
            val gear=ArsenalGearAppearance.of(ArsenalLoadout(listOf(sleeve)))
            c.drawText(ArsenalVisuals.forItem(sleeve)!!.title,x-57f,265f,ink)
            listOf(TankEvolution.TWIN,TankEvolution.PRISM).forEachIndexed{row, f->
                tank.draw(c,x,315f+row*90f,23f,.86f,-.5f,CharacterDef.BALANCED,TankLook(),
                    palette.ink,palette.coin,palette.ground,evolution=f,gear=gear)
            }
        }
        for(i in 0..3){
            val x=122f+i*240
            c.drawText(listOf("Blade off","Stalled","Recovering","Full speed")[i],x-45f,475f,ink)
            tank.draw(c,x,552f,29f,.95f,.3f,CharacterDef.BALANCED,TankLook(),
                palette.ink,palette.coin,palette.ground,evolution=frame,
                ramRunning=i!=0,ramActivity=listOf(0f,0f,.44f,1f)[i])
        }
        val equipment=ArsenalLoadout(ArsenalSlot.entries.map { slot ->
            ArsenalCatalog.generate(slot.id+1L,76L,slot,ArsenalRarity.MYTHIC).copy(shiny=ArsenalShiny.ELECTRIC)
        })
        val full=ArsenalGearAppearance.of(equipment)
        val stress=Bitmap.createBitmap(790,300,Bitmap.Config.ARGB_8888)
        val stressCanvas=Canvas(stress)
        for(quality in EffectsQuality.entries) for(enabled in listOf(false,true)){
            var observed=0
            for(tick in 0L..82L){
                budget.reset(quality,enabled)
                repeat(4){seat->art.drawShiny(stressCanvas,full,100f+seat*160f,150f,42f,0f,tick,budget)}
                observed=maxOf(observed,budget.emitted)
            }
            assertTrue(observed<=22)
            if(!enabled || quality==EffectsQuality.LOW)assertEquals(0,observed) else assertTrue(observed>0)
        }
        stress.recycle()
        val out=File(System.getProperty("shots.dir")?:"docs","weapon-effects-polish").apply{mkdirs()}
        File(out,"native-shiny-sleeves-saw.png").outputStream().use{
            check(sheet.compress(Bitmap.CompressFormat.PNG,100,it))
        }
        sheet.recycle()
    }

    private fun draw(frame:TankEvolution,gear:ArsenalGearAppearance): Bitmap =
        Bitmap.createBitmap(220,180,Bitmap.Config.ARGB_8888).also{image->
            TankCombatPreview(frame).draw(Canvas(image),gear,110f,90f,25f,1f,0f,palette.ink,palette.coin,725L)
        }
}
