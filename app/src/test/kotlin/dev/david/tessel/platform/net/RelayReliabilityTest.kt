package dev.david.tessel.platform.net

import org.junit.Assert.*
import org.junit.Test

class RelayReliabilityTest{
    @Test fun creditIsPerRecipientAndNotReleasedByWrongAck(){
        val w=RelayWindow(3)
        val a=w.reserve(1,0)!!
        assertNotNull(w.reserve(1,0));assertNotNull(w.reserve(1,0))
        assertNull(w.reserve(1,0));assertNotNull(w.reserve(2,0))
        assertFalse(w.acknowledge(2,a));assertNull(w.reserve(1,0))
        assertTrue(w.acknowledge(1,a));assertNotNull(w.reserve(1,1))
        assertFalse(w.acknowledge(1,a))
        assertFalse(w.expired(11_999_999_999L));assertTrue(w.expired(12_000_000_000L))
        w.clear();assertFalse(w.expired(99_000_000_000L))
    }
    @Test fun noNetworkBlocksOnlineButPrivateRoutesMayBeProbed(){
        assertFalse(InternetReadiness.classify(false,false,false).canAttempt)
        assertEquals(InternetReadiness.CAPTIVE,InternetReadiness.classify(true,false,true))
        assertTrue(InternetReadiness.classify(true,false,false).canAttempt)
        assertEquals(InternetReadiness.READY,InternetReadiness.classify(true,true,false))
    }
    @Test fun errorsGiveSpecificSolutions(){
        assertTrue(RelayTransport.explain(java.net.UnknownHostException()).contains("DNS"))
        assertTrue(RelayTransport.explain(javax.net.ssl.SSLHandshakeException("bad")).contains("certificate"))
        assertTrue(RelayTransport.explain(java.net.ConnectException()).contains("port"))
        assertTrue(RelayTransport.explain(java.net.SocketTimeoutException()).contains("timed out"))
    }
}
