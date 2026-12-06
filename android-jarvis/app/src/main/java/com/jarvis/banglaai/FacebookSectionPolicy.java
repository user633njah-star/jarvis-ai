package com.jarvis.banglaai;

import java.util.Locale;

/** Only explicit navigation labels, not similar labels on posts or actions. */
public final class FacebookSectionPolicy {
    private FacebookSectionPolicy() { }
    public static boolean matches(String section, String value) {
        if (value == null) return false;
        String label = value.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if ("notifications".equals(section)) return label.matches("notifications?[, ]+[0-9]{1,3}\\s+(?:unread|new)(?: notifications?)?") || label.equals("notifications") || label.equals("notification") || label.equals("নোটিফিকেশন") || label.equals("सूचनाएं");
        if ("profile".equals(section)) return label.equals("your profile") || label.equals("my profile") || label.equals("আপনার প্রোফাইল") || label.equals("আমার প্রোফাইল");
        return false;
    }
}
