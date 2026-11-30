import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.sim.*
import kotlin.math.abs
private var checks = 0
private fun pass(label: String, test: () -> Unit) { test(); checks++; println("PASS $checks: $label") }
private fun world(mask: Int = 0): World = World(seed = 127).also { it.players.missionMask[0] = mask; it.players.coins[0] = 100000000 }
fun main() {
    pass("legacy masks cannot restrict new upgrade offers") {
        for(f in TankEvolution.entries){
            val w=world();w.devSetFrame(f)
            val before=AbilityShopData.capture(w,0,PlayerState()).caps
            w.players.missionMask[0]=UpgradeOffers.LEGACY_MASK
            check(before.contentEquals(AbilityShopData.capture(w,0,PlayerState()).caps))
        }
    }
    pass("checkpoint keeps per-player unlock mask and starting character") {
        val w=world(UpgradeOffers.LEGACY_MASK); w.players.chooseCharacter(0,CharacterDef.RAM,w.difficulty.bonusHp)
        val cp=checkNotNull(Checkpoint.read(w.capture().write())); val restored=World(seed=9); restored.restore(cp,9){true}
        check(restored.players.missionMask[0]==UpgradeOffers.LEGACY_MASK); check(restored.players.character[0]==CharacterDef.RAM)
    }
    pass("lobby requires host and every joined player, supports 8 players") {
        val lobby=LobbyReady(); lobby.reset(); val seats=(0 until MAX_PLAYERS).toList(); check(!lobby.allReady(listOf(0)))
        val epoch=lobby.revision; for(p in seats.dropLast(1)) check(lobby.set(p,epoch,LobbyChoice(ready=true)))
        check(!lobby.allReady(seats)); check(lobby.set(seats.last(),epoch,LobbyChoice(ready=true))); check(lobby.allReady(seats))
        lobby.set(0,epoch,LobbyChoice(ready=false)); check(!lobby.allReady(seats))
    }
    pass("membership change invalidates every ready flag and rejects stale packets") {
        val lobby=LobbyReady(); val epoch=lobby.revision; lobby.set(0,epoch,LobbyChoice(CharacterDef.RAM,3,true)); lobby.set(3,epoch,LobbyChoice(CharacterDef.VANGUARD,1,true)); check(lobby.allReady(listOf(0,3)))
        lobby.rosterChanged(); check(!lobby.allReady(listOf(0,3))); check(!lobby.set(3,epoch,LobbyChoice(ready=true))); check(lobby.get(0).character==CharacterDef.RAM); check(lobby.get(3).missionMask==1)
    }
    pass("wire roundtrip preserves character, unlocks, readiness and recipient seat; rejects corrupt messages") {
        val lobby=LobbyReady(); val epoch=lobby.revision; val choice=LobbyChoice(CharacterDef.STRIKER,UpgradeOffers.LEGACY_MASK,true); lobby.set(5,epoch,choice)
        val bytes=Wire.lobbyChoice(epoch,choice); check(Wire.readLobbyChoice(bytes)==(epoch to choice)); check(Wire.readLobbyChoice(bytes.copyOf(13))==null)
        val status=lobby.status(listOf(0,5),5); val encoded=Wire.lobbyStatus(status); check(Wire.readLobbyStatus(encoded)==status); check(status.self==1); check(Wire.readLobbyStatus(encoded.copyOf(9))==null)
    }
    pass("shop ready and rematch actions cannot authorize the wrong phase; rematch requires both players") {
        val w=World(seed=19); w.reset(2,19); val h=HostSession(w){_,_,_->true}; h.connect(1)
        h.receive(1,Wire.action(Wire.RESTART,15),0); check(h.ready==0)
        h.receive(1,Wire.action(Wire.READY),0); check(h.ready==0)
        w.adopt(1,1,Phase.OVER,1,2,Difficulty.NORMAL,-1,0f)
        h.receive(1,Wire.action(Wire.READY),0); check(h.ready==0)
        h.receive(1,Wire.action(Wire.RESTART,1),0); check(!h.allRematchReady()); check(h.rematchMasks[1]==1)
        h.markRematchReady(0,15); check(h.allRematchReady()); check(h.rematchMasks[0]==15)
        h.disconnect(1); check(!h.allRematchReady()); h.connect(1); check(!h.allRematchReady())
    }
    pass("final uncapped mission card remains available even when its rarity was not rolled") {
        val w=world(8); for(u in 0 until Upgrades.count) w.players.levels[0][u]=Upgrades.of(u).maxLevel
        w.players.levels[0][Upgrades.CORE_BREAKER]=0
        repeat(30) { w.shop.open(w); check(w.shop.item(0,0)==Upgrades.CORE_BREAKER); check(w.shop.rarity(0,0)==CardRarity.LEGENDARY); check(w.shop.item(0,1)==-1) }
    }
    println("$checks targeted checks passed")
}
