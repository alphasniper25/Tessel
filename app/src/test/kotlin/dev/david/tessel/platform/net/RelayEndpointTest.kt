package dev.david.tessel.platform.net
import org.junit.Assert.*
import org.junit.Test
class RelayEndpointTest{
    @Test fun onlyTlsEndpointsAreAccepted(){
        assertEquals("test.example" to 8765,RelayTransport.endpoint("tls://test.example:8765"))
        assertEquals("test.example" to 8765,RelayTransport.endpoint("tls://test.example"))
        assertNull(RelayTransport.endpoint("http://test.example:8765"))
        assertNull(RelayTransport.endpoint("tls://user:pass@test.example"))
        assertNull(RelayTransport.endpoint("tls://test.example/path"))
        assertNull(RelayTransport.endpoint("tls://test.example:99999"))
        assertNull(RelayTransport.endpoint("tls://test.example?secret=1"))
    }
}
