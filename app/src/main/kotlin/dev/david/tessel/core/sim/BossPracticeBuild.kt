package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*

/** A deterministic, strong but attainable combat-biased preparation policy.
 * Real shop stock, actual prices, eligibility and reward gates decide every purchase.
 * This deliberately models estimated successful earlier clears, not a human win-rate forecast. */
internal class BossPracticeBuild(private val w:World,target:Int) {
    private val p=0
    private val pl get()=w.players
    private val shop get()=w.shop
    private val secretRoute=target>TankEvolution.SECRET_STAGE && w.rng.nextFloat()<.18f

    fun buyForCurrentShop(){
        // Some milestones grant multiple legal evolution steps or a final form.
        var rewards=0
        while(shop.perkPending(p) && rewards++<TankEvolution.entries.size){
            val choices=(0 until TankEvolution.REWARD_SLOTS).filter{shop.rewardOffer(p,it)>=0}
            check(choices.isNotEmpty())
            val evolution=choices.filter{TankEvolution.fromReward(shop.rewardOffer(p,it))!=null}
            val stay=choices.firstOrNull{shop.rewardOffer(p,it)==TankEvolution.STAY_BASIC}
            val slot=when{
                stay!=null && secretRoute && w.stage<TankEvolution.SECRET_STAGE -> stay
                stay!=null && !secretRoute && w.rng.nextFloat()<.06f -> stay
                evolution.isNotEmpty()->evolution[w.rng.int(0,evolution.lastIndex)]
                else->{
                    val combat=choices.filter{perkWeight(shop.rewardOffer(p,it))>0}
                    val pool=combat.ifEmpty{choices}
                    pool.maxBy{perkWeight(shop.rewardOffer(p,it))+w.rng.int(0,70)}
                }
            }
            check(shop.pickPerk(w,p,slot))
        }
        check(!shop.perkPending(p))
        var rerolls=0
        var skillBuys=0
        // At most the three offered cards and one paid/free refresh per shop,
        // plus at most two reachable combat graph nodes. Never grant currency.
        repeat(10){
            val cards=(0 until SHOP_SLOTS).filter{shop.canBuy(w,p,it)&&cardWeight(shop.item(p,it))>0}
            val nodes=if(skillBuys<2)SkillGraph.nodes.filter{
                skillWeight(it.bonus)>0 && shop.canBuySkill(w,p,it.id)
            }else emptyList()
            if(nodes.isNotEmpty() && (cards.isEmpty() || w.rng.nextFloat()<.24f)){
                val n=nodes.maxBy{skillWeight(it.bonus)+w.rng.int(0,60)}
                if(shop.buySkill(w,p,n.id)){skillBuys++;return@repeat}
            }
            if(cards.isNotEmpty()){
                val slot=cards.maxBy{cardWeight(shop.item(p,it))+w.rng.int(0,55)}
                check(shop.buy(w,p,slot))
                return@repeat
            }
            if(rerolls==0 && w.stage>=3 && shop.canReroll(w,p) &&
                pl.coins[p]>shop.rerollPrice(w,p)*2 && w.rng.nextFloat()<.7f){
                if(shop.reroll(w,p)){rerolls++;return@repeat}
            }
            return
        }
    }

    private fun cardWeight(id:Int):Int{
        if(id !in 0 until Upgrades.count)return 0
        val frame=pl.evolution[p]
        if(Upgrades.family(id,frame)==CardFamily.ECONOMY)return 0
        if(id==Upgrades.HEAL_POWER||id==Upgrades.FIELD_MEDIC)return 0
        val weight=Upgrades.of(id).effects.maxOf{effect->
            when(effect.stat){
                UpgradeStat.DAMAGE,UpgradeStat.DAMAGE_BONUS->105
                UpgradeStat.FIRE_RATE->if(frame.melee)0 else 96
                UpgradeStat.DRONE_POWER->if(frame.drones)105 else 0
                UpgradeStat.CRIT_CHANCE,UpgradeStat.CRIT_POWER->if(frame.melee)0 else 90
                UpgradeStat.RAM->if(frame.melee)104 else 0
                UpgradeStat.MAX_HP->60
                UpgradeStat.REGEN,UpgradeStat.SHIELD_RECHARGE->58
                UpgradeStat.SPEED,UpgradeStat.SPEED_BONUS->47
                UpgradeStat.RANGE,UpgradeStat.PIERCE,UpgradeStat.CALIBER->if(frame.melee)0 else 42
                else->0
            }
        }
        // Give a fresh character some hull without allowing health to dominate the build.
        return weight+(if(weight==60 && pl.maxHp[p]<12)18 else 0)
    }
    private fun skillWeight(b:SkillBonus):Int=when(b){
        SkillBonus.DAMAGE,SkillBonus.FIRE_RATE->105
        SkillBonus.HEALTH->70
        SkillBonus.SPEED,SkillBonus.RANGE->48
        SkillBonus.HEAL_POWER->25 // reachable prerequisite for the hull path
        else->0
    }
    private fun perkWeight(id:Int):Int=when(id){
        Perks.FINAL_FORM->200
        Perks.HEAVY_ROUNDS,Perks.OVERCLOCK->110
        Perks.SECOND_WIND,Perks.THICK_SKIN->80
        Perks.QUICK_FEET,Perks.LAST_STAND,Perks.SHOCKWAVE,Perks.PIT_STOP->65
        else->0
    }
}
