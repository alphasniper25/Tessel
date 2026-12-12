package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

import java.nio.ByteBuffer
import kotlin.math.*

/** Append-only sector identifiers. One common sector, seven families, then
 * one dedicated sector for each stable TankEvolution ordinal. */
enum class SpecializationFamily(val title:String){
    BASIC("Basic"), MULTIBARREL("Multibarrel"), RAPID("Rapid fire"), PRECISION("Precision"),
    CANNON("Heavy cannon"), DRONE("Drone command"), MELEE("Impact")
}
enum class ExpansionEffect(val title:String){
    POWER("Weapon power"), TEMPO("Weapon efficiency"), MOBILITY("Movement"), REPAIR("Repair rate"), SIGNATURE("Signature tuning")
}
enum class SignatureEffect(val label:String){ RANGE("Projectile range"), CALIBER("Shell diameter"), CRITICAL("Critical multiplier"), DRONE_RADIUS("Drone diameter"), DRONE_POWER("Drone impact"), RAM_POWER("Ram impact"), FIRING("Firing rate") }
data class ExpansionSector(val id:Int,val title:String,val parent:Int?,val frame:TankEvolution?=null)
data class ExpansionNode(val id:String,val sector:Int,val path:String,val effect:ExpansionEffect,val price:Int,val name:String){
    val depth get()=path.length
}
object PassiveExpansion{
    const val MAX_OWNED=32768
    const val MAX_DEPTH=96
    const val MAX_GEMS=B.Permanent.Research.gemWalletLimit
    const val MAX_COUNT=B.Permanent.Research.effectiveRankLimit
    const val UNIVERSAL=0
    const val FRAME_BASE=8
    val sectorCount get()=FRAME_BASE+TankEvolution.entries.size
    fun family(frame:TankEvolution)=when{
        frame.melee->SpecializationFamily.MELEE
        frame.drones->SpecializationFamily.DRONE
        frame.heavyCannon->SpecializationFamily.CANNON
        frame.precisionCrit||frame.laser->SpecializationFamily.PRECISION
        BuildFilter.RAPID.matches(frame)->SpecializationFamily.RAPID
        frame.barrels>1->SpecializationFamily.MULTIBARREL
        else->SpecializationFamily.BASIC
    }
    fun familyId(frame:TankEvolution)=1+family(frame).ordinal
    fun frameId(frame:TankEvolution)=FRAME_BASE+frame.ordinal
    fun signature(family:SpecializationFamily)=when(family){
        SpecializationFamily.DRONE->SignatureEffect.DRONE_RADIUS
        SpecializationFamily.MELEE->SignatureEffect.RAM_POWER
        SpecializationFamily.CANNON->SignatureEffect.CALIBER
        SpecializationFamily.PRECISION->SignatureEffect.CRITICAL
        SpecializationFamily.RAPID->SignatureEffect.FIRING
        else->SignatureEffect.RANGE
    }
    fun signature(frame:TankEvolution)=when(frame){
        TankEvolution.DREADNOUGHT->SignatureEffect.DRONE_POWER
        TankEvolution.PRISM->SignatureEffect.RANGE
        TankEvolution.TEMPEST->SignatureEffect.FIRING
        else->signature(family(frame))
    }
    fun signatureForSector(id:Int):SignatureEffect?=sectors.getOrNull(id)?.let{it.frame?.let(::signature)?:SpecializationFamily.entries.getOrNull(id-1)?.let(::signature)}
    val sectors:List<ExpansionSector> by lazy{
        buildList{
            add(ExpansionSector(UNIVERSAL,"Core expansion",null))
            for(f in SpecializationFamily.entries)add(ExpansionSector(1+f.ordinal,f.title,UNIVERSAL))
            for(f in TankEvolution.entries)add(ExpansionSector(frameId(f),f.label,familyId(f),f))
        }
    }
    fun root(sector:Int)="$sector:"
    // Stable JVM String.hashCode, mixed with fixed constants. No random save state.
    private fun hash(id:String):Int{
        var h=id.hashCode() xor 0x2a97c4b1
        h=(h xor (h ushr 16))*0x45d9f3b
        h=(h xor (h ushr 16))*0x45d9f3b
        return (h xor (h ushr 16)) and Int.MAX_VALUE
    }
    private fun childCount(id:String)=3+hash(id)%2
    private fun title(effect:ExpansionEffect,sector:ExpansionSector):String{
        val family=sector.frame?.let(::family)?:SpecializationFamily.entries.getOrNull(sector.id-1)
        return when(effect){
            ExpansionEffect.POWER->when(family){
                SpecializationFamily.DRONE->"Drone impact";SpecializationFamily.MELEE->"Impact force"
                SpecializationFamily.CANNON->"Shell power";SpecializationFamily.PRECISION->"Precision damage"
                else->"Power core"
            }
            ExpansionEffect.TEMPO->when(family){
                SpecializationFamily.DRONE->"Replacement efficiency";SpecializationFamily.MELEE->"Shield efficiency"
                SpecializationFamily.CANNON->"Cannon cycling";else->"Firing efficiency"
            }
            ExpansionEffect.MOBILITY->"Vector drive"
            ExpansionEffect.REPAIR->"Repair matrix"
            ExpansionEffect.SIGNATURE->(sector.frame?.label?.plus(" ")?:"")+ (signatureForSector(sector.id)?.label?:"Signature tuning")
        }
    }
    fun node(id:String):ExpansionNode?{
        TankMastery.purchase(id)?.let{return it.expansionNode()}
        val parts=id.split(':');if(parts.size!=2)return null
        val sector=parts[0].toIntOrNull()?:return null
        val spec=sectors.getOrNull(sector)?:return null
        val path=parts[1]
        if(parts[0]!=sector.toString()||path.length>MAX_DEPTH)return null
        var parent=root(sector)
        for(c in path){if(c !in '0'..'3'||c-'0'>=childCount(parent))return null;parent+=c}
        // Rotate the effect mix across siblings. Each generated child is useful
        // for its family; no reload bonus for a Rammer or bullet-only bonus for a drone.
        val parentHash=hash(if(path.isEmpty())id else id.dropLast(1))
        val kinds=if(sector==UNIVERSAL)ExpansionEffect.entries.size-1 else ExpansionEffect.entries.size
        val effect=ExpansionEffect.entries[(parentHash%kinds+(path.lastOrNull()?.let{it-'0'}?:0))%kinds]
        val price=if(path.isEmpty())when{sector==UNIVERSAL->B.Permanent.Research.universalGate;sector<FRAME_BASE->B.Permanent.Research.familyGate;else->B.Permanent.Research.frameGate} else (B.Permanent.Research.basePrice+B.Permanent.Research.priceStep*path.length+path.length*path.length/B.Permanent.Research.quadraticDivisor).coerceAtMost(B.Permanent.Research.priceCap)
        return ExpansionNode(id,sector,path,effect,price,if(path.isEmpty())spec.title+" gateway" else title(effect,spec))
    }
    fun parent(n:ExpansionNode):String?=TankMastery.purchase(n.id)?.parent?:if(n.path.isNotEmpty())n.id.dropLast(1) else sectors[n.sector].parent?.let(::root)
    fun children(id:String):List<ExpansionNode>{
        if(TankMastery.purchase(id)!=null)return TankMastery.children(id)
        val n=node(id)?:return emptyList()
        if(n.depth>=MAX_DEPTH)return emptyList()
        return (0 until childCount(id)).mapNotNull{node(id+it)}
    }
    fun visibleChildren(id:String,owned:Set<String>)=if(id in owned)children(id) else emptyList()
    fun canBuy(id:String,owned:Set<String>,gems:Int,hasCore:Boolean):Boolean{
        val n=node(id)?:return false
        if(!hasCore||id in owned||owned.size>=MAX_OWNED||gems<n.price)return false
        return parent(n)?.let{it in owned}?:true
    }
    fun validOwnership(owned:Set<String>,hasCore:Boolean):Boolean{
        if(owned.size>MAX_OWNED||(!hasCore&&owned.any{it.startsWith("0:")}))return false
        return owned.all{id->
            val fitting=TankFitting.frame(id)
            if(fitting!=null)return@all TankFitting.parent(fitting,TankFitting.number(id,fitting)!!) in owned
            node(id)?.let{n->parent(n)?.let{it in owned||(n.sector!=UNIVERSAL&&n.path.isEmpty()&&it==root(UNIVERSAL))}?:true}?: (Techniques.purchase(id)?.let{Techniques.hasParent(it,owned)}==true)}
    }
    fun reward(difficulty:Difficulty,stage:Int,won:Boolean,left:Boolean)=
        if(won&&!left&&stage>=CoreRules.STAGE)B.Economy.DifficultyRewards[difficulty.ordinal].victoryGems else 0
    fun sectorOwned(owned:Set<String>,sector:Int)=owned.count{it.startsWith("$sector:")}
    fun frontier(owned:Set<String>,sector:Int):List<ExpansionNode>{
        val rootId=root(sector)
        if(rootId !in owned)return listOfNotNull(node(rootId))
        return owned.asSequence().filter{it.startsWith("$sector:")}.flatMap{children(it).asSequence()}
            .filter{it.id !in owned}.sortedWith(compareBy<ExpansionNode>{it.depth}.thenBy{it.id}).toList()
    }
    fun statCountLimit(sector:Int,effect:ExpansionEffect):Int {
        if(sector==UNIVERSAL)return GeneralProgress.MAX_EFFECTIVE
        val mastery=if(sector>=FRAME_BASE && effect in TankMastery.effects)TankMastery.MAX_RANK else 0
        val prestige=if(sector>=FRAME_BASE && effect==ExpansionEffect.POWER)B.Organic.prestigeCountCap else 0
        return MAX_COUNT+mastery+prestige
    }
    fun percent(count:Int,sector:Int,effect:ExpansionEffect=ExpansionEffect.POWER):Float{
        val ceiling=if(effect==ExpansionEffect.SIGNATURE)when{sector==UNIVERSAL->0f;sector<FRAME_BASE->B.Permanent.Research.familySignature;else->B.Permanent.Research.frameSignature} else when{sector==UNIVERSAL->B.Permanent.Research.universalEffect;sector<FRAME_BASE->B.Permanent.Research.familyEffect;else->B.Permanent.Research.frameEffect}
        val n=count.coerceIn(0,statCountLimit(sector,effect)).toFloat()
        return ceiling*n/(n+B.Permanent.Research.halfCount)
    }
}

