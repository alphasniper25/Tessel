package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import java.security.MessageDigest

/** Run this same probe against the unmodified parent and the candidate. Floats use their exact bits. */
fun main(args: Array<String>) {
    val legacyBossHull = "--legacy-boss-hull" in args
    var count = 0
    val digest = MessageDigest.getInstance("SHA-256")
    fun row(vararg cells: Any?) {
        val line = cells.joinToString("|") { when (it) {
            is Float -> it.toRawBits().toString()
            is Double -> it.toRawBits().toString()
            else -> it.toString()
        } } + "\n"
        digest.update(line.toByteArray(Charsets.UTF_8))
        count++
    }
    fun finish(section: String) {
        println("$section $count " + digest.digest().joinToString("") { "%02x".format(it) })
        count = 0
    }
    val player = PlayerState()
    for (frame in TankEvolution.entries) {
        player.reset(1)
        player.evolution[0] = frame
        row(frame.name, frame.ordinal, frame.parent, frame.barrels, frame.hullBonus, frame.projectileArmor,
            player.damage(0), player.fireRate(0), player.bulletSpeed(0), player.range(0), player.pierce(0),
            player.moveSpeed(0), player.ramDamage(0), player.regenIntervalTicks(0), player.shieldTicks(0),
            player.criticalChance(0), player.criticalMultiplier(0), player.droneImpact(0), player.droneReplacementTicks(0),
            frame.spread, frame.droneSpec)
    }
    finish("frames")
    for (frame in TankEvolution.entries) for (rank in 1..96) {
        val a = Techniques.of(frame)
        row(frame, rank, a.name, a.kind, a.boost, a.duration(rank), a.recovery(rank), a.boostBp(rank),
            a.pulseReach(rank), a.pulsePush(rank), a.pulseStrength(rank), Techniques.rankPrice(frame, rank))
    }
    finish("abilities")
    for (frame in TankEvolution.entries) for (effect in TankMastery.effects) for (gate in listOf(true, false)) {
        for (n in 1..(if (gate) TankMastery.MAX_LAYER else TankMastery.MAX_RANK)) {
            val p = TankMastery.purchase(TankMastery.id(frame, effect, n, gate))!!
            row(p.id, p.parent, p.layer, p.price, PassiveExpansion.percent(n, p.sector, effect))
        }
    }
    finish("mastery")
    for (n in SkillGraph.nodes) for (mask in listOf(0L, 1L, SkillGraph.MASK)) {
        row(n.id, n.bonus, n.amount, n.minStage, n.price, SkillGraph.price(mask,n.id),ResearchProgress.price(mask,n.id))
    }
    for (t in GeneralTrack.entries) for (n in (0..256).toList() + listOf(999999, 1000000)) {
        row(t, n, GeneralProgress.goldPrice(n,n),GeneralProgress.gemPrice(n,n),GeneralProgress.accountBonusBp(t,n))
    }
    finish("general")
    for (stage in 1..50) for (d in Difficulty.entries) {
        row(stage, d, d.spawn, d.speed, d.toughness, if (legacyBossHull) listOf(.3335f,.756f,1.188f,12.8f)[d.ordinal] else d.bossToughness, d.shotSpeed, d.attackRate,
            d.bonusHp, d.coinValue, d.score, Director().ratePerSecond(stage, .5f), CampaignScaling.enemyHullFactor(stage),
            CampaignScaling.bossHullFactor(stage), CampaignScaling.damage(stage,d,true), CoreRules.strikeDamage(d),
            CampaignEconomy.clearReward(stage,85,17,d), CampaignEconomy.pickupPayout(stage,12345),
            CampaignEconomy.pickupBase(stage), ResearchProgress.reward(stage,stage/5,stage==50),
            PassiveExpansion.reward(d,stage,stage==50,false))
    }
    finish("campaign")
    for (stage in 1..50) for (id in 0 until Upgrades.count) for (level in 0..Upgrades.runCap(id)) {
        val u = Upgrades.of(id)
        row(stage,id,level,u.step,u.secondaryStep,u.maxLevel,Upgrades.price(id,level,stage),Upgrades.availableAt(id,stage),
            Upgrades.healPrice(stage),Upgrades.rerollPrice(stage,level))
    }
    for (rarity in CardRarity.entries) row(rarity,rarity.weight,rarity.levels,rarity.premium)
    finish("shop")
    val director = Director()
    for (id in 0 until Bestiary.size) for (stage in 1..50) {
        val e = Bestiary.of(id)
        row(id,stage,e.hp,e.speed,e.mass,e.cost,e.coins,e.coinChance,e.range,e.every,e.shots,e.shotSpeed,
            e.spread,e.children,e.deathRing,e.group,e.groupSpread,e.trailEvery,director.weight(id,stage,10f),Elite.chance(stage))
    }
    finish("enemies")
    for (c in GarageCatalog.items) row(c.id,c.cost,DepotCatalog.cosmetic(c.id))
    for (d in DepotCatalog.daily) row(d.gold,d.gems)
    finish("account")
}
