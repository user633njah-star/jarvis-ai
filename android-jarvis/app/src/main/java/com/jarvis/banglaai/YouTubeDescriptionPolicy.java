package com.jarvis.banglaai;

import java.util.Locale;
import java.util.regex.Pattern;

/** Conservative fallback for accessible video cards when title view IDs change. */
public final class YouTubeDescriptionPolicy {
    private YouTubeDescriptionPolicy() { }
    private static final Pattern VIEWS = Pattern.compile("\\bviews?\\b|বার দেখা|ভিউ|दृश्य|व्यू");
    private static final Pattern DURATION = Pattern.compile("[0-9০-৯]{1,2}\\s*(?:hours?|minutes?|seconds?)\\b(?!\\s*ago)|[0-9০-৯]{1,2}\\s*(?:ঘণ্টা|মিনিট|সেকেন্ড|मिनट|सेकंड)|\\b[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?\\b");
    private static final Pattern UNSAFE = Pattern.compile("\\b(?:sponsored|advertisement|shorts|playlist)\\b|বিজ্ঞাপন|प्लेलिस्ट");
    public static boolean isVideoCard(String value) {
        if (value == null || value.length() < 24 || value.length() > 1000) return false;
        String label = value.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return VIEWS.matcher(label).find() && DURATION.matcher(label).find() && !UNSAFE.matcher(label).find();
    }
}