/** Compact immutable, bounded run-start snapshot. The full graph never goes
 * over the multiplayer wire and cannot create an unbounded combat multiplier. */
class ExpansionProfile private constructor(private val counts:List<Int>, private val loadFlags:List<Int> = List(TankEvolution.entries.size){0}){
    fun choice(frame:TankEvolution) = loadFlags[frame.ordinal] and 3
    fun modeIndex(frame:TankEvolution)=when{
        loadFlags[frame.ordinal] and 8 != 0 -> 2
        alternate(frame) || (frame.barrels>1 && !frame.drones && loadFlags[frame.ordinal] and 4 != 0) -> 1
        else -> 0
    }
    fun withDroneCommand(frame:TankEvolution, command:Int):ExpansionProfile {
        require(frame.drones && command in 0..Techniques.MANUAL_COMMAND)
        return withWeaponCommand(frame, command)
    }
    internal fun withRamCommand(frame:TankEvolution, command:Int):ExpansionProfile {
        require(RamGeometry.weapon(frame)?.hasControl == true && command in 0..1)
        return withWeaponCommand(frame, command)
    }
    private fun withWeaponCommand(frame:TankEvolution, command:Int):ExpansionProfile {
        if(droneCommand(frame)==command)return this
        val updated=loadFlags.toMutableList()
        updated[frame.ordinal]=(updated[frame.ordinal] and 15) or (command shl 4)
        return ExpansionProfile(counts,updated)
    }
    internal fun withSelectedTechnique(frame: TankEvolution, current: ExpansionProfile): ExpansionProfile {
        val sector = PassiveExpansion.frameId(frame)
        if (ExpansionEffect.entries.none { count(sector, it) > 0 }) return this
        val at = BASE_BYTES + frame.ordinal
        val updatedCounts = counts.toMutableList()
        updatedCounts[at] = (counts[at] and 128) or current.techniqueRank(frame)
        val updatedFlags = loadFlags.toMutableList()
        updatedFlags[frame.ordinal] = (loadFlags[frame.ordinal] and 3.inv()) or current.choice(frame)
        return ExpansionProfile(updatedCounts, updatedFlags)
    }

