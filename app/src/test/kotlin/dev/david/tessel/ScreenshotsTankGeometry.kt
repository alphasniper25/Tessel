package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import dev.david.tessel.core.content.*
import dev.david.tessel.platform.game.TankArt
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35])
class ScreenshotsTankGeometry {
    @Test fun nativeRendererGallery(){
        val out=File(System.getProperty("shots.dir")?:"docs","tank-geometry").apply{mkdirs()}
        val art=TankArt()
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        val bg=Color.rgb(18,26,32);val body=Color.rgb(109,171,178);val facet=Color.rgb(160,209,211)
        val sheet=Bitmap.createBitmap(1800,2420,Bitmap.Config.ARGB_8888)
        val sc=Canvas(sheet);sc.drawColor(bg)
        for(f in TankEvolution.entries){
            val image=Bitmap.createBitmap(600,220,Bitmap.Config.ARGB_8888)
            val c=Canvas(image);c.drawColor(bg)
            val x=155f;val y=112f;val r=32f
            // Actual game muzzle axes are drawn from the shared geometry,
            // not inferred or artist-added. Rammer and drone frames emit none.
            paint.color=Color.rgb(72,144,133);paint.strokeWidth=2f
            for(m in TankWeaponGeometry.projectileMounts(f)){
                val tx=x+r*m.tipX;val ty=y+r*m.tipY
                c.drawLine(tx,ty,tx+m.dx*68f,ty+m.dy*68f,paint)
                paint.style=Paint.Style.FILL
                c.drawCircle(tx+m.dx*40f,ty+m.dy*40f,3.8f,paint)
            }
            art.draw(c,x,y,r,1f,0f,CharacterDef.BALANCED,TankLook(),body,facet,bg,evolution=f)
            paint.color=Color.WHITE;paint.textSize=21f;c.drawText(f.label,380f,97f,paint)
            paint.color=facet;paint.textSize=15f;c.drawText(TankWeaponGeometry.pattern(f),380f,122f,paint)
            val name="%02d-%s.png".format(f.ordinal,f.name.lowercase())
            File(out,name).outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
            sc.drawBitmap(image,(f.ordinal%3)*600f,(f.ordinal/3)*220f,null)
            image.recycle()
        }
        File(out,"00-all-tanks-contact-sheet.png").outputStream().use{sheet.compress(Bitmap.CompressFormat.PNG,100,it)}
        sheet.recycle()
    }

    @Test fun uprightEvolutionPortraitGallery(){
        val out=File(System.getProperty("shots.dir")?:"docs","tank-geometry").apply{mkdirs()}
        val art=TankArt()
        val bg=Color.rgb(31,35,40);val body=Color.rgb(211,214,216);val facet=Color.rgb(242,244,245)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=18f}
        val sheet=Bitmap.createBitmap(1500,1980,Bitmap.Config.ARGB_8888)
        val c=Canvas(sheet);c.drawColor(bg)
        for(f in TankEvolution.entries){
            val x=(f.ordinal%5)*300f;val y=(f.ordinal/5)*270f
            c.save()
            c.translate(x,y)
            val bounds=EvolutionPreviewGeometry.bounds(f)
            val pose=bounds.fit(280f,210f)
            c.translate(10f,8f)
            art.draw(c,pose.x,pose.y,pose.radius,pose.aimX,pose.aimY,
                CharacterDef.BALANCED,TankLook(),body,facet,bg,evolution=f)
            c.drawText(f.label,8f,238f,paint)
            c.restore()
        }
        File(out,"evolution-upright-all-33.png").outputStream().use{sheet.compress(Bitmap.CompressFormat.PNG,100,it)}
        sheet.recycle()
    }
    @Test fun nativeDroneArtGallery(){
        val out=File(System.getProperty("shots.dir")?:"docs","tank-geometry").apply{mkdirs()}
        val art=dev.david.tessel.platform.game.DroneArt()
        val bg=Color.rgb(18,26,32);val body=Color.rgb(109,171,178);val facet=Color.rgb(160,209,211)
        val frames=TankEvolution.entries.filter{it.drones}
        val image=Bitmap.createBitmap(1000,frames.size*180,Bitmap.Config.ARGB_8888)
        val c=Canvas(image);c.drawColor(bg)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{textSize=23f;color=Color.WHITE}
        for((i,f) in frames.withIndex()){
            val y=90f+i*180f
            c.drawText(f.label,20f,y,paint)
            art.draw(c,350f,y,42f,0f,f,body,facet,bg,1f,0f)
            art.draw(c,580f,y,42f,-.5f,f,body,facet,bg,.5f,.75f)
            art.draw(c,820f,y,55f,.5f,f,body,facet,bg,1f,1f)
        }
        File(out,"drone-art-and-effects.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
    @Test fun caliberComparison(){
        val out=File(System.getProperty("shots.dir")?:"docs","tank-geometry").apply{mkdirs()}
        val art=TankArt();val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        val bg=Color.rgb(18,26,32);val body=Color.rgb(109,171,178);val facet=Color.rgb(160,209,211)
        val frames=listOf(TankEvolution.TWIN,TankEvolution.TRIPLET,TankEvolution.FOCUS,TankEvolution.GATLING,TankEvolution.DESTROYER,TankEvolution.ARTILLERY,TankEvolution.ANNIHILATOR,TankEvolution.PRISM,TankEvolution.DREADNOUGHT,TankEvolution.TEMPEST)
        val image=Bitmap.createBitmap(1500,frames.size*360,Bitmap.Config.ARGB_8888);val c=Canvas(image);c.drawColor(bg)
        for((i,f) in frames.withIndex()){
            val p=dev.david.tessel.core.sim.PlayerState().apply{reset(1);evolution[0]=f}
            val start=p.bulletRadius(0);p.levels[0][Upgrades.CALIBER]=Upgrades.runCap(Upgrades.CALIBER)
            if(f.heavyCannon)p.levels[0][Upgrades.CANNON_PAYLOAD]=Upgrades.runCap(Upgrades.CANNON_PAYLOAD)
            val end=p.bulletRadius(0)
            val y=i*360f+180f
            paint.color=Color.WHITE;paint.textSize=22f;c.drawText(f.label,25f,y-22f,paint)
            paint.color=facet;paint.textSize=16f;c.drawText(TankWeaponGeometry.pattern(f),25f,y+4f,paint)
            for((j,radius) in listOf(start,end).withIndex()){
                val x=410f+680f*j;val r=32f
                art.draw(c,x,y,r,1f,0f,CharacterDef.BALANCED,TankLook(),body,facet,bg,evolution=f,projectileRadius=radius)
                paint.color=facet;paint.textSize=17f;c.drawText(if(j==0)"BASE CALIBER" else "MAX CALIBER",x-55f,y-157f,paint)
                if(!f.drones&&!f.melee)for(m in TankWeaponGeometry.projectileMounts(f,projectileRadius=radius)){
                    paint.color=Color.rgb(235,190,115);c.drawCircle(x+r*m.tipX+m.dx*(radius*r/Balance.PLAYER_RADIUS+10f),y+r*m.tipY+m.dy*(radius*r/Balance.PLAYER_RADIUS+10f),radius*r/Balance.PLAYER_RADIUS,paint)
                }
            }
        }
        File(out,"caliber-and-secret-comparison.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)};image.recycle()
    }
}
