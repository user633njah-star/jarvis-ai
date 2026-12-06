package com.jarvis.banglaai;
import org.junit.Test;
import static org.junit.Assert.*;
public class FacebookSectionPolicyTest {
    @Test public void exactNavigationOnly() {
        assertTrue(FacebookSectionPolicy.matches("notifications", "Notifications"));
        assertTrue(FacebookSectionPolicy.matches("notifications", "Notifications, 2 unread"));
        assertTrue(FacebookSectionPolicy.matches("profile", "Your Profile"));
        assertFalse(FacebookSectionPolicy.matches("profile", "Profile"));
        assertFalse(FacebookSectionPolicy.matches("profile", "John profile"));
        assertFalse(FacebookSectionPolicy.matches("notifications", "Turn on notifications"));
        assertFalse(FacebookSectionPolicy.matches("unknown", "Your Profile"));
    }
}
