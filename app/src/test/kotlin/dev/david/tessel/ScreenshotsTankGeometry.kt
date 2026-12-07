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
    @Test fun build87BossTellsUseTheLiveSimulation(){
        val output=File(System.getProperty("shots.dir")?:"docs","tank-geometry").apply{mkdirs()}
        val stick=dev.david.tessel.platform.input.StickView()
        val renderer=dev.david.tessel.platform.game.Renderer(1f,dev.david.tessel.design.Palette.Dark)
        val idle=Array(dev.david.tessel.core.sim.MAX_PLAYERS){dev.david.tessel.core.sim.PlayerInput()}
        for(stage in 5..50 step 5){
            val w=dev.david.tessel.core.sim.World(87)
            w.invincible=true;w.skipTo(stage)
            repeat(180){w.step(idle)}
            val boss=w.boss
            check(boss>=0)
            if(stage!=50){w.enemies.battlePhase[boss]=3;w.enemies.phaseTicks[boss]=0;w.enemies.hp[boss]=w.enemies.maxHp[boss]*.25f}
            repeat(if(stage==20)96 else if(stage==10)63 else 30){w.step(idle)}
            val image=Bitmap.createBitmap(1120,504,Bitmap.Config.ARGB_8888)
            val camera=dev.david.tessel.platform.game.Viewport().apply{fit(image.width,image.height)}
            renderer.draw(Canvas(image),w,1f,camera,dev.david.tessel.platform.game.Shards(),stick,stick,0,true)
            File(output,"boss-87-stage-%02d.png".format(stage)).outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
            image.recycle()
        }
    }

    @Test fun build74MothershipFleet(){
        val w=dev.david.tessel.core.sim.World(74)
        w.spawning=false;w.devSetFrame(TankEvolution.MOTHERSHIP)
        val inputs=Array(dev.david.tessel.core.sim.MAX_PLAYERS){dev.david.tessel.core.sim.PlayerInput()}
        repeat(400){w.step(inputs)}
        val x=w.players.x[0];val y=w.players.y[0]
        for(i in 0..4){
            val theta=-1f+i*.50f
            val enemy=w.spawnEnemy(Bestiary.SLAB,x+kotlin.math.cos(theta)*290f,y+kotlin.math.sin(theta)*290f)
            w.enemies.hp[enemy]=10000f
        }
        repeat(31){w.step(inputs)}
        check(w.droneWing.count(0)==96)
        val image=Bitmap.createBitmap(1100,550,Bitmap.Config.ARGB_8888)
        val camera=dev.david.tessel.platform.game.Viewport().apply{preview(image.width,image.height,x+85f,y,1150f)}
        val stick=dev.david.tessel.platform.input.StickView()
        dev.david.tessel.platform.game.Renderer(1f,dev.david.tessel.design.Palette.Dark).draw(Canvas(image),w,1f,camera,
            dev.david.tessel.platform.game.Shards(),stick,stick,0,true)
        val out=File(System.getProperty("shots.dir")?:"docs","progression").apply{mkdirs()}
        File(out,"build74-mothership.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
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
            art.draw(c,350f,y,42f,0f,body,facet,1f,0f,false)
            art.draw(c,580f,y,42f,-.5f,body,facet,.5f,.75f,false)
            art.draw(c,820f,y,55f,.5f,body,facet,1f,1f,true)
        }
        File(out,"drone-art-and-effects.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
    @Test fun triangularDroneSilhouetteAndCombatScale(){
        val out=File(System.getProperty("shots.dir")?:"docs","tank-geometry").apply{mkdirs()}
        val art=dev.david.tessel.platform.game.DroneArt()
        val bg=Color.rgb(18,26,32)
        val frames=TankEvolution.entries.filter{it.drones}
        val blue=Color.rgb(109,171,178);val blueLight=Color.rgb(160,209,211)
        val orange=Color.rgb(204,133,91);val orangeLight=Color.rgb(249,194,139)
        val image=Bitmap.createBitmap(1024,frames.size*170,Bitmap.Config.ARGB_8888)
        val c=Canvas(image);c.drawColor(bg)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=21f}
        for((i,f) in frames.withIndex()){
            val y=85f+i*170f
            c.drawText(f.label,20f,y,paint)
            val check=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
            val cc=Canvas(check);cc.drawColor(bg)
            art.draw(cc,64f,64f,42f,0f,blue,blueLight,1f,0f,false)
            // Forward point and two rear shoulders have colored body pixels;
            // both empty spaces outside the triangle stay background.
            org.junit.Assert.assertNotEquals(f.label,bg,check.getPixel(94,64))
            org.junit.Assert.assertNotEquals(f.label,bg,check.getPixel(48,83))
            org.junit.Assert.assertNotEquals(f.label,bg,check.getPixel(48,45))
            org.junit.Assert.assertEquals(f.label,bg,check.getPixel(91,86))
            org.junit.Assert.assertEquals(f.label,bg,check.getPixel(91,42))
            c.drawBitmap(check,250f,y-64f,null)
            check.recycle()
            art.draw(c,450f,y,42f,-.75f,orange,orangeLight,.55f,.5f,false)
            for((j,r) in listOf(8f,12f,16f).withIndex()){
                art.draw(c,610f+j*130f,y-22f,r,0f,blue,blueLight,1f,0f,false)
                art.draw(c,610f+j*130f,y+22f,r,.9f,orange,orangeLight,.5f,.65f,false)
            }
        }
        File(out,"triangular-drones-combat-scale.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }

    @Test fun crowdedThreePlayerVolleyLeavesTheArenaReadable() {
        val w=dev.david.tessel.core.sim.World(83)
        w.reset(3,83,Difficulty.IMPOSSIBLE)
        w.skipTo(16)
        w.enemies.clear()
        val p=w.players
        val frames=listOf(TankEvolution.FAN,TankEvolution.TEMPEST,TankEvolution.ARTILLERY)
        val ownersX=floatArrayOf(800f,960f,1120f)
        val ownersY=floatArrayOf(370f,465f,400f)
        val trace=Workshop.items.indexOfFirst { it.slot==FinishSlot.DRONE }
        val flash=Workshop.items.indexOfFirst { it.slot==FinishSlot.MUZZLE }
        val worldRadius=Balance.PLAYER_RADIUS
        for ((seat,frame) in frames.withIndex()) {
            p.x[seat]=ownersX[seat]; p.y[seat]=ownersY[seat]
            p.prevX[seat]=p.x[seat]; p.prevY[seat]=p.y[seat]
            val heading=seat*2.15f-.35f
            p.aimX[seat]=kotlin.math.cos(heading); p.aimY[seat]=kotlin.math.sin(heading)
            p.evolution[seat]=frame
            p.levels[seat][Upgrades.CALIBER]=Upgrades.runCap(Upgrades.CALIBER)
            if(frame.heavyCannon) p.levels[seat][Upgrades.CANNON_PAYLOAD]=Upgrades.runCap(Upgrades.CANNON_PAYLOAD)
            p.finishes[seat][FinishSlot.DRONE.ordinal]=trace
        }
        val art=dev.david.tessel.platform.game.Renderer(1f,dev.david.tessel.design.Palette.Dark)
        val camera=dev.david.tessel.platform.game.Viewport().apply { follow(1200,555,1.6f,960f,432f) }
        val stick=dev.david.tessel.platform.input.StickView()
        val shards=dev.david.tessel.platform.game.Shards()
        val image=Bitmap.createBitmap(1200,555,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(image)
        fun capture()=IntArray(image.width*image.height).also {
            art.draw(canvas,w,1f,camera,shards,stick,stick,1)
            image.getPixels(it,0,image.width,0,0,image.width,image.height)
        }
        val idle=capture()
        for (seat in frames.indices) {
            val mounts=TankWeaponGeometry.projectileMounts(frames[seat],p.volley(seat),p.bulletRadius(seat))
            for (mount in mounts) art.muzzle(mount,w.tick,seat,flash)
        }
        val flashed=capture()
        val lit=idle.indices.filter { idle[it]!=flashed[it] }
        check(lit.isNotEmpty())
        check(lit.all { pixel -> frames.indices.any { seat ->
            val x=pixel%image.width-camera.screenX(p.x[seat])
            val y=pixel/image.width-camera.screenY(p.y[seat])
            x*x+y*y < 3.2f*3.2f*worldRadius*worldRadius*camera.scale*camera.scale
        } })
        for (seat in frames.indices) {
            val radius=p.bulletRadius(seat)
            val mounts=TankWeaponGeometry.projectileMounts(frames[seat],p.volley(seat),radius)
            for (shot in 0 until if(seat==1)64 else 36) {
                val mount=mounts[shot%mounts.size]
                val ax=p.aimX[seat]; val ay=p.aimY[seat]
                val ux=mount.directionX(ax,ay); val uy=mount.directionY(ax,ay)
                val flight=24f+shot/mounts.size*19f
                val x=p.x[seat]+mount.muzzleX(ax,ay)*worldRadius+ux*flight
                val y=p.y[seat]+mount.muzzleY(ax,ay)*worldRadius+uy*flight
                w.bullets.add(100+w.bullets.count,x,y,ux*700f,uy*700f,70,1f,radius,0,seat)
            }
        }
        check(w.bullets.count==136)
        val fired=capture()
        val coverage=fired.indices.count { fired[it]!=idle[it] }.toFloat()/fired.size
        check(coverage in .001f.. .08f) { "136 shots cover ${coverage*100}% of the arena" }
        val out=File(System.getProperty("shots.dir"),"tank-geometry/stage16-three-player-volley.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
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
                    val shot=TankWeaponGeometry.shotArtRadius(f,radius)*r/Balance.PLAYER_RADIUS
                    paint.color=Color.rgb(235,190,115)
                    c.drawCircle(x+r*m.tipX+m.dx*(shot+10f),y+r*m.tipY+m.dy*(shot+10f),shot,paint)
                }
            }
        }
        File(out,"caliber-and-secret-comparison.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)};image.recycle()
    }
}
