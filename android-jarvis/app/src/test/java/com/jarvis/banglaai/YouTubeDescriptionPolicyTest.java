package com.jarvis.banglaai;
import org.junit.Test;
import static org.junit.Assert.*;
public class YouTubeDescriptionPolicyTest {
    @Test public void requiresVideoEvidenceAndRejectsAds() {
        assertTrue(YouTubeDescriptionPolicy.isVideoCard("Example song by singer 1,200 views 3 minutes 20 seconds"));
        assertTrue(YouTubeDescriptionPolicy.isVideoCard("গানের নাম শিল্পী ১০০ বার দেখা ৪ মিনিট"));
        assertFalse(YouTubeDescriptionPolicy.isVideoCard("Settings"));
        assertFalse(YouTubeDescriptionPolicy.isVideoCard("A comment has 123 views and was posted 3 minutes ago"));
        assertFalse(YouTubeDescriptionPolicy.isVideoCard("Sponsored song with 300 views and 2 minutes duration"));
        assertFalse(YouTubeDescriptionPolicy.isVideoCard("Music playlist 1,000 views 2 minutes"));
        assertFalse(YouTubeDescriptionPolicy.isVideoCard(null));
    }
}
