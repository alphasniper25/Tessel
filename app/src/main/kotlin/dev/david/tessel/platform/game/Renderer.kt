package dev.david.tessel.platform.game

import android.graphics.Bitmap
import android.graphics.BitmapShader
import dev.david.tessel.core.content.FinishSlot
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.content.WeaponEffects
import dev.david.tessel.core.content.TechniqueKind
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.droneSpec
import dev.david.tessel.core.content.CoreRules
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.RamWeapon
import dev.david.tessel.core.sim.EncounterDirector as Tell
import dev.david.tessel.core.balance.GameBalance.Enemies.Encounters as Rules
import dev.david.tessel.core.sim.CoreFight
import dev.david.tessel.core.sim.ARENA_H
import dev.david.tessel.core.sim.ARENA_W
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Elite
import dev.david.tessel.core.content.Move
import dev.david.tessel.core.content.Shape
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.net.Snapshot
import dev.david.tessel.core.sim.World
import dev.david.tessel.design.Palette
import dev.david.tessel.design.WHITE
import dev.david.tessel.design.mix
import dev.david.tessel.platform.input.StickView
import dev.david.tessel.platform.store.EffectsQuality
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class Renderer(private val density: Float, palette: Palette) {
    var reducedFinishes=false
    var effectsQuality=EffectsQuality.MEDIUM
    var cosmeticParticles=true
    private val finishArt=FinishArt()
    private val gearArt = ArsenalGearArt()
    private val shinyBudget = ShinyBudget()
    private val wakes=Array(dev.david.tessel.core.sim.MAX_PLAYERS){AfterburnTrail()}
    private val finishBursts=Array(dev.david.tessel.core.sim.MAX_PLAYERS){CosmeticBursts()}
    private val seatMotion = Array(dev.david.tessel.core.sim.MAX_PLAYERS) { TankMotion() }
    private val lastHealth=IntArray(seatMotion.size){-1}
    private val lastShield=IntArray(seatMotion.size){-1}
    private val lastBladeTick=IntArray(seatMotion.size){-1}
    private val lastBladeX=FloatArray(seatMotion.size)
    private val lastBladeY=FloatArray(seatMotion.size)
    private val bladeSpeed=FloatArray(seatMotion.size)
    private var motionWorld: World? = null
    private var motionStage = -1
    private var motionTick = -1

    internal fun noteLaunch(owner: Int, tick: Int, x: Float, y: Float) {
        seatMotion[owner].launch(tick, x, y)
    }

    internal fun motionFor(seat: Int): TankMotion = seatMotion[seat]

    fun muzzle(m:dev.david.tessel.core.content.BarrelMount,tick:Int,owner:Int,equipped:Int, frame:TankEvolution=TankEvolution.BASIC){
        if (!WeaponEffects.of(frame).mountedBarrel) return
        val bullet = WeaponEffects.of(frame).bulletMotifs
        val gear = renderedGear[owner].muzzle
        val selected = when {
            reducedFinishes || !bullet -> FinishArt.STANDARD_FLASH
            gear >= 0 -> gear
            equipped >= 0 -> equipped
            else -> FinishArt.STANDARD_FLASH
        }
        val tint = if (bullet && !reducedFinishes && gear >= 0) renderedGear[owner].swatch(ArsenalSlot.MUZZLE_EFFECT)?.color ?: 0 else 0
        finishBursts[owner].barrel(selected, m, tick, tint)
    }
    fun cosmeticEvent(slot:dev.david.tessel.core.content.FinishSlot,x:Float,y:Float,tick:Int,owner:Int,equipped:Int,
        heading:Float=0f, frame:TankEvolution=TankEvolution.BASIC, projectile:Boolean=true){
        val weapon = WeaponEffects.of(frame)
        if (slot == FinishSlot.HIT && (!projectile || !weapon.bulletMotifs)) {
            val contact=when {
                weapon == WeaponEffects.BEAM && projectile -> FinishArt.BEAM_CONTACT
                weapon == WeaponEffects.DRONE -> FinishArt.DRONE_PULSE
                else -> FinishArt.MELEE_CONTACT
            }
            finishBursts[owner].add(contact,x,y,tick,heading,palette.ink)
            return
        }
        if (slot == FinishSlot.DRONE && weapon == WeaponEffects.DRONE) {
            finishBursts[owner].add(FinishArt.DRONE_PULSE,x,y,tick,heading,finishArt.trailColor(equipped,palette.ink))
            return
        }
        if (slot == FinishSlot.MUZZLE && !weapon.mountedBarrel) return
        if(reducedFinishes && slot!=FinishSlot.HIT)return
        val gear = renderedGear[owner]
        val useGear = !reducedFinishes && slot == FinishSlot.HIT && gear.impact >= 0
        val index = when {
            reducedFinishes -> FinishArt.STANDARD_HIT
            useGear -> gear.impact
            equipped >= 0 -> equipped
            slot == FinishSlot.HIT -> FinishArt.STANDARD_HIT
            slot == FinishSlot.MUZZLE -> FinishArt.STANDARD_FLASH
            else -> return
        }
        val tint = if (useGear) gear.swatch(ArsenalSlot.IMPACT_EFFECT)?.color ?: 0 else 0
        finishBursts[owner].add(index,x,y,tick,heading,tint)
    }
    internal fun incomingContact(owner:Int,x:Float,y:Float,tick:Int) {
        finishBursts[owner].add(FinishArt.INCOMING_CONTACT,x,y,tick,tint=palette.danger)
    }
    var showStats = false
    var gridStep=72f
    var zoom = 1.60f
    private val tankArt = TankArt()
    private val renderedLoadout = Array(seatMotion.size) { ArsenalLoadout.EMPTY }
    private val renderedGear = Array(seatMotion.size) { ArsenalGearAppearance.EMPTY }
    var names: List<String> = emptyList()
    private val teamColors = intArrayOf(0xFF49D5E7.toInt(),0xFFE9B650.toInt(),0xFFB7A0F5.toInt(),0xFF80D28A.toInt(),0xFFF19BC9.toInt(),0xFF91ADFF.toInt(),0xFFE8E8E8.toInt(),0xFFF49570.toInt())
    private val hpText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 10f * density; typeface = Typeface.DEFAULT_BOLD }
    private val hpBuf = TextBuf()
    var stickRadius = 56f * density

    var palette: Palette = palette
        set(value) {
            field = value
            recolor()
        }

    // Two tones per body: the lit facet and the rest. Worked out once per palette.
    private var playerBody = 0
    private var playerFacet = 0
    private val enemyBody = IntArray(Bestiary.size)
    private val enemyFacet = IntArray(Bestiary.size)
    private var coinFacet = 0

    fun bodyOf(type: Int) = enemyBody[type]
    fun facetOf(type: Int) = enemyFacet[type]

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val statsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
        textSize = 11f * density
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "tnum"
    }
    private val readout = TextBuf()
    private val oval = RectF()

    /** Pointy-top hexagon and its two upper-left wedges, the partner's body and lit facet. */
    private val hexagon = Path()
    private val hexagonFacet = Path()

    init {
        recolor()
        for (k in 0 until 6) {
            val a = (k * 60 - 90) * PI / 180
            val vx = (cos(a) * PATH_UNIT).toFloat()
            val vy = (sin(a) * PATH_UNIT).toFloat()
            if (k == 0) hexagon.moveTo(vx, vy) else hexagon.lineTo(vx, vy)
        }
        hexagon.close()
        // Vertices at 150, 210 and 270 degrees bound the upper-left part.
        hexagonFacet.moveTo(0f, 0f)
        for (deg in intArrayOf(150, 210, 270)) {
            val a = deg * PI / 180
            hexagonFacet.lineTo((cos(a) * PATH_UNIT).toFloat(), (sin(a) * PATH_UNIT).toFloat())
        }
        hexagonFacet.close()
    }

    internal fun bindArsenal(w: World) {
        if (motionWorld !== w || motionStage != w.stage || w.tick < motionTick) {
            for (motion in seatMotion) motion.clear()
            lastHealth.fill(-1);lastShield.fill(-1);lastBladeTick.fill(-1);bladeSpeed.fill(0f)
            motionWorld = w
            motionStage = w.stage
        }
        motionTick = w.tick
        for (seat in renderedLoadout.indices) {
            val activeLoadout = if (seat < w.playerCount && !w.duel.on) w.players.arsenalLoadouts[seat] else ArsenalLoadout.EMPTY
            if (renderedLoadout[seat] !== activeLoadout) {
                finishBursts[seat].clear()
                renderedLoadout[seat] = activeLoadout
                renderedGear[seat] = ArsenalGearAppearance.of(activeLoadout)
            }
        }
    }

    /** [me] is the player this phone controls; everyone else is drawn as a teammate. */
    fun draw(
        canvas: Canvas, w: World, blend: Float, view: Viewport, shards: Shards, move: StickView,
        aim: StickView, me: Int, preview: Boolean = false,
        frameTimeNanos: Long = TankMotion.timeAtTick(w.tick, blend), localAiming: Boolean = aim.held,
        weaponSnapshot: Snapshot? = null,
    ) {
        bindArsenal(w)
        shinyBudget.reset(effectsQuality,cosmeticParticles)
        // Only shows on screens that are not 20:9; marks where the arena stops.
        canvas.drawColor(palette.surface)
        fill.color = palette.ground
        canvas.drawRect(view.left, view.top, view.right, view.bottom, fill)
        drawFloor(canvas, view)
        val players = w.players
        for(seat in 0 until w.playerCount){
            val health=players.hp[seat]
            val shield=players.shieldCooldown[seat]
            if (!preview && w.phase==dev.david.tessel.core.sim.Phase.FIGHT && health>0) {
                if(lastHealth[seat]>0 && health>lastHealth[seat])
                    finishBursts[seat].add(FinishArt.HEAL_PULSE,players.x[seat],players.y[seat]-Balance.PLAYER_RADIUS,w.tick,tint=palette.ink)
                if(lastShield[seat]>0 && shield==0)
                    finishBursts[seat].add(FinishArt.SHIELD_PULSE,players.x[seat],players.y[seat],w.tick,tint=palette.coin)
            }
            lastHealth[seat]=health
            lastShield[seat]=shield
            val motion = seatMotion[seat]
            if (players.present[seat] && players.alive(seat)) {
                val independentRam = players.evolution[seat].melee
                motion.update(frameTimeNanos, w.tick, lerp(players.prevX[seat], players.x[seat], blend),
                    lerp(players.prevY[seat], players.y[seat], blend),
                    if (independentRam) 0f else players.aimX[seat],
                    if (independentRam) 0f else players.aimY[seat],
                    aiming = seat == me && localAiming && !independentRam)
            } else {
                motion.clear()
            }
            val showTrail = !preview && !reducedFinishes && w.players.present[seat] && w.players.hp[seat] > 0
            val gear = if (showTrail) renderedGear[seat] else ArsenalGearAppearance.EMPTY
            val item=if(showTrail)w.players.finishes[seat][3].takeIf{it>=0} ?:
                (if(dev.david.tessel.core.content.GarageCatalog.hull(w.players.appearance[seat],w.players.character[seat])==dev.david.tessel.core.content.HullVisual.HOVER)-1 else FinishArt.STANDARD_TREAD) else -1
            val wake = if (gear.track >= 0) gear.track else item
            val sample = if (wake == -1 && gear.exhaust != null) FinishArt.STANDARD_TREAD else wake
            val lateral = if (gear.track >= 0) {
                val shape = dev.david.tessel.core.content.GarageCatalog.hull(players.appearance[seat], players.character[seat])
                ArsenalGearMounts.hull(players.evolution[seat], shape, gear.body?.shape).trackY
            } else .69f
            val tint = gear.swatch(ArsenalSlot.TRACK_EFFECT)?.color ?: 0
            val wakeVariant = gear.visual(ArsenalSlot.TRACK_EFFECT)
            val exhaustVariant = gear.visual(ArsenalSlot.EXHAUST_EFFECT)
            wakes[seat].sample(sample, w.stage, w.tick, players.x[seat], players.y[seat], motion.hullHeading)
            if (sample != -1) wakes[seat].visible(w.tick) { wx, wy, heading, opacity ->
                val x = view.screenX(wx)
                val y = view.screenY(wy)
                val r = Balance.PLAYER_RADIUS * view.scale
                if (wake != -1) finishArt.mark(canvas, wake, x, y, r, heading, opacity,
                    lateral = lateral, tint = tint, arsenalVariant = wakeVariant)
                gear.exhaust?.let { gearArt.exhaust(canvas, it, x, y, r, heading, opacity, exhaustVariant) }
            }
        }

        drawEncounterField(canvas,w,view)
        drawStrike(canvas, w, view)
        drawCoreTrail(canvas,w,view)
        drawCoins(canvas, w, blend, view, (weaponSnapshot?.xpLevel?.get(me) ?: 0) > 0 || w.xpFor(me) != null)
        drawLines(canvas, w, blend, view)
        drawBubbles(canvas, w, blend, view)
        drawEnemies(canvas, w, blend, view)
        shards.draw(canvas, view, fill)
        drawBullets(canvas, w, blend, view)
        drawHostile(canvas, w, blend, view)
        drawDroneWing(canvas,w,blend,view)
        for (p in 0 until w.playerCount) {
            if (!w.players.present[p]) continue
            when {
                !w.players.alive(p) -> drawDowned(canvas, w, p, blend, view)
                else -> drawPlayer(canvas, w, p, blend, view, local = p == me, weaponSnapshot = weaponSnapshot)
            }
        }
        if(!preview)for(seat in 0 until w.playerCount){
            val p=w.players
            val motion = seatMotion[seat]
            finishBursts[seat].draw(canvas,finishArt,view,w.tick,lerp(p.prevX[seat],p.x[seat],blend),
                lerp(p.prevY[seat],p.y[seat],blend),motion.weaponX,motion.weaponY)
        }
        for (p in 0 until w.playerCount) if (w.players.present[p]) drawHealth(canvas, w, p, blend, view, p == me)
        drawTeammateMarkers(canvas,w,view,me)
        if(!preview) { drawStick(canvas,move);drawStick(canvas,aim) }

        if (showStats) {
            statsPaint.color = palette.ink3
            canvas.drawText(readout.chars, 0, readout.length, canvas.width / 2f, canvas.height - 10f * density, statsPaint)
        }
    }

    private val floorPaint = Paint()
    private fun visible(canvas: Canvas, x: Float, y: Float, margin: Float): Boolean =
        x + margin >= 0f && x - margin <= canvas.width && y + margin >= 0f && y - margin <= canvas.height

    /** World-anchored, low-contrast grid; only visible lines are drawn. */
    private fun drawFloor(canvas: Canvas, view: Viewport) {
        if (view.scale <= 0f) return
        val step = gridStep
        val x0 = maxOf(0f, view.left)
        val y0 = maxOf(0f, view.top)
        val x1 = minOf(canvas.width.toFloat(), view.right)
        val y1 = minOf(canvas.height.toFloat(), view.bottom)
        if (x1 <= x0 || y1 <= y0) return
        floorPaint.color = palette.ink
        floorPaint.strokeWidth = 1f
        var gx = kotlin.math.ceil((x0 - view.left) / view.scale / step).toInt()
        while (gx * step <= ARENA_W) {
            val x = view.screenX(gx * step)
            if (x > x1) break
            floorPaint.alpha = if (gx % 4 == 0) 30 else 14
            canvas.drawLine(x, y0, x, y1, floorPaint)
            gx++
        }
        var gy = kotlin.math.ceil((y0 - view.top) / view.scale / step).toInt()
        while (gy * step <= ARENA_H) {
            val y = view.screenY(gy * step)
            if (y > y1) break
            floorPaint.alpha = if (gy % 4 == 0) 30 else 14
            canvas.drawLine(x0, y, x1, y, floorPaint)
            gy++
        }

        // Draw the real arena boundary, even when only one edge of the arena is visible.
        floorPaint.color = palette.ink
        floorPaint.alpha = 92
        floorPaint.strokeWidth = maxOf(1f, 1.5f * density)
        canvas.drawLine(view.left, y0, view.left, y1, floorPaint)
        canvas.drawLine(view.right, y0, view.right, y1, floorPaint)
        canvas.drawLine(x0, view.top, x1, view.top, floorPaint)
        canvas.drawLine(x0, view.bottom, x1, view.bottom, floorPaint)
        floorPaint.alpha = 255
    }

    fun setStats(stats: FrameStats, enemies: Int, bullets: Int) {
        readout.clear()
            .put(Math.round(stats.fps)).put(" fps  ").putTenths(stats.frameMs)
            .put(" ms  worst ").putTenths(stats.worstMs)
            .put("  sim ").putTenths(stats.simMs)
            .put("  draw ").putTenths(stats.drawMs)
            .put("  enemies ").put(enemies)
            .put("  bullets ").put(bullets)
    }

    // The Core's grid: red stripes warn, a solid flash lands.
    private val stripes = Paint()
    private var stripeColor = 0

    private fun stripeShader(color: Int): Paint {
        if (stripeColor != color) {
            stripeColor = color
            val size = 16
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = color
            p.alpha = 70
            c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
            p.alpha = 255
            p.style = Paint.Style.STROKE
            p.strokeWidth = size / 4f
            for (k in -1..2) c.drawLine(k * size / 2f - 2f, size + 2f, k * size / 2f + size + 2f, -2f, p)
            stripes.shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
        return stripes
    }

    private fun drawCoreTrail(canvas:Canvas,w:World,view:Viewport){
        val h=w.core.hazards
        val radius=dev.david.tessel.core.sim.CoreHazards.RADIUS*view.scale
        fill.color=palette.danger;fill.alpha=95
        for(k in 0 until h.count){canvas.drawCircle(view.screenX(h.x[k]),view.screenY(h.y[k]),radius,fill)}
        fill.alpha=255
        line.color=palette.danger;line.strokeCap=Paint.Cap.ROUND;line.strokeWidth=radius*.35f;line.alpha=230
        for(k in 1 until h.count)canvas.drawLine(view.screenX(h.x[k-1]),view.screenY(h.y[k-1]),view.screenX(h.x[k]),view.screenY(h.y[k]),line)
        line.alpha=255;line.strokeCap=Paint.Cap.BUTT
        if(h.warning>0){line.color=palette.danger;line.strokeWidth=2f*density;line.alpha=180;canvas.drawCircle(view.screenX(h.headX),view.screenY(h.headY),30f*view.scale,line);line.alpha=255}
    }

    private fun drawStrike(canvas: Canvas, w: World, view: Viewport) {
        val core = w.core
        if (core.strike == CoreFight.STRIKE_NONE) return
        val cell = CoreRules.CELL
        val warn = core.strike == CoreFight.STRIKE_WARN
        val paint = if (warn) stripeShader(palette.danger) else fill
        if (warn) {
            // Pulses faster as the moment comes.
            paint.alpha = (110 + 145 * core.warnShare).toInt().coerceIn(0, 255)
        } else {
            paint.color = palette.danger
            paint.alpha = (255 * core.warnShare).toInt().coerceIn(40, 255)
        }
        val cols = (ARENA_W / cell).toInt() + 1
        val rows = (ARENA_H / cell).toInt() + 1
        for (r in 0 until rows) {
            // Only every other square is lit, so start on the right one and skip the rest.
            var c = (core.strikeParity - r) and 1
            while (c < cols) {
                val x0 = view.screenX(c * cell)
                val y0 = view.screenY(r * cell)
                val x1 = view.screenX(minOf((c + 1) * cell, ARENA_W))
                val y1 = view.screenY(minOf((r + 1) * cell, ARENA_H))
                canvas.drawRect(x0, y0, x1, y1, paint)
                c += 2
            }
        }
        if (warn) paint.alpha = 255
        fill.alpha = 255
    }

    private val chain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(0.1f, 14f), 0f)
    }

    /** Eight bubbles round the Core in its second form, and a chain to each boss it has borrowed. */
    private fun drawBubbles(canvas: Canvas, w: World, blend: Float, view: Viewport) {
        val core = w.core
        if (core.form < 2) return
        val e = w.enemies
        var cx = ARENA_W / 2f
        var cy = ARENA_H / 2f
        for (i in 0 until e.count) {
            if (e.type[i] == Bestiary.CORE) {
                cx = lerp(e.prevX[i], e.x[i], blend)
                cy = lerp(e.prevY[i], e.y[i], blend)
            }
        }
        val sx = view.screenX(cx)
        val sy = view.screenY(cy)
        chain.color = palette.ink3
        chain.strokeWidth = 3.2f * density
        for (i in 0 until e.count) {
            if (e.elite[i] != Elite.TETHERED) continue
            canvas.drawLine(sx, sy, view.screenX(lerp(e.prevX[i], e.x[i], blend)), view.screenY(lerp(e.prevY[i], e.y[i], blend)), chain)
        }
        line.strokeCap = Paint.Cap.BUTT
        line.color = palette.ink3
        line.strokeWidth = 1.5f * density
        for (k in 0 until CoreFight.SLOTS) {
            canvas.drawCircle(view.screenX(core.slotX(k)), view.screenY(core.slotY(k)), CoreRules.BUBBLE_RADIUS * view.scale, line)
        }
    }

    private fun drawCoins(canvas: Canvas, w: World, blend: Float, view: Viewport, xp: Boolean) {
        val c = w.coins
        val r = Balance.COIN_RADIUS * view.scale
        val color = if (xp) RUN_XP_BLUE else palette.coin
        val facet = if (xp) mix(color, WHITE, .4f) else coinFacet
        for (i in 0 until c.count) {
            val x = view.screenX(lerp(c.prevX[i], c.x[i], blend))
            val y = view.screenY(lerp(c.prevY[i], c.y[i], blend))
            if (!visible(canvas,x,y,r+2f)) continue
            fill.color = color
            canvas.drawCircle(x, y, r, fill)
            fill.color = facet
            oval.set(x - r, y - r, x + r, y + r)
            canvas.drawArc(oval, ROUND_SPLITS[0], ROUND_SPLITS[1] - ROUND_SPLITS[0], true, fill)
        }
    }

    private fun drawEncounterField(canvas:Canvas,w:World,view:Viewport) {
        val field=w.encounters.field
        for(k in 0 until field.count){
            val x1=view.screenX(field.ax[k]);val x2=view.screenX(field.bx[k])
            val y1=view.screenY(field.ay[k]);val y2=view.screenY(field.by[k])
            line.color=if(field.harmful) palette.danger else palette.ink
            line.alpha=if(field.armed) 170 else 75
            line.strokeWidth=if(field.armed)8f*view.scale else density
            canvas.drawLine(x1,y1,x2,y2,line)
            val cap=5f*view.scale
            canvas.drawCircle(x1,y1,cap,line);canvas.drawCircle(x2,y2,cap,line)
            if(field.harmful){line.strokeWidth=density;line.color=palette.ink;canvas.drawLine(x1,y1,x2,y2,line)}
        }
        line.alpha=255
        val missiles=w.encounters.missiles
        for(i in missiles.life.indices)if(missiles.life[i]>0){
            val x=view.screenX(missiles.x[i]);val y=view.screenY(missiles.y[i])
            val dx=cos(missiles.heading[i])*view.scale;val dy=sin(missiles.heading[i])*view.scale
            line.color=palette.danger;line.strokeWidth=2.5f*density
            canvas.drawLine(x+9*dx,y+9*dy,x-9*dx+5*dy,y-9*dy-5*dx,line)
            canvas.drawLine(x+9*dx,y+9*dy,x-9*dx-5*dy,y-9*dy+5*dx,line)
            line.alpha=120;canvas.drawLine(x,y,x-26*dx,y-26*dy,line);line.alpha=255
        }
    }

    private fun drawBossTell(canvas:Canvas,w:World,i:Int,x:Float,y:Float,r:Float,view:Viewport){
        val e=w.enemies;val signal=e.signal[i]
        if(signal==0)return
        val cue=e.cue[i];val a=e.angle[i]
        line.color=palette.danger;line.strokeWidth=2f*density;line.alpha=225
        when(signal){
            Tell.AIM,Tell.CROSS,Tell.GATES -> if(cue>0){
                // Higher difficulties keep a short body windup, but hide Lancer's exact path.
                if(e.type[i]==Bestiary.LANCER && w.difficulty!=dev.david.tessel.core.content.Difficulty.EASY){
                    line.alpha=95+(cue*125f).toInt()
                    line.strokeWidth=(1.5f+cue*2f)*density
                    canvas.drawCircle(x,y,r*(1.08f+.16f*cue),line)
                    line.alpha=255
                    return
                }
                val reach=(if(e.type[i]==Bestiary.LANCER)900f else 380f)*view.scale
                val count=if(signal==Tell.CROSS)6 else 1
                for(k in 0 until count){
                    val angle=if(count==1)a else a+(k%3-1)*.23f+if(k>=3)PI.toFloat() else 0f
                    val dx=cos(angle);val dy=sin(angle)
                    line.alpha=90;canvas.drawLine(x+dx*r,y+dy*r,x+dx*reach,y+dy*reach,line)
                    line.alpha=210;canvas.drawLine(x+dx*r,y+dy*r,x+dx*(r+(reach-r)*cue),y+dy*(r+(reach-r)*cue),line)
                }
            }
            Tell.MIRROR,Tell.RUSH,Tell.EXPOSED,Tell.BROOD -> {
                val n=if(signal==Tell.EXPOSED) 3 else 6
                line.color=if(signal==Tell.EXPOSED)palette.ink else if(signal==Tell.BROOD)palette.coin else palette.danger
                val ring=r*(if(signal==Tell.EXPOSED)1.18f else 1.36f)
                oval.set(x-ring,y-ring,x+ring,y+ring)
                for(k in 0 until n)canvas.drawArc(oval,k*360f/n+8f,if(signal==Tell.EXPOSED)18f else 44f,false,line)
                if(signal==Tell.RUSH){
                    if(e.battlePhase[i]>=2){
                        val warn=r*1.9f
                        oval.set(x-warn,y-warn,x+warn,y+warn)
                        line.alpha=100
                        canvas.drawArc(oval,30f,120f,false,line);canvas.drawArc(oval,210f,120f,false,line)
                        line.alpha=220
                    }
                    for(side in -1..1 step 2){
                        val dx=cos(a);val dy=sin(a)
                        canvas.drawLine(x-dy*r*.58f*side,y+dx*r*.58f*side,x-dx*r*2-dy*r*.58f*side,y-dy*r*2+dx*r*.58f*side,line)
                    }
                }
            }
            Tell.PLATES -> {
                val share=if(e.maxHp[i].isInfinite())e.reserve[i] else w.encounters.shieldFraction(i)
                val n=e.battlePhase[i].coerceIn(1,3)
                for(k in 0 until n){
                    val ring=r*(1.12f+.15f*k)
                    oval.set(x-ring,y-ring,x+ring,y+ring)
                    line.color=palette.ink;canvas.drawArc(oval,-90f,360f*(share*n-k).coerceIn(0f,1f),false,line)
                }
                if(cue>0){
                    line.color=palette.danger
                    val mx=view.screenX(e.markX[i]);val my=view.screenY(e.markY[i]);val radius=(65f+8*n)*view.scale
                    canvas.drawCircle(mx,my,radius,line);canvas.drawCircle(mx,my,radius*(1.4f-.4f*cue),line)
                    canvas.drawLine(mx-6*density,my,mx+6*density,my,line);canvas.drawLine(mx,my-6*density,mx,my+6*density,line)
                }
            }
            Tell.LANDING,Tell.MAZE -> {
                if(signal==Tell.LANDING || !w.encounters.field.armed){
                    val mx=view.screenX(e.markX[i]);val my=view.screenY(e.markY[i])
                    line.color=palette.ink;oval.set(mx-r,my-r,mx+r,my+r)
                    for(k in 0..3)canvas.drawArc(oval,k*90f+15f,48f,false,line)
                }
            }
        }
        line.alpha=255
    }

    private fun drawEnemies(canvas: Canvas, w: World, blend: Float, view: Viewport) {
        val e = w.enemies
        var drones = 0
        for (i in 0 until e.count) if (e.type[i] == Bestiary.DRONE) drones++
        for (i in 0 until e.count) {
            val type = e.type[i]
            val def = Bestiary.of(type)
            val x = view.screenX(lerp(e.prevX[i], e.x[i], blend))
            val y = view.screenY(lerp(e.prevY[i], e.y[i], blend))
            val r = def.radius * view.scale
            drawBossTell(canvas,w,i,x,y,r,view)
            if((type==Bestiary.PENDULUM && e.signal[i]==0 || e.signal[i]==Tell.IMPACT) && e.cue[i]>.5f){
                val wave=dev.david.tessel.core.sim.PendulumWave.radius(e.cue[i])*view.scale
                oval.set(x-wave,y-wave,x+wave,y+wave)
                line.color=palette.danger;line.alpha=if(e.cue[i]<.79f)95 else 215
                line.strokeWidth=(if(e.cue[i]<.79f)1.3f else 3f)*density
                canvas.drawArc(oval,30f,120f,false,line);canvas.drawArc(oval,210f,120f,false,line);line.alpha=255
            }
            if(type==Bestiary.RAMPART && e.signal[i]==0 && e.cue[i]>.5f){
                val cast=dev.david.tessel.core.sim.RampartCast
                line.color=palette.danger;line.strokeWidth=2f*density;line.alpha=200
                for(port in 0 until cast.PORTS){
                    val cx=view.screenX(cast.x(e.x[i],port));val cy=view.screenY(cast.y(e.y[i],port))
                    canvas.drawCircle(cx,cy,20f*view.scale,line)
                    canvas.drawCircle(cx,cy,(45f-24f*e.cue[i])*view.scale,line)
                }
                line.color=palette.ink;canvas.drawCircle(x,y,r*1.15f,line);line.alpha=255
            }
            if (!visible(canvas,x,y,r*1.5f+10f*density)) continue
            if(type==Bestiary.CORE && w.core.hazards.hidden>0){line.color=palette.ink3;line.strokeWidth=2f*density;line.alpha=100;canvas.drawCircle(x,y,r,line);line.alpha=255;continue}
            val flashing = e.flash[i] > 0
            val body = if (flashing) palette.ink else enemyBody[type]
            val facet = if (flashing) palette.ink else enemyFacet[type]
            if (def.shape == Shape.CIRCLE) {
                fill.color = body
                canvas.drawCircle(x, y, r, fill)
                fill.color = facet
                oval.set(x - r, y - r, x + r, y + r)
                canvas.drawArc(oval, ROUND_SPLITS[0], ROUND_SPLITS[1] - ROUND_SPLITS[0], true, fill)
            } else {
                val k = r / PATH_UNIT
                canvas.save()
                canvas.translate(x, y)
                canvas.rotate(e.angle[i] * DEGREES)
                canvas.scale(k, k)
                fill.color = body
                canvas.drawPath(Bodies.outline[def.shape.ordinal], fill)
                fill.color = facet
                canvas.drawPath(Bodies.lit[def.shape.ordinal], fill)
                canvas.restore()
            }
            // About to fire: a core that swells in the danger colour.
            val cue = e.cue[i]
            if (cue > 0f && (!charges(type) || type==Bestiary.LANCER && e.signal[i]==0 && w.difficulty!=dev.david.tessel.core.content.Difficulty.EASY)) {
                fill.color = palette.danger
                canvas.drawCircle(x, y, r * (0.2f + 0.25f * cue), fill)
            }
            // An elite wears a gold ring: thick when armored, dashed-looking thin for the quick ones.
            val trait = e.elite[i]
            if (trait != 0 && trait != Elite.TETHERED) {
                line.strokeCap = Paint.Cap.BUTT
                val ring = r * 1.3f + 2f * density
                line.color = when (trait) {
                    Elite.COMMANDER -> palette.coin
                    Elite.REGENERATOR -> palette.zone(3)
                    Elite.SUPPORT -> palette.zone(5)
                    Elite.BURSTING -> palette.danger
                    else -> palette.coin
                }
                line.strokeWidth = (if (trait == Elite.ARMORED) 4.5f else 2.5f) * density
                oval.set(x - ring, y - ring, x + ring, y + ring)
                when (trait) {
                    Elite.FAST -> {
                        canvas.drawArc(oval, -65f, 90f, false, line)
                        canvas.drawArc(oval, 115f, 90f, false, line)
                    }
                    Elite.SUPPORT -> repeat(4) { canvas.drawArc(oval, -112f + it * 90f, 44f, false, line) }
                    Elite.COMMANDER -> repeat(3) { canvas.drawArc(oval, -90f + it * 120f, 78f, false, line) }
                    Elite.REGENERATOR -> canvas.drawArc(oval, -90f, 270f, false, line)
                    else -> canvas.drawCircle(x, y, ring, line)
                }
                if (trait == Elite.SPLITTING || trait == Elite.BURSTING) {
                    canvas.drawCircle(x, y, ring + 5f * density, line)
                }
            }
            if (e.eliteAidPulseUntil[i] > w.tick) {
                val pulse = r * 1.65f + 4f * density
                line.color = palette.zone(5)
                line.strokeWidth = 2f * density
                canvas.drawCircle(x, y, pulse, line)
            }
            if(type==Bestiary.CORE && w.core.hazards.shieldShare>0f){line.color=palette.ink;line.strokeWidth=3f*density;oval.set(x-r*1.35f,y-r*1.35f,x+r*1.35f,y+r*1.35f);canvas.drawArc(oval,-90f,360f*w.core.hazards.shieldShare,false,line)}
            // The Apiary's shield while its drones fly.
            if (type == Bestiary.APIARY && (e.signal[i]==Tell.BROOD || e.signal[i]==0 && drones>0)) {
                line.strokeCap = Paint.Cap.BUTT
                line.color = body
                line.alpha = SHIELD_ALPHA
                line.strokeWidth = 3f * density
                canvas.drawCircle(x, y, r * 1.28f, line)
                line.alpha = 255
            }
        }
    }

    /** Chargers about to go: a thin line where they will run, filling in as the moment comes. */
    private fun drawLines(canvas: Canvas, w: World, blend: Float, view: Viewport) {
        val e = w.enemies
        line.strokeCap = Paint.Cap.ROUND
        for (i in 0 until e.count) {
            val type = e.type[i]
            val cue = e.cue[i]
            if (cue <= 0f || !charges(type) || e.signal[i]!=0 || !Bestiary.of(type).boss && w.difficulty==dev.david.tessel.core.content.Difficulty.IMPOSSIBLE ||
                type==Bestiary.LANCER && w.difficulty!=dev.david.tessel.core.content.Difficulty.EASY) continue
            val x = view.screenX(lerp(e.prevX[i], e.x[i], blend))
            val y = view.screenY(lerp(e.prevY[i], e.y[i], blend))
            val reach = (if (type == Bestiary.LANCER) ARENA_REACH else DASH_REACH) * view.scale
            val dx = cos(e.angle[i])
            val dy = sin(e.angle[i])
            line.color = palette.danger
            line.alpha = LINE_TRACK_ALPHA
            line.strokeWidth = 1.5f * density
            canvas.drawLine(x, y, x + dx * reach, y + dy * reach, line)
            line.alpha = 255
            line.strokeWidth = 3f * density
            canvas.drawLine(x, y, x + dx * reach * cue, y + dy * reach * cue, line)
        }
    }

    /** Enemy shots: hollow rings in the danger colour, so they never look like your own. */
    private fun drawHostile(canvas: Canvas, w: World, blend: Float, view: Viewport) {
        val h = w.hostile
        line.strokeCap = Paint.Cap.BUTT
        line.color = palette.danger
        for (i in 0 until h.count) {
            val x = view.screenX(lerp(h.prevX[i], h.x[i], blend))
            val y = view.screenY(lerp(h.prevY[i], h.y[i], blend))
            val stationary = h.vx[i]==0f && h.vy[i]==0f
            val r = h.radius[i] * view.scale * if(stationary) 1.5f else 1f
            if (!visible(canvas,x,y,r*1.5f+2f)) continue
            line.color=palette.danger
            line.strokeWidth = r * 0.5f
            canvas.drawCircle(x, y, r * 0.75f, line)
            if(stationary){line.alpha=100;canvas.drawCircle(x,y,r*1.25f,line);line.alpha=255}
        }
    }

    private fun charges(type: Int) = type == Bestiary.LANCER || Bestiary.of(type).move == Move.DASH

    private fun drawBullets(canvas: Canvas, w: World, blend: Float, view: Viewport) {
        val b = w.bullets
        line.strokeCap = Paint.Cap.ROUND
        line.color = palette.ink
        for (i in 0 until b.count) {
            val x = view.screenX(lerp(b.prevX[i], b.x[i], blend))
            val y = view.screenY(lerp(b.prevY[i], b.y[i], blend))
            val owner = b.owner[i]
            val validOwner = owner in 0 until w.playerCount
            val frame = if (validOwner) w.players.evolution[owner] else TankEvolution.BASIC
            val ammo = if (owner in renderedGear.indices && ArsenalGearMounts.hasProjectileMounts(frame)) renderedGear[owner].ammo else null
            val r = TankWeaponGeometry.shotArtRadius(frame,b.radius[i]) * view.scale
            val trail = if (validOwner && !reducedFinishes && WeaponEffects.of(frame).bulletMotifs)
                w.players.finishes[owner][FinishSlot.DRONE.ordinal] else -1
            if (frame.laser) {
                val sx=view.screenX(b.prevX[i]);val sy=view.screenY(b.prevY[i])
                val ex=view.screenX(b.x[i]);val ey=view.screenY(b.y[i])
                if (max(sx,ex)<-2*r || minOf(sx,ex)>canvas.width+2*r ||
                    max(sy,ey)<-2*r || minOf(sy,ey)>canvas.height+2*r) continue
                line.color=finishArt.trailColor(trail,palette.zone(4))
                line.alpha=95;line.strokeWidth=2.3f*r;canvas.drawLine(sx,sy,ex,ey,line)
                if (ammo != null) line.color = ammo
                line.alpha=215;line.strokeWidth=1.35f*r;canvas.drawLine(sx,sy,ex,ey,line)
                line.color=if (ammo != null) mix(ammo, WHITE, .23f) else palette.ink
                line.alpha=245;line.strokeWidth=.5f*r;canvas.drawLine(sx,sy,ex,ey,line)
                continue
            }
            if (!visible(canvas,x,y,max(6f*view.scale,4f*r))) continue
            if (trail >= 0 || !frame.heavyCannon) {
                val speed=sqrt(b.vx[i]*b.vx[i]+b.vy[i]*b.vy[i])
                if (speed>.01f) {
                    val ux=b.vx[i]/speed
                    val uy=b.vy[i]/speed
                    if (trail>=0) finishArt.shotTrail(canvas,trail,x,y,ux,uy,r)
                    else {
                        val tail=minOf(STREAK*view.scale,r*1.6f)
                        line.color=palette.ink;line.alpha=145;line.strokeWidth=r
                        canvas.drawLine(x-ux*tail,y-uy*tail,x,y,line)
                    }
                }
            }
            fill.color=ammo ?: palette.ink;fill.alpha=245;canvas.drawCircle(x,y,r,fill)
            if (frame.heavyCannon) {
                fill.color=if (ammo != null) mix(ammo, WHITE, .23f) else palette.zone(2)
                canvas.drawCircle(x,y,r*.68f,fill)
            }
        }
    }

    private val droneArt=DroneArt()
    private fun drawDroneWing(canvas:Canvas,w:World,blend:Float,view:Viewport){
        val d=w.droneWing;val pl=w.players
        for(p in 0 until w.playerCount){
            val spec=pl.evolution[p].droneSpec ?: continue
            val r=pl.visualBulletRadius(p)*view.scale
            val paint=dev.david.tessel.core.content.Workshop.paint(pl.finishes[p][FinishSlot.PAINT.ordinal])
                ?: dev.david.tessel.core.content.GarageCatalog.items[pl.appearance[p].paint].color
            val ammo = renderedGear[p].swatch(ArsenalSlot.AMMO)
            val body=ammo?.color ?: if(paint==0)playerBody else paint
            val accent=ammo?.facet ?: if(w.playerCount>1)teamColors[p%teamColors.size] else playerFacet
            val phase=pl.activeKind(p,TechniqueKind.PHASE_WING)
            val base=p*dev.david.tessel.core.sim.DroneWing.LIMIT
            for(i in base until base+pl.droneCapacity(p)){
                if(d.hp[i]<=0)continue
                val x=view.screenX(lerp(d.prevX[i],d.x[i],blend));val y=view.screenY(lerp(d.prevY[i],d.y[i],blend))
                if(!visible(canvas,x,y,r*3f))continue
                if(phase){
                    line.color=0xFF81EBC8.toInt();line.strokeWidth=density;line.alpha=155
                    canvas.drawCircle(x,y,r*1.25f,line);line.alpha=255
                }
                droneArt.draw(canvas,x,y,r,d.angle[i],body,accent,
                    d.hp[i].toFloat()/spec.hp,d.visualPulse[i]/12f,i==d.manualLeader[p])
            }
        }
    }
    private fun drawTeammateMarkers(canvas:Canvas,w:World,view:Viewport,me:Int){
        if(w.playerCount<=1)return
        for(p in 0 until w.playerCount){if(p==me||!w.players.present[p])continue
            val sx=view.screenX(w.players.x[p]);val sy=view.screenY(w.players.y[p]);if(sx in 0f..canvas.width.toFloat()&&sy in 0f..canvas.height.toFloat())continue
            val margin=30f*density;val x=sx.coerceIn(margin,max(margin,canvas.width-margin));val y=sy.coerceIn(55f*density,max(55f*density,canvas.height-margin));fill.color=teamColors[p%teamColors.size];canvas.drawCircle(x,y,5f*density,fill);hpText.color=fill.color;canvas.drawText(names.getOrNull(p)?:"P${p+1}",x,y-8f*density,hpText)
        }
    }
    private fun drawPlayer(canvas: Canvas, w: World, p: Int, blend: Float, view: Viewport,
        local:Boolean, weaponSnapshot: Snapshot?) {
        val pl = w.players
        val motion = seatMotion[p]
        val x = view.screenX(lerp(pl.prevX[p], pl.x[p], blend))
        val y = view.screenY(lerp(pl.prevY[p], pl.y[p], blend))
        if(pl.has(p,dev.david.tessel.core.content.Perks.FINAL_FORM)){
            val badge=Balance.PLAYER_RADIUS*view.scale
            fill.color=palette.coin
            for(k in -1..1)canvas.drawCircle(x+k*badge*.30f,y+badge*(1.15f-.16f*kotlin.math.abs(k)),badge*.10f,fill)
        }
        val hurt = pl.hurt[p] > 0
        val kind=pl.technique(p).kind
        val active=pl.techniqueActive[p]
        val healFlash=kind==TechniqueKind.FIELD_REPAIR && pl.techniqueCooldown[p]>0 &&
            pl.techniqueCooldown[p]>=pl.technique(p).recovery(pl.techniqueRank(p))*60-36
        if(active>0 || healFlash){
            val r=Balance.PLAYER_RADIUS*view.scale
            val rim=r*1.35f
            val turn=(w.tick%120)*3f
            line.color=when(kind){
                TechniqueKind.FIELD_REPAIR,TechniqueKind.PHASE_WING -> 0xFF81EBC8.toInt()
                TechniqueKind.STEALTH,TechniqueKind.RAIL_BURST -> 0xFFBAA6FF.toInt()
                TechniqueKind.RAPID_FIRE,TechniqueKind.SHOCKWAVE,TechniqueKind.PULSE -> palette.coin
                else -> palette.ink
            }
            line.alpha=190;line.strokeWidth=1.6f*density
            oval.set(x-rim,y-rim,x+rim,y+rim)
            when(kind){
                TechniqueKind.FIELD_REPAIR -> {
                    canvas.drawLine(x-r*.48f,y-rim,x+r*.48f,y-rim,line)
                    canvas.drawLine(x,y-rim-r*.48f,x,y-rim+r*.48f,line)
                }
                TechniqueKind.PULSE,TechniqueKind.SHOCKWAVE -> {
                    val fraction=1f-active.coerceIn(0,60)/60f
                    line.alpha=(200*(1f-fraction)).toInt()
                    canvas.drawCircle(x,y,r+fraction*pl.pulseReach(p)*view.scale,line)
                    if(kind==TechniqueKind.SHOCKWAVE)canvas.drawCircle(x,y,r+fraction*pl.pulseReach(p)*view.scale*.78f,line)
                }
                TechniqueKind.STEALTH -> repeat(4){canvas.drawArc(oval,turn+it*90f,30f,false,line)}
                TechniqueKind.PHASE_WING,TechniqueKind.WING_SURGE,TechniqueKind.SWARM_BROOD -> {
                    val marks=if(kind==TechniqueKind.SWARM_BROOD)8 else if(kind==TechniqueKind.PHASE_WING)3 else 4
                    repeat(marks){canvas.drawArc(oval,turn+it*(360f/marks),22f,false,line)}
                }
                TechniqueKind.RAIL_BURST,TechniqueKind.AUTO_AIM -> {
                    val ax=motion.weaponX;val ay=motion.weaponY
                    val length=if(kind==TechniqueKind.RAIL_BURST)r*2.7f else r*.75f
                    for(side in -1..1 step 2){
                        val ox=x+ax*rim-ay*side*r*.35f;val oy=y+ay*rim+ax*side*r*.35f
                        canvas.drawLine(ox,oy,ox+ax*length,oy+ay*length,line)
                    }
                }
                TechniqueKind.DRIVE_SURGE -> repeat(3){canvas.drawArc(oval,turn+120f*it,68f,false,line)}
                TechniqueKind.RAPID_FIRE,TechniqueKind.STREAMLINE,TechniqueKind.BARREL_CYCLE -> {
                    val marks=if(kind==TechniqueKind.RAPID_FIRE)8 else if(kind==TechniqueKind.BARREL_CYCLE)4 else 6
                    repeat(marks){canvas.drawArc(oval,turn+it*(360f/marks),12f,false,line)}
                }
                TechniqueKind.OVERCHARGE -> {canvas.drawCircle(x,y,rim,line);canvas.drawCircle(x,y,rim+3*density,line)}
                TechniqueKind.SPECIALIST -> repeat(2){canvas.drawArc(oval,turn+180f*it,105f,false,line)}
            }
            line.alpha=255
        }
        val hullHeading = motion.hullHeading
        val opacity = if(active>0 && kind==TechniqueKind.STEALTH)75 else if (pl.invuln[p] > 0 && !hurt) GRACE_ALPHA else 255
        val ram = RamGeometry.weapon(pl.evolution[p])
        val command = weaponSnapshot?.droneCommand?.get(p) ?: pl.ramCommand(p)
        val ramAimX = weaponSnapshot?.aimX?.get(p) ?: pl.aimX[p]
        val ramAimY = weaponSnapshot?.aimY?.get(p) ?: pl.aimY[p]
        val activity=when {
            ram==RamWeapon.SAW && command!=0 -> 0f
            ram==RamWeapon.SAW && weaponSnapshot!=null -> replicatedBladeSpeed(p,weaponSnapshot.tick,ramAimX,ramAimY)
            ram==RamWeapon.SAW -> pl.sawSpeed[p]
            pl.ramEngaged[p] || ram?.centered==true || command==1 -> 1f
            else -> 0f
        }
        tankArt.draw(canvas, x, y, Balance.PLAYER_RADIUS * view.scale,
            if (ram != null) ramAimX else motion.weaponX, if (ram != null) ramAimY else motion.weaponY, pl.character[p], pl.appearance[p],
            if (hurt) palette.danger else playerBody, if (hurt) palette.danger else playerFacet, palette.ground, hurt,
            opacity, pl.evolution[p], pl.shieldCooldown[p],barrelCount=pl.volley(p),projectileRadius=pl.visualBulletRadius(p),hullHeading=hullHeading,paintOverride=dev.david.tessel.core.content.Workshop.paint(pl.finishes[p][8]),overlaySkin=pl.finishes[p][1]>=0 && !reducedFinishes,
            gear = renderedGear[p],
            ramHeadRadius = if (ram != null) pl.visualBulletRadius(p) else 0f,
            ramRunning = ram != RamWeapon.SAW || command == 0, ramActivity=activity)
        gearArt.drawShiny(canvas,renderedGear[p],x,y,Balance.PLAYER_RADIUS*view.scale,hullHeading,w.tick.toLong(),shinyBudget)
        if (!reducedFinishes) finishArt.body(canvas,pl.finishes[p],x,y,Balance.PLAYER_RADIUS*view.scale,hullHeading,opacity)
    }

    private fun replicatedBladeSpeed(seat:Int,tick:Int,x:Float,y:Float):Float {
        val previous=lastBladeTick[seat]
        if (previous==tick) return bladeSpeed[seat]
        if (previous>=0 && tick>previous) {
            val angle=abs(atan2(lastBladeX[seat]*y-lastBladeY[seat]*x,lastBladeX[seat]*x+lastBladeY[seat]*y))
            val unloaded=(RamGeometry.profile(TankEvolution.FORTRESS)!!.rotationDegrees*PI/180/
                dev.david.tessel.core.sim.TICK_HZ).toFloat()
            bladeSpeed[seat]=(angle/((tick-previous)*unloaded)).coerceIn(0f,1f)
        }
        lastBladeTick[seat]=tick
        lastBladeX[seat]=x
        lastBladeY[seat]=y
        return bladeSpeed[seat]
    }

    private fun drawHealth(canvas: Canvas, w: World, p: Int, blend: Float, view: Viewport, self: Boolean) {
        val pl = w.players
        val rawX = view.screenX(lerp(pl.prevX[p], pl.x[p], blend))
        val centerY = view.screenY(lerp(pl.prevY[p], pl.y[p], blend))
        if (rawX !in 0f..canvas.width.toFloat() || centerY !in 0f..canvas.height.toFloat()) return
        val x = rawX
        val r = Balance.PLAYER_RADIUS * view.scale
        if(pl.poisonTicks[p]>0 || pl.stun[p]>0){line.color=if(pl.stun[p]>0) 0xFF8EB5FF.toInt() else 0xFF76CF8A.toInt();line.strokeWidth=2f*density;canvas.drawCircle(rawX,centerY,r+7f*density,line)}
        // Flip below the hull when there is no space above, not a detached screen-fixed bar.
        val droneHull = pl.evolution[p].drones
        val clearance = if (droneHull) r * 1.65f + 15f * density else r
        val above=centerY-clearance-10*density
        val y=if(above<24*density) centerY+clearance+14*density else above
        val preferred = max(r*1.25f,19f*density).coerceAtMost(minOf(58f*density,canvas.width*.45f))
        val half = ScreenFit.attachedHalfWidth(rawX,preferred,0f,canvas.width.toFloat())
        val h = if(self) 4f*density else 3f*density
        val fraction = (pl.hp[p].toFloat()/pl.maxHp[p].coerceAtLeast(1)).coerceIn(0f,1f)
        fill.color=palette.raised; canvas.drawRoundRect(x-half,y,x+half,y+h,h/2,h/2,fill)
        fill.color=if(fraction <= .25f) palette.danger else if(w.playerCount > 1) teamColors[p % teamColors.size] else palette.ink
        if(fraction>0f) canvas.drawRoundRect(x-half,y,x-half+2*half*fraction,y+h,h/2,h/2,fill)
        // The text stays anchored too; at the extreme edge it aligns inward
        // rather than dragging the entire health bar away from the hull.
        fun label(baseline:Float){
            val measured=hpText.measureText(hpBuf.chars,0,hpBuf.length)
            hpText.textAlign=when{rawX-measured*.5f<0f->Paint.Align.LEFT;rawX+measured*.5f>canvas.width->Paint.Align.RIGHT;else->Paint.Align.CENTER}
            canvas.drawText(hpBuf.chars,0,hpBuf.length,x,baseline,hpText)
            hpText.textAlign=Paint.Align.CENTER
        }
        hpText.color=if(self) palette.ink else palette.ink2
        if(w.playerCount>1&&half>=25f*density)hpBuf.clear().put(names.getOrNull(p)?.take(12)?:"P${p+1}").put("  ") else hpBuf.clear()
        hpBuf.put(pl.hp[p].coerceAtLeast(0)).put("/").put(pl.maxHp[p]);label(y-2*density)
        if (droneHull) {
            hpBuf.clear().put(if (half < 25f*density) "D " else "Drones ")
                .put(w.droneWing.count(p)).put("/").put(pl.droneCapacity(p))
            label(y+h+11*density)
        }
    }

    /** A player at zero health: an empty outline, filling up as the partner revives them. */
    private fun drawDowned(canvas: Canvas, w: World, p: Int, blend: Float, view: Viewport) {
        val pl = w.players
        val x = view.screenX(lerp(pl.prevX[p], pl.x[p], blend))
        val y = view.screenY(lerp(pl.prevY[p], pl.y[p], blend))
        val r = Balance.PLAYER_RADIUS * view.scale
        line.strokeCap = Paint.Cap.BUTT
        line.color = palette.ink3
        line.strokeWidth = 2f * density
        canvas.drawCircle(x, y, r, line)
        val progress = pl.revive[p] / w.reviveTicks().toFloat()
        if (progress > 0f) {
            line.color = palette.ink
            line.strokeWidth = 3f * density
            val ring = r + 6f * density
            oval.set(x - ring, y - ring, x + ring, y + ring)
            canvas.drawArc(oval, -90f, 360f * progress, false, line)
        }
    }

    private fun drawStick(canvas: Canvas, stick: StickView) {
        val alpha = if (stick.held) HELD_ALPHA else HINT_ALPHA
        line.color = palette.ink
        line.alpha = alpha
        line.strokeWidth = 1.5f * density
        canvas.drawCircle(stick.originX, stick.originY, stickRadius, line)
        line.alpha = 255

        fill.color = palette.ink
        fill.alpha = alpha
        canvas.drawCircle(stick.knobX, stick.knobY, KNOB_DP / 2f * density, fill)
        fill.alpha = 255
    }

    private fun recolor() {
        val p = palette
        for (t in 0 until Bestiary.size) {
            val def = Bestiary.of(t)
            enemyBody[t] = p.enemy(def.hue, def.tone)
            // On a dark floor the lit facet is the brightest tone; on a light one it is the palest.
            enemyFacet[t] = if (p.dark) mix(enemyBody[t], WHITE, 0.32f) else mix(enemyBody[t], p.ground, 0.35f)
        }
        if (p.dark) {
            playerFacet = p.ink
            playerBody = mix(p.ink, p.ground, 0.16f)
            coinFacet = mix(p.coin, WHITE, 0.4f)
        } else {
            playerBody = p.ink
            playerFacet = mix(p.ink, p.ground, 0.32f)
            coinFacet = mix(p.coin, p.ground, 0.4f)
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private companion object {
        const val KNOB_DP = 44f
        const val HELD_ALPHA = 140
        const val HINT_ALPHA = 46
        const val GRACE_ALPHA = 120
        const val STREAK = 7f
        const val DEGREES = (180.0 / PI).toFloat()
        const val SHIELD_ALPHA = 110
        const val LINE_TRACK_ALPHA = 70
        const val DASH_REACH = 340f
        const val ARENA_REACH = 1800f
    }
}
