package com.jarvis.banglaai;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveEndpointPolicyTest {
    @Test public void permitsEncryptedAndPrivateLan() {
        assertTrue(LiveEndpointPolicy.allows("wss://example.org/v1/realtime"));
        assertTrue(LiveEndpointPolicy.allows("ws://192.168.1.15:8765/v1/realtime"));
        assertTrue(LiveEndpointPolicy.allows("ws://10.1.1.2:8765/v1/realtime"));
        assertTrue(LiveEndpointPolicy.allows("ws://172.31.1.2:8765/v1/realtime"));
    }
    @Test public void rejectsUnsafeOrSecretBearingUrls() {
        assertFalse(LiveEndpointPolicy.allows("ws://example.org/v1/realtime"));
        assertFalse(LiveEndpointPolicy.allows("ws://8.8.8.8:8765/v1/realtime"));
        assertFalse(LiveEndpointPolicy.allows("ws://172.32.1.2/v1/realtime"));
        assertFalse(LiveEndpointPolicy.allows("ws://127.0.0.1:8765/v1/realtime"));
        assertFalse(LiveEndpointPolicy.allows("wss://user:password@example.org/v1/realtime"));
        assertFalse(LiveEndpointPolicy.allows("wss://example.org/v1/realtime?key=secret"));
        assertFalse(LiveEndpointPolicy.allows("wss://example.org/v1/realtime#fragment"));
        assertFalse(LiveEndpointPolicy.allows(null));
    }
}
