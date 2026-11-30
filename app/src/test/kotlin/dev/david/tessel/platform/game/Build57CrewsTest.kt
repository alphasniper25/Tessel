package dev.david.tessel.platform.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.platform.store.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.UUID

@org.robolectric.annotation.Config(sdk=[35])
@RunWith(RobolectricTestRunner::class)
class Build57CrewsTest {
    @get:Rule val folder=TemporaryFolder()
    private fun cp(i:Int)=Checkpoint(Difficulty.NORMAL,i,1000,2,true,0).apply{ids[1]=1234;names[1]="Alex"}
    @Test fun importOnceFullSlotsRenameAndContinueExactSeat(){
        val dir=File(folder.root,"runs");val old=cp(4);File(folder.root,"coop.save").writeBytes(old.write())
        val s=CoopSave(dir){11};assertEquals(1,s.runs.value.size)
        for(i in 1..4){assertTrue(s.begin("Crew $i",if(i%2==0)"Online" else "Local"));check(s.write(cp(i)))}
        assertFalse(s.begin("Sixth","Online"))
        val back=CoopSave(dir);assertEquals(5,back.runs.value.size)
        val row=back.runs.value.first{it.name=="Returning Crew"};assertTrue(back.activate(row.checkpoint))
        check(back.rename(row.id,"Alpha / 🌙"));check(back.write(cp(7)))
        val last=CoopSave(dir);val same=last.runs.value.first{it.id==row.id}
        assertEquals("Alpha / 🌙",same.name);assertEquals(1234L,same.checkpoint.ids[1]);assertEquals(8,same.checkpoint.nextStage)
        assertFalse(last.remove(UUID.randomUUID()));check(last.remove(row.id));assertEquals(4,CoopSave(dir).runs.value.size)
    }
    @Test fun corruptEntryAndPartialWriteLeaveNeighborsIntact(){
        val dir=File(folder.root,"runs");val s=CoopSave(dir)
        repeat(2){check(s.begin("Room $it","Local"));check(s.write(cp(it+2)))}
        val bad=s.runs.value.first().id
        File(dir,"$bad.run").writeBytes(byteArrayOf(1,2))
        File(dir,"junk.run.new").writeText("partial")
        assertEquals(1,CoopSave(dir).runs.value.size);assertTrue(dir.list()!!.any{it.contains(".damaged-")})
    }
    @Test fun concurrentClaimsAndDurableWriteFailure(){
        val f=File(folder.root,"ledger.bin");val store=LedgerStore(f);val id=UUID.randomUUID()
        check(store.beginCampaign(id))
        repeat(3){check(store.grantStage(dev.david.tessel.core.stats.StageReceipt(id,it+1,dev.david.tessel.core.content.TankEvolution.TWIN,4,12,0),30))}
        val before=store.state.value.gold
        val pool=java.util.concurrent.Executors.newFixedThreadPool(4)
        try{
            val claims=(1..8).map{pool.submit<Boolean>{store.claimTask(dev.david.tessel.core.stats.TaskMetric.STAGES,false,30,0)}}
            assertEquals(1,claims.count{it.get()})
        }finally{pool.shutdown()}
        assertEquals(before+45,LedgerStore(f).state.value.gold)
        val parent=File(folder.root,"blocked").apply{writeText("not a directory")}
        val broken=LedgerStore(File(parent,"ledger.bin"))
        assertFalse(broken.beginCampaign(UUID.randomUUID()));assertEquals(0,broken.state.value.gold)
    }
    @Test fun sharingRequiresCurrentOpenHostRoom(){
        val room=dev.david.tessel.platform.net.LobbyState.Hosting("ABC234", emptyList())
        assertTrue(dev.david.tessel.platform.net.hostInvitation(room,false,"Local")!!.contains(room.code))
        assertNull(dev.david.tessel.platform.net.hostInvitation(room,true,"Local"))
        assertNull(dev.david.tessel.platform.net.hostInvitation(dev.david.tessel.platform.net.LobbyState.Idle,false,"Online"))
    }
    @Test fun duplicateLabelsRemainSeparateAndPrivate(){
        val ctx=ApplicationProvider.getApplicationContext<Context>()
        val prefs=ctx.getSharedPreferences("crews-test",0);prefs.edit().clear().commit()
        val a=LocalPlayers(prefs);val one=a.key(120,"run",1);val two=a.key(360,"run",2)
        a.met(one,"Alex");a.met(two,"Alex");assertNotEquals(one,two);assertTrue(a.people.value.none{it.saved})
        check(a.save(one,"Pilot"));a.block(two);a.met(two,"New name")
        val b=LocalPlayers(prefs);assertEquals("Pilot",b.people.value.first{it.key==one}.alias)
        assertTrue(b.people.value.first{it.key==two}.blocked);b.remove(one);assertTrue(b.people.value.none{it.key==one})
    }
}
