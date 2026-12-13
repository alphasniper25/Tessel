package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.core.sim.World
import dev.david.tessel.design.Palette
import kotlin.math.min

/**
 * Health, coins and the stage bar (the boss's health while one is up), and
 * in co-op everyone else's health. Drawn
 * on the game canvas so a frame never waits on the UI toolkit. Text follows
 * the system size setting up to 130%, past which the readouts would cover
 * the arena.
 */
class Hud(private val density: Float, fontScale: Float) {
    private val sp = density * min(fontScale, 1.3f)

    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold()
        textSize = 17f * sp
        fontFeatureSettings = "tnum"
    }
    private val stageLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold()
        textSize = 15f * sp
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "tnum"
    }
    private val note = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * sp
        textAlign = Paint.Align.CENTER
    }
    private val xpLabel = Paint(note).apply { textAlign = Paint.Align.LEFT }
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold()
        textSize = 28f * sp
        textAlign = Paint.Align.CENTER
    }
    private val clockText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold()
        textSize = 15f * sp
        fontFeatureSettings = "tnum"
    }
    private val scoreText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 15f * sp
        fontFeatureSettings = "tnum"
    }

    /** The tutorial draws health only: no stage, clock, score or link. */
    var practice = false

    /** Co-op names by player number, for the duel's score line. */
    var names: List<String> = emptyList()

    /** A small note under the stage bar, for runs that are not counted. Null for none. */
    var tag: String? = null
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The player's score for the readout under the clock. Set each frame by whoever knows it. */
    private var score = 0

    fun score(value: Int) {
        score = value
    }

    private var surgeSeconds = 0

    /** Seconds left of a surge, 0 for none. */
    fun surge(seconds: Int) {
        surgeSeconds = seconds
    }

    private var noticeText: String? = null
    private var noticeAt = 0L

    /** A line of news in the middle of the screen for a few seconds: "Core stole Siphon". */
    fun notice(text: String, now: Long) {
        noticeText = text
        noticeAt = now
    }

    private var announced = -1
    private var announcedAt = 0L

    /** Settings can hide the connection readout. */
    var showLink = true
    private var linkTrip = -1
    private var linkQuality = -1
    private val linkText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * sp
        fontFeatureSettings = "tnum"
    }

    /**
     * The co-op link for the readout: round trip in milliseconds (-1 while
     * unknown) and what carries it (0 unknown, 1 Bluetooth LE, 2 Bluetooth,
     * 3 Wi-Fi through Nearby, 4 straight over the local network). A [quality]
     * of -1 means no link at all, so nothing shows.
     */
    fun link(roundTrip: Int, quality: Int) {
        linkTrip = roundTrip
        linkQuality = quality
    }

    /** Shows a boss's name and a hint for a few seconds. [now] is uptime in milliseconds. */
    fun announce(type: Int, now: Long) {
        if (type !in 0 until Bestiary.size) return
        announced = type
        announcedAt = now
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val buf = TextBuf()
    private var safe=ScreenFit.safe(1,1)
    private var centerWidth=1f
    private var centerX=0f
    private var compact=false
    private fun fitted(canvas:Canvas,text:String,x:Float,y:Float,paint:Paint,width:Float){
        val old=paint.textScaleX;paint.textScaleX=1f
        paint.textScaleX=ScreenFit.textScale(paint.measureText(text),width)
        canvas.drawText(text,x,y,paint);paint.textScaleX=old
    }
    private fun fittedBuffer(canvas:Canvas,x:Float,y:Float,paint:Paint,width:Float){
        val old=paint.textScaleX;paint.textScaleX=1f
        paint.textScaleX=ScreenFit.textScale(paint.measureText(buf.chars,0,buf.length),width)
        canvas.drawText(buf.chars,0,buf.length,x,y,paint);paint.textScaleX=old
    }

    private val clearLabel=Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=android.graphics.Typeface.DEFAULT_BOLD}
    fun draw(canvas: Canvas, w: World, palette: Palette, insetLeft: Int, insetTop: Int, insetRight: Int, me: Int, now: Long, snapshot: dev.david.tessel.core.net.Snapshot? = null) {
        safe=ScreenFit.safe(canvas.width,canvas.height,insetLeft,insetTop,insetRight)
        centerWidth=ScreenFit.hudCenterWidth(safe,density)
        centerX=(safe.left+safe.right)*.5f
        compact=safe.width/density<700f
        val seconds=w.clearSecondsLeft
        if(seconds>0){
            clearLabel.color=palette.ink
            clearLabel.alpha=90
            clearLabel.textSize=minOf(canvas.height*.19f,88f*density)
            buf.clear().put(seconds)
            canvas.drawText(buf.chars,0,buf.length,centerX,canvas.height*.49f-(clearLabel.ascent()+clearLabel.descent())/2,clearLabel)
        }
        val pl = w.players
        val left = insetLeft + 20f * density
        val top = insetTop + 18f * density

        val coinRow = top + 6f * density
        val runXp = w.xpFor(me)
        val level = snapshot?.xpLevel?.get(me) ?: runXp?.level ?: 0
        val points = snapshot?.xpPoints?.get(me) ?: runXp?.unspent ?: 0
        val progress = snapshot?.xpProgress?.get(me)?.div(255f) ?: runXp?.progress() ?: 0f
        number.color = palette.ink
        if (level == 0) {
            fill.color = palette.coin
            canvas.drawCircle(left + 6f * density, coinRow, 6f * density, fill)
            buf.clear().putGrouped(pl.coins[me])
            fittedBuffer(canvas,left+18f*density,coinRow+number.textSize*.35f,number,safe.width*.25f)
        } else {
            val width = minOf(106f * density, safe.width * .20f)
            xpLabel.color = palette.ink
            fitted(canvas, "LV $level · $points SP", left, coinRow, xpLabel, width)
            val barTop = coinRow + 4f * density
            fill.color = palette.ink
            fill.alpha = 50
            canvas.drawRect(left, barTop, left + width, barTop + 3f * density, fill)
            fill.color = palette.coin
            fill.alpha = 255
            canvas.drawRect(left, barTop, left + width * progress, barTop + 3f * density, fill)
        }

        if (practice) return
        if (surgeSeconds > 0 && !w.duel.on) {
            note.color = palette.coin
            canvas.drawText("Surge $surgeSeconds", insetLeft + 20f * density + 30f * density, coinRow + 22f * density, note)
        }
        if (w.duel.on) drawDuel(canvas, w, palette, insetTop, me) else drawStageBar(canvas, w, palette, insetTop, me)
        drawClock(canvas, w, palette, insetTop, insetRight)
        drawAnnouncement(canvas, palette, now)
        drawNotice(canvas, palette, now)
        drawLink(canvas, palette, insetTop, insetRight)
    }

    /**
     * "Wi-Fi  18 ms" at the top right, next to the pause button. The number
     * and its dot turn amber, then red, as the round trip grows; a Bluetooth LE
     * link is red whatever the number says, since it cannot keep up.
     */
    private fun drawLink(canvas: Canvas, palette: Palette, insetTop: Int, insetRight: Int) {
        if (!showLink || linkQuality < 0) return
        val label = when (linkQuality) {
            4 -> "Direct"
            3 -> "Wi-Fi"
            2 -> "Bluetooth"
            1 -> "Bluetooth LE"
            else -> "Link"
        }
        val tint = when {
            linkQuality == 1 -> palette.danger
            linkTrip < 0 -> palette.ink3
            linkTrip < GOOD_MS -> palette.zone(2)
            linkTrip < SLOW_MS -> palette.coin
            else -> palette.danger
        }
        buf.clear()
        if (linkTrip < 0) buf.put("...") else buf.put(linkTrip).put(" ms")
        val gap = 6f * density
        val numberWidth = linkText.measureText(buf.chars, 0, buf.length)
        val labelWidth = linkText.measureText(label)
        // Reserve room for the default pause control and the landscape cutout padding.
        val right = canvas.width - insetRight - 84f * density
        // One line under the clock and score.
        val baseline = insetTop + 50f * density
        linkText.color = tint
        canvas.drawText(buf.chars, 0, buf.length, right - numberWidth, baseline, linkText)
        linkText.color = palette.ink2
        val labelLeft = right - numberWidth - gap - labelWidth
        canvas.drawText(label, labelLeft, baseline, linkText)
        fill.color = tint
        canvas.drawCircle(labelLeft - gap, baseline - linkText.textSize * 0.32f, 3.5f * density, fill)
    }

    private fun drawNotice(canvas: Canvas, palette: Palette, now: Long) {
        val text = noticeText ?: return
        val age = now - noticeAt
        if (age > NOTICE_MS) {
            noticeText = null
            return
        }
        stageLabel.color = palette.danger
        stageLabel.alpha = (255 * ((NOTICE_MS - age) / 500f).coerceIn(0f, 1f)).toInt()
        fitted(canvas,text,centerX,canvas.height*.62f,stageLabel,safe.width*.9f)
        stageLabel.alpha = 255
    }

    private fun drawAnnouncement(canvas: Canvas, palette: Palette, now: Long) {
        if (announced < 0) return
        val age = now - announcedAt
        if (age > ANNOUNCE_MS) {
            announced = -1
            return
        }
        // Holds, then fades over the last half second.
        val alpha = (255 * ((ANNOUNCE_MS - age) / 500f).coerceIn(0f, 1f)).toInt()
        val def = Bestiary.of(announced)
        val cx = centerX
        val cy = canvas.height * 0.36f
        title.color = palette.ink
        title.alpha = alpha
        fitted(canvas,def.name,cx,cy,title,safe.width*.88f)
        note.color = palette.ink2
        note.alpha = alpha
        fitted(canvas,def.blurb,cx,cy+26f*sp,note,safe.width*.88f)
        note.alpha = 255
    }

    /** Health as a row of pips. A pip lost a moment ago shows in red. */
    private fun drawPips(canvas: Canvas, w: World, palette: Palette, p: Int, left: Float, top: Float, pip: Float, gap: Float) {
        val pl = w.players
        val round = pip / 4f
        line.strokeWidth = 1.5f * density
        for (k in 0 until pl.maxHp[p]) {
            val x = left + k * (pip + gap)
            when {
                k < pl.hp[p] -> {
                    fill.color = palette.ink
                    canvas.drawRoundRect(x, top, x + pip, top + pip, round, round, fill)
                }
                k == pl.hp[p] && pl.hurt[p] > 0 -> {
                    fill.color = palette.danger
                    canvas.drawRoundRect(x, top, x + pip, top + pip, round, round, fill)
                }
                else -> {
                    line.color = palette.ink3
                    val inset = line.strokeWidth / 2f
                    canvas.drawRoundRect(x + inset, top + inset, x + pip - inset, top + pip - inset, round, round, line)
                }
            }
        }
    }

    private fun drawHexagonMark(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        var px = cx
        var py = cy - r
        for (k in 1..6) {
            val a = Math.toRadians((k * 60 - 90).toDouble())
            val nx = cx + (Math.cos(a) * r).toFloat()
            val ny = cy + (Math.sin(a) * r).toFloat()
            canvas.drawLine(px, py, nx, ny, line)
            px = nx
            py = ny
        }
    }

    /** How long the run has lasted and the score, in one line beside the pause button, to its left. */
    private fun drawClock(canvas: Canvas, w: World, palette: Palette, insetTop: Int, insetRight: Int) {
        // Reserve room for the default pause control and the landscape cutout padding.
        val right = canvas.width - insetRight - 84f * density
        val baseline = insetTop + 31f * density
        scoreText.color = palette.ink2
        buf.clear().putGrouped(score)
        val scoreWidth = scoreText.measureText(buf.chars, 0, buf.length)
        canvas.drawText(buf.chars, 0, buf.length, right - scoreWidth, baseline, scoreText)
        val label = if(compact)"" else "Score"
        val labelWidth = scoreText.measureText(label)
        scoreText.color = palette.ink3
        val labelLeft = right - scoreWidth - 5f * density - labelWidth
        canvas.drawText(label, labelLeft, baseline, scoreText)

        clockText.color = palette.ink
        buf.clear().putClock(w.tick / TICK_HZ)
        val clockWidth = clockText.measureText(buf.chars, 0, buf.length)
        canvas.drawText(buf.chars, 0, buf.length, labelLeft - 16f * density - clockWidth, baseline, clockText)
    }

    /**
     * The stage number and a bar that fills as the stage runs out. The number
     * is how hard things are; the bar is how long until the shop.
     */
    private fun drawStageBar(canvas: Canvas, w: World, palette: Palette, insetTop: Int, me: Int) {
        val cx = centerX
        val baseline = insetTop + 26f * density
        stageLabel.color = palette.ink
        val boss = if (w.phase == Phase.FIGHT) w.bossType() else -1
        when {
            boss >= 0 -> {
                val phase=w.bossPhase()
                buf.clear().put("Stage ").put(w.stage).put(" · ").put(if(w.stage==45 && boss==Bestiary.HEXARCH) Bestiary.encounterName(45) else Bestiary.of(boss).name).put(" · ").put(phase).put("/3")
                fittedBuffer(canvas,cx,baseline,stageLabel,centerWidth)
            }
            w.phase == Phase.CLEAR -> fitted(canvas,"Clear the arena",cx,baseline,stageLabel,centerWidth)
            else -> {
                buf.clear().put("Stage ").put(w.stage)
                fittedBuffer(canvas,cx,baseline,stageLabel,centerWidth)
            }
        }

        val width = centerWidth.coerceAtMost(BAR_WIDTH_DP*density)
        val height = 4f * density
        val top = baseline + 9f * density
        val round = height / 2f
        val left = cx - width / 2f
        fill.color = palette.ink3
        fill.alpha = TRACK_ALPHA
        canvas.drawRoundRect(left, top, left + width, top + height, round, round, fill)
        fill.alpha = 255
        fill.color = if(boss>=0) palette.danger else palette.ink
        // A boss stage has no clock: the bar is the boss's health, draining.
        val share = when {
            boss >= 0 -> w.bossHealth()
            w.phase == Phase.FIGHT && w.isBossStage() -> 1f
            w.phase == Phase.FIGHT -> w.stageProgress()
            else -> 1f
        }
        val filled = width * share
        if (filled > height) canvas.drawRoundRect(left, top, left + filled, top + height, round, round, fill)
        if (w.stage == dev.david.tessel.core.content.CoreRules.STAGE && w.phase == Phase.FIGHT) {
            var corePresent = false
            var escorts = 0
            for (i in 0 until w.enemies.count) {
                if (w.enemies.type[i] == Bestiary.CORE) corePresent = true
                if (w.enemies.elite[i] == dev.david.tessel.core.content.Elite.TETHERED) escorts++
            }
            val objective = when {
                w.core.strike == dev.david.tessel.core.sim.CoreFight.STRIKE_WARN -> "Move off the marked squares!"
                w.core.form == 2 -> "The Core summons eight bosses"
                w.core.hazards.hidden > 0 -> "Core hidden: dodge and clear enemies"
                corePresent && w.core.form == 3 -> "Destroy the Core first, then its bosses"
                corePresent -> "Break the shield and defeat the Core"
                escorts > 0 -> "Core destroyed: defeat remaining bosses"
                else -> "Prepare for the Core"
            }
            note.color = palette.ink2
            fitted(canvas,objective,cx,insetTop+51f*density,note,safe.width*.58f)
            if (escorts > 0) {
                buf.clear().put("Summoned bosses left: ").put(escorts)
                canvas.drawText(buf.chars,0,buf.length,cx,insetTop+76f*density,note)
            }
        }

        if (w.playerCount > 1 && !w.duel.on) {
            val pl = w.players
            var someoneDown = false
            for (p in 0 until w.playerCount) if (p != me && pl.present[p] && !pl.alive(p)) someoneDown = true
            val message = when {
                !pl.alive(me) -> "You are down. A teammate can revive you by standing close."
                someoneDown -> "A teammate is down. Stand next to them to revive."
                else -> null
            }
            if (message != null) {
                note.color = palette.danger
                fitted(canvas,message,cx,insetTop+(if(w.stage==50)98f else 62f)*density,note,safe.width*.86f)
            }
        }
        tag?.let {
            note.color = palette.ink3
            canvas.drawText(it, cx, insetTop + (if(w.stage==50) 118f else 82f) * density, note)
        }
    }

    /** Writes the name to show for player [p] into the text buffer. */
    private fun putName(p: Int, me: Int) {
        if (p == me) {
            buf.put("You")
            return
        }
        val n = names.getOrNull(p)
        if (n.isNullOrBlank()) buf.put("Player ").put(p + 1) else buf.put(if (n.length > 10) n.substring(0, 10) else n)
    }

    /** The round and who has won how many, and between rounds who took the last one. */
    private fun drawDuel(canvas: Canvas, w: World, palette: Palette, insetTop: Int, me: Int) {
        val d = w.duel
        val cx = centerX
        val baseline = insetTop + 26f * density
        stageLabel.color = palette.ink
        buf.clear().put("Round ").put(d.round).put("  ·  First to ").put(d.target)
        canvas.drawText(buf.chars, 0, buf.length, cx, baseline, stageLabel)
        val pl = w.players
        buf.clear()
        var first = true
        for (p in 0 until w.playerCount) {
            if (!pl.present[p]) continue
            if (!first) buf.put("   ")
            first = false
            putName(p, me)
            buf.put(" ").put(d.wins[p])
        }
        note.color = palette.ink2
        fittedBuffer(canvas,cx,baseline+20f*density,note,safe.width*.72f)
        if (d.pause > 0) {
            buf.clear()
            val who = if (d.champion >= 0) d.champion else d.roundWinner
            when {
                who < 0 -> buf.put("Nobody takes the round")
                who == me -> buf.put(if (d.champion >= 0) "You win the duel" else "You take the round")
                else -> {
                    putName(who, me)
                    buf.put(if (d.champion >= 0) " wins the duel" else " takes the round")
                }
            }
            title.color = palette.ink
            title.alpha = 255
            fittedBuffer(canvas,cx,canvas.height*.36f,title,safe.width*.88f)
        }
    }

    private fun semibold(): Typeface =
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, 600, false) else Typeface.DEFAULT_BOLD

    private companion object {
        const val BAR_WIDTH_DP = 168f


        const val TRACK_ALPHA = 90
        const val ANNOUNCE_MS = 3200L
        const val NOTICE_MS = 3400L

        /** Under this round trip the link is green; under [SLOW_MS] amber; from there red. */
        const val GOOD_MS = 60
        const val SLOW_MS = 120
    }
}
