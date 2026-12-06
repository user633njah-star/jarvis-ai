package com.jarvis.banglaai;

import org.junit.Test;
import static org.junit.Assert.*;

public class FacebookMessageLabelPolicyTest {
    @Test public void acceptsOnlyNavigationLabels() {
        assertTrue(FacebookMessageLabelPolicy.matches(" Messenger "));
        assertTrue(FacebookMessageLabelPolicy.matches("Messages"));
        assertTrue(FacebookMessageLabelPolicy.matches("মেসেঞ্জার"));
        assertTrue(FacebookMessageLabelPolicy.matches("মেসেজ"));
        assertTrue(FacebookMessageLabelPolicy.matches("Messages, 3 unread"));
        assertFalse(FacebookMessageLabelPolicy.matches("Send message"));
        assertFalse(FacebookMessageLabelPolicy.matches("Delete message"));
        assertFalse(FacebookMessageLabelPolicy.matches("Reply to message"));
        assertFalse(FacebookMessageLabelPolicy.matches("Message Alice"));
        assertFalse(FacebookMessageLabelPolicy.matches(null));
    }
}
