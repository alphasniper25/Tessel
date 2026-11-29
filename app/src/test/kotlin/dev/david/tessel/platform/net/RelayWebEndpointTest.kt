package dev.david.tessel.platform.net

import org.junit.Assert.*
import org.junit.Test

class RelayWebEndpointTest{
    @Test fun httpsPathAndDebugHttpAreExplicit(){
        assertEquals("example.com" to 443,RelayTransport.endpoint("https://example.com/tessel"))
        assertEquals("193.77.186.236" to 80,RelayTransport.endpoint("http://193.77.186.236/tessel",true))
        assertNull(RelayTransport.endpoint("http://193.77.186.236/tessel"))
        assertNull(RelayTransport.endpoint("https://example.com/tessel?secret=1"))
        assertNull(RelayTransport.endpoint("https://user:pass@example.com/tessel"))
        assertEquals("example.com" to 8765,RelayTransport.endpoint("tls://example.com"))
    }
}
