package com.jarvis.banglaai;

import java.util.Locale;

/** Match only explicit navigation labels, never message content or send actions. */
public final class FacebookMessageLabelPolicy {
    private FacebookMessageLabelPolicy() { }
    public static boolean matches(String value) {
        if (value == null) return false;
        String label = value.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (label.matches("(?:messenger|messages?|inbox)[, ]+[0-9]{1,3}\\s+(?:unread|new)(?: messages?)?")) return true;
        switch (label) {
            case "messenger": case "messages": case "message": case "inbox": case "chats":
            case "মেসেঞ্জার": case "মেসেজ": case "বার্তা": case "ইনবক্স":
            case "मैसेंजर": case "संदेश": return true;
            default: return false;
        }
    }
}