    fun droneCommand(frame:TankEvolution) = loadFlags[frame.ordinal] ushr 4
    fun hasDroneCommands() = droneFrames.any { droneCommand(it) != 0 }
    fun cycling(frame:TankEvolution)=frame.barrels>1 && !frame.drones && modeIndex(frame)==1
    private val factors=Array(TankEvolution.entries.size){i->
        val frame=TankEvolution.entries[i]
        FloatArray(ExpansionEffect.entries.size){k->
            1f+listOf(PassiveExpansion.UNIVERSAL,PassiveExpansion.familyId(frame),PassiveExpansion.frameId(frame)).sumOf{sector->
                PassiveExpansion.percent(counts[sector*ExpansionEffect.entries.size+k],sector,ExpansionEffect.entries[k]).toDouble()
            }.toFloat()
        }
    }
    private val signatures=Array(TankEvolution.entries.size){i->
        val frame=TankEvolution.entries[i]
        val family=PassiveExpansion.familyId(frame);val exact=PassiveExpansion.frameId(frame)
        val f=PassiveExpansion.percent(count(family,ExpansionEffect.SIGNATURE),family,ExpansionEffect.SIGNATURE)
        val e=PassiveExpansion.percent(count(exact,ExpansionEffect.SIGNATURE),exact,ExpansionEffect.SIGNATURE)
        FloatArray(SignatureEffect.entries.size){k->
            1f+(if(PassiveExpansion.signature(PassiveExpansion.family(frame)).ordinal==k)f else 0f)+
                (if(PassiveExpansion.signature(frame).ordinal==k)e else 0f)
        }
    }
    private val fittingFactors=FloatArray(TankEvolution.entries.size){index->
        1f+PassiveExpansion.percent(counts[PRE_FITTING_BYTES+index],PassiveExpansion.FRAME_BASE+index,ExpansionEffect.SIGNATURE)
    }
    fun fittingFactor(frame:TankEvolution)=fittingFactors[frame.ordinal]
    fun hasFittings()=loadFlags.any{it!=0} || counts.subList(PRE_FITTING_BYTES,FITTING_BYTES).any{it>0}
    fun factor(frame:TankEvolution,effect:ExpansionEffect)=factors[frame.ordinal][effect.ordinal]
    fun signatureFactor(frame:TankEvolution,effect:SignatureEffect)=signatures[frame.ordinal][effect.ordinal]
    fun count(sector:Int,effect:ExpansionEffect)=counts[sector*ExpansionEffect.entries.size+effect.ordinal]
    fun techniqueRank(frame:TankEvolution)=counts[BASE_BYTES+frame.ordinal] and 127
    fun alternate(frame:TankEvolution)=counts[BASE_BYTES+frame.ordinal] and 128 != 0
    private val unlockedFrames=BooleanArray(TankEvolution.entries.size){ i ->
        val sector=PassiveExpansion.frameId(TankEvolution.entries[i])
        ExpansionEffect.entries.any { count(sector,it)>0 }
    }
    fun hasTank(frame:TankEvolution)=unlockedFrames[frame.ordinal]
    val critTraining get() = counts[ExpansionEffect.SIGNATURE.ordinal]
    fun droneModes(frame:TankEvolution) = if (frame.drones && hasTank(frame)) Techniques.ALL_MODES else droneModes()
    fun droneModes()=Techniques.ASSAULT or counts[BASE_BYTES+TankEvolution.entries.size]
    fun isEmpty()=counts.all{it==0}
    fun requiresCore()=counts.take(ExpansionEffect.entries.size).any{it>0}
    override fun equals(other:Any?)=other is ExpansionProfile&&counts==other.counts && loadFlags==other.loadFlags
    override fun hashCode()=31*counts.hashCode()+loadFlags.hashCode()
    fun write(buf:ByteBuffer,includeFittings:Boolean=true,includeCommands:Boolean=includeFittings){
        val start=buf.position()
        for(i in 0 until if(includeFittings)FITTING_BYTES else PRE_FITTING_BYTES)buf.put(counts[i].toByte())
        if(includeFittings) for(frame in TankEvolution.entries){
            val flags=loadFlags[frame.ordinal]
            for(bit in 0..3) if(flags and (1 shl bit)!=0){
                val i=flagIndex(frame,bit)
                buf.put(start+i,(counts[i] or 128).toByte())
            }
        }
        if(includeCommands) for(frame in droneFrames) buf.put(droneCommand(frame).toByte())
    }
    companion object{
        private val droneFrames=TankEvolution.entries.filter { it.drones } // Stable frame order.
        // These three counters have limits below 128. Older profiles have zero in their high bits.
        private fun flagIndex(frame:TankEvolution,bit:Int)=when(bit){
            0 -> PRE_FITTING_BYTES+frame.ordinal
            1 -> PassiveExpansion.frameId(frame)*ExpansionEffect.entries.size+ExpansionEffect.REPAIR.ordinal
            2 -> PassiveExpansion.frameId(frame)*ExpansionEffect.entries.size+ExpansionEffect.MOBILITY.ordinal
            else -> ExpansionEffect.entries.size+frame.ordinal // 33 high bits in the 35 family counters (max 69).
        }
        val BASE_BYTES get()=PassiveExpansion.sectorCount*ExpansionEffect.entries.size
        val PRE_FITTING_BYTES get()=BASE_BYTES+TankEvolution.entries.size+1
        val FITTING_BYTES get()=PRE_FITTING_BYTES+TankEvolution.entries.size
        val BYTES get()=FITTING_BYTES+droneFrames.size
        val EMPTY by lazy{ExpansionProfile(List(FITTING_BYTES){0})}
        fun fromOwned(owned:Set<String>,ranks:List<Int> = emptyList(), abilityEnabled:(TankEvolution)->Boolean={true}, prestigePower:(TankEvolution)->Int={0}, alternate:(TankEvolution)->Boolean={false}, loadFlags:(TankEvolution)->Int={0}, critTraining:Int=0, frameBonus: ((TankEvolution,ExpansionEffect)->Int)? = null):ExpansionProfile{
            val counts=IntArray(FITTING_BYTES)
            counts[ExpansionEffect.SIGNATURE.ordinal]=critTraining.coerceIn(0,95)
            // The account can own both historical frame bonuses and 69 personal ranks.
            // Keep the buckets separate so a gateway or bridge cannot consume a paid rank.
            val mastery=IntArray(BASE_BYTES)
            for(id in owned){
                val rank=TankMastery.purchase(id)
                if(rank!=null){
                    if(!rank.gate)mastery[rank.sector*ExpansionEffect.entries.size+rank.effect.ordinal]++
                    continue
                }
                val node=PassiveExpansion.node(id)?:continue
                val i=node.sector*ExpansionEffect.entries.size+node.effect.ordinal
                counts[i]=(counts[i]+1).coerceAtMost(PassiveExpansion.MAX_COUNT)
            }
            for(track in GeneralTrack.entries){val effect=track.effect?:continue;val i=effect.ordinal;counts[i]=(counts[i]+(ranks.getOrNull(track.ordinal)?:0).coerceIn(0,GeneralProgress.MAX_EFFECTIVE)).coerceAtMost(GeneralProgress.MAX_EFFECTIVE)}
            for(f in TankEvolution.entries){
                counts[PRE_FITTING_BYTES+f.ordinal]=TankFitting.rank(f,owned)
                counts[BASE_BYTES+f.ordinal]=(if(abilityEnabled(f))Techniques.rank(f,owned) else 0) or
                    (if(alternate(f) && PassiveExpansion.root(PassiveExpansion.frameId(f)) in owned) 128 else 0)
                if (frameBonus != null && PassiveExpansion.root(PassiveExpansion.frameId(f)) in owned) {
                    for (e in ExpansionEffect.entries) {
                        val i = PassiveExpansion.frameId(f) * ExpansionEffect.entries.size + e.ordinal
                        counts[i] = (counts[i] + frameBonus(f,e)).coerceAtMost(PassiveExpansion.MAX_COUNT) +
                            if(e==ExpansionEffect.POWER)prestigePower(f).coerceIn(0,B.Organic.prestigeCountCap) else 0
                    }
                }
            }
            for(i in mastery.indices)counts[i]+=mastery[i].coerceAtMost(TankMastery.MAX_RANK)
            counts[BASE_BYTES+TankEvolution.entries.size]=Techniques.modes(owned) and Techniques.ASSAULT.inv()
            return if(counts.all{it==0})EMPTY else ExpansionProfile(counts.toList(),TankEvolution.entries.map { if(PassiveExpansion.root(PassiveExpansion.frameId(it)) in owned) loadFlags(it) else 0 })
        }
        fun read(buf:ByteBuffer,legacy:Boolean=false,includeFittings:Boolean=true,includeCommands:Boolean=includeFittings && !legacy):ExpansionProfile{
            val counts=MutableList(FITTING_BYTES){i->if(legacy&&i>=BASE_BYTES || !includeFittings&&i>=PRE_FITTING_BYTES)0 else (buf.get().toInt() and 255)}
            val flags=TankEvolution.entries.map { frame ->
                var value=0
                if(includeFittings && !legacy) for(bit in 0..3){
                    val i=flagIndex(frame,bit)
                    value=value or ((counts[i] ushr 7) shl bit)
                    counts[i]=counts[i] and 127
                }
                value
            }.toMutableList()
            if(includeCommands) for(frame in droneFrames){
                val command=buf.get().toInt()
                require(command in 0..Techniques.MANUAL_COMMAND)
                flags[frame.ordinal]=flags[frame.ordinal] or (command shl 4)
            }
            require(counts.take(BASE_BYTES).withIndex().all{(i,n)->n<=PassiveExpansion.statCountLimit(i/ExpansionEffect.entries.size,ExpansionEffect.entries[i%ExpansionEffect.entries.size])})
            require(counts.take(BASE_BYTES).sum()-counts[ExpansionEffect.SIGNATURE.ordinal]<=PassiveExpansion.MAX_OWNED&&counts[ExpansionEffect.SIGNATURE.ordinal] in 0..95)
            fun unlocked(s:Int)=(0 until ExpansionEffect.entries.size).any{counts[s*ExpansionEffect.entries.size+it]>0}
            for(sector in PassiveExpansion.sectors)if(unlocked(sector.id))require(sector.parent?.let{it==PassiveExpansion.UNIVERSAL||unlocked(it)}?:true)
            for(f in TankEvolution.entries){val raw=counts[BASE_BYTES+f.ordinal];require((raw and 127) in 0..Techniques.MAX_RANK);if(raw>0 || (flags[f.ordinal] and 15)!=0)require(unlocked(PassiveExpansion.frameId(f)))}
            for(f in TankEvolution.entries){
                val fitting=counts[PRE_FITTING_BYTES+f.ordinal]
                require(fitting in 0..TankMastery.MAX_RANK && (fitting==0 || unlocked(PassiveExpansion.frameId(f))))
            }
            val modes=counts[PRE_FITTING_BYTES-1];require(modes and (Techniques.FOCUS or Techniques.GUARD).inv()==0)
            if(modes!=0)require(unlocked(Techniques.droneSector))
            return if(counts.all{it==0} && flags.all{it==0})EMPTY else ExpansionProfile(counts,flags)
        }
    }
}
