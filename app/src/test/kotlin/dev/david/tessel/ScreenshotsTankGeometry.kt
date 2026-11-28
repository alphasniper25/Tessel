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
            val x=190f;val y=112f;val r=48f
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
            paint.color=Color.WHITE;paint.textSize=21f;c.drawText(f.label,335f,97f,paint)
            paint.color=facet;paint.textSize=15f;c.drawText(TankWeaponGeometry.pattern(f),335f,122f,paint)
            val name="%02d-%s.png".format(f.ordinal,f.name.lowercase())
            File(out,name).outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
            sc.drawBitmap(image,(f.ordinal%3)*600f,(f.ordinal/3)*220f,null)
            image.recycle()
        }
        File(out,"00-all-tanks-contact-sheet.png").outputStream().use{sheet.compress(Bitmap.CompressFormat.PNG,100,it)}
        sheet.recycle()
    }
}
