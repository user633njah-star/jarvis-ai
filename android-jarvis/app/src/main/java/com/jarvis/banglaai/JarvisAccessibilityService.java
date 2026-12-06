package com.jarvis.banglaai;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.LinkedHashSet;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

public class JarvisAccessibilityService extends AccessibilityService {

    private static volatile JarvisAccessibilityService connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String youtubeQuery;
    private int youtubePosition;
    private boolean requireSearchScreen;
    private long youtubeDeadline;
    private long youtubeRequestId;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = this;
    }

    /** Only arms a short-lived, user-requested action for YouTube search results. */
    public static boolean playFirstYouTubeResult(String query) {
        if (connected == null) return false;
        connected.armYouTubeSearch(query, 1, true);
        return true;
    }

    /** One explicit request acts on the currently visible YouTube list only. */
    public static String playVisibleYouTubeResult(int position) {
        JarvisAccessibilityService service = connected;
        if (position < 1 || position > 3) return "শুধু প্রথম, দ্বিতীয় বা তৃতীয় দৃশ্যমান ভিডিও বাছতে পারি।";
        if (service == null) return "ভিডিও বাছতে আগে নিওর Accessibility চালু করুন।";
        service.youtubeRequestId++;
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !"com.google.android.youtube".contentEquals(root.getPackageName()))
            return "আগে YouTube খুলে ভিডিওর তালিকায় যান।";
        AccessibilityNodeInfo target = service.visibleVideoTarget(root, position);
        if (target == null) return "চাওয়া নম্বরের দৃশ্যমান ভিডিওটি চিনতে পারিনি। তালিকায় স্ক্রল করে আবার বলুন, অথবা নিজে বেছে নিন।";
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ? "চাওয়া ভিডিওটি খোলার জন্য চাপ দিয়েছি।" : "ভিডিওটি খোলা যায়নি। নিজে বেছে নিন।";
    }

    public static boolean isConnected() { return connected != null; }

    public static boolean isFacebookVisible() {
        if (connected == null) return false;
        AccessibilityNodeInfo root = connected.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) return false;
        String pkg = root.getPackageName().toString();
        return "com.facebook.katana".equals(pkg) || "com.facebook.lite".equals(pkg);
    }

    /** Requires the actual Facebook window and one exact, visible, enabled navigation target. */
    public static String openFacebookMessages() {
        JarvisAccessibilityService service = connected;
        if (service == null) return "Facebook-এর মেসেজ অপশন খুলতে আগে নিওর Accessibility চালু করুন।";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) return "Facebook-এর স্ক্রিন পড়া যাচ্ছে না।";
        String pkg = root.getPackageName().toString();
        if (!"com.facebook.katana".equals(pkg) && !"com.facebook.lite".equals(pkg))
            return "আগে Facebook খুলে মেসেজ অপশন খুলতে বলুন।";
        ArrayList<AccessibilityNodeInfo> candidates = new ArrayList<>();
        service.collectFacebookMessageTargets(root, candidates, new int[]{0}, 0);
        if (candidates.size() != 1) return "Facebook-এর মেসেজ অপশনটি নির্দিষ্টভাবে চিনতে পারিনি। নিজে খুলুন অথবা Messenger খুলতে বলুন।";
        return candidates.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ? "Facebook-এর মেসেজ অপশন খোলার জন্য চাপ দিয়েছি।" : "মেসেজ অপশন খোলা যায়নি। নিজে খুলুন।";
    }

    public static String openFacebookSection(String section) {
        JarvisAccessibilityService service = connected;
        if (service == null) return "আগে নিওর Accessibility চালু করুন।";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) return "বর্তমান স্ক্রিন পড়া যাচ্ছে না।";
        String pkg = root.getPackageName().toString();
        if (!"com.facebook.katana".equals(pkg) && !"com.facebook.lite".equals(pkg)) return "আগে Facebook খুলুন, তারপর এই অপশন খুলতে বলুন।";
        if (!"notifications".equals(section) && !"profile".equals(section)) return "এই অপশনটি সমর্থিত নয়।";
        ArrayList<AccessibilityNodeInfo> targets = new ArrayList<>();
        service.collectFacebookSectionTargets(root, section, targets, new int[]{0}, 0);
        if (targets.size() != 1) return "Facebook-এর অপশনটি নিশ্চিতভাবে চিনতে পারিনি। নিজে খুলুন অথবা দৃশ্যমান বাটনের নাম বলুন।";
        return targets.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ? "Facebook-এর অপশনে চাপ দিয়েছি।" : "Facebook-এর অপশনে চাপ দেওয়া যায়নি।";
    }

    private void collectFacebookSectionTargets(AccessibilityNodeInfo node, String section, ArrayList<AccessibilityNodeInfo> targets, int[] visited, int depth) {
        if (node == null || depth > 30 || visited[0]++ >= 800 || !safeNode(node)) return;
        if (FacebookSectionPolicy.matches(section, nodeLabel(node))) {
            AccessibilityNodeInfo target = node;
            for (int i = 0; target != null && i < 4; i++, target = target.getParent()) {
                if (!safeNode(target)) break;
                if (target.isClickable()) {
                    Rect bounds = new Rect(); target.getBoundsInScreen(bounds);
                    if (bounds.width() > 0 && bounds.height() > 0 && bounds.height() < getResources().getDisplayMetrics().heightPixels * 0.4 && !targets.contains(target)) targets.add(target);
                    break;
                }
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) collectFacebookSectionTargets(node.getChild(i), section, targets, visited, depth + 1);
    }

    private void collectFacebookMessageTargets(AccessibilityNodeInfo node, ArrayList<AccessibilityNodeInfo> targets, int[] visited, int depth) {
        if (node == null || depth > 30 || visited[0]++ >= 800 || !safeNode(node)) return;
        if (FacebookMessageLabelPolicy.matches(nodeLabel(node))) {
            AccessibilityNodeInfo target = node;
            for (int i = 0; target != null && i < 4; i++, target = target.getParent()) {
                if (!safeNode(target)) break;
                if (target.isClickable()) {
                    Rect bounds = new Rect();
                    target.getBoundsInScreen(bounds);
                    if (bounds.width() > 0 && bounds.height() > 0 &&
                            bounds.height() < getResources().getDisplayMetrics().heightPixels * 0.4 && !targets.contains(target)) targets.add(target);
                    break;
                }
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) collectFacebookMessageTargets(node.getChild(i), targets, visited, depth + 1);
    }

    public static void cancelYouTubeAction() {
        if (connected != null) connected.youtubeRequestId++;
    }

    private void armYouTubeSearch(String query, int position, boolean requireSearch) {
        youtubeQuery = query == null ? "" : query.trim();
        youtubePosition = position;
        requireSearchScreen = requireSearch;
        youtubeDeadline = SystemClock.uptimeMillis() + (requireSearch ? 15000 : 2000);
        long id = ++youtubeRequestId;
        if (requireSearch) handler.postDelayed(() -> tryYouTubeResult(id), 700);
        else tryYouTubeResult(id);
    }

    private void tryYouTubeResult(long id) {
        if (id != youtubeRequestId) return;
        if (SystemClock.uptimeMillis() >= youtubeDeadline) {
            youtubeRequestId++;
            Toast.makeText(this, "চাওয়া ভিডিওটি চেনা যায়নি; YouTube থেকে নিজে নির্বাচন করুন", Toast.LENGTH_LONG).show();
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName() != null && "com.google.android.youtube".contentEquals(root.getPackageName())
                && (!requireSearchScreen || isExpectedSearchScreen(root, youtubeQuery))) {
            AccessibilityNodeInfo target = visibleVideoTarget(root, youtubePosition);
            if (target != null) {
                // One shot: clear before clicking and never repeat a failed click.
                youtubeRequestId++;
                if (!target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    Toast.makeText(this, "ভিডিও খোলা যায়নি; নিজে নির্বাচন করুন", Toast.LENGTH_LONG).show();
                }
                return;
            }
        }
        if (!requireSearchScreen) {
            youtubeRequestId++;
            Toast.makeText(this, "এই স্ক্রিনে চাওয়া ভিডিওটি চেনা যায়নি; নিজে নির্বাচন করুন", Toast.LENGTH_LONG).show();
        } else {
            handler.postDelayed(() -> tryYouTubeResult(id), 700);
        }
    }

    private boolean isExpectedSearchScreen(AccessibilityNodeInfo root, String expected) {
        // Do not act on the home feed or an unrelated app. The UI must expose a
        // YouTube search field showing the requested text (or a nonempty query for
        // the explicit 'first video on this screen' command).
        String[] ids = {"com.google.android.youtube:id/search_edit_text", "com.google.android.youtube:id/search_box_text"};
        for (String id : ids) {
            for (AccessibilityNodeInfo field : root.findAccessibilityNodeInfosByViewId(id)) {
                CharSequence value = field.getText();
                if (value == null || value.toString().trim().isEmpty()) continue;
                if (expected.isEmpty() || value.toString().trim().equalsIgnoreCase(expected)) return true;
            }
        }
        return false;
    }

    private AccessibilityNodeInfo visibleVideoTarget(AccessibilityNodeInfo root, int position) {
        ArrayList<AccessibilityNodeInfo> titles = new ArrayList<>(root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/video_title"));
        titles.removeIf(node -> !node.isVisibleToUser());
        ArrayList<AccessibilityNodeInfo> candidates = new ArrayList<>();
        for (AccessibilityNodeInfo title : titles) addVideoTarget(title, candidates);
        // Some YouTube versions expose a spoken card description instead of a title ID.
        // Only use this fallback if no title-ID candidates exist; never mix counting schemes.
        if (candidates.isEmpty()) collectVideoDescriptions(root, candidates, new int[]{0}, 0);
        candidates.sort(Comparator.comparingInt((AccessibilityNodeInfo node) -> { Rect b = new Rect(); node.getBoundsInScreen(b); return b.top; })
            .thenComparingInt(node -> { Rect b = new Rect(); node.getBoundsInScreen(b); return b.left; }));
        ArrayList<AccessibilityNodeInfo> distinct = new ArrayList<>();
        for (AccessibilityNodeInfo candidate : candidates) {
            Rect a = new Rect(); candidate.getBoundsInScreen(a);
            boolean duplicate = false;
            for (AccessibilityNodeInfo existing : distinct) {
                Rect b = new Rect(); existing.getBoundsInScreen(b);
                Rect intersection = new Rect(a);
                if (intersection.intersect(b)) {
                    long overlap = (long) intersection.width() * intersection.height();
                    long smaller = Math.min((long) a.width() * a.height(), (long) b.width() * b.height());
                    if (smaller > 0 && overlap * 5 >= smaller * 4) { duplicate = true; break; }
                }
            }
            if (!duplicate) distinct.add(candidate);
        }
        return distinct.size() >= position ? distinct.get(position - 1) : null;
    }

    private void addVideoTarget(AccessibilityNodeInfo source, ArrayList<AccessibilityNodeInfo> candidates) {
        if (source == null || !source.isVisibleToUser()) return;
        AccessibilityNodeInfo node = source;
        for (int depth = 0; node != null && depth < 6; depth++, node = node.getParent()) {
            Rect bounds = new Rect(); node.getBoundsInScreen(bounds);
            if (node.isClickable() && node.isEnabled() && node.isVisibleToUser() && bounds.width() > 0 && bounds.height() > 0
                    && bounds.height() < getResources().getDisplayMetrics().heightPixels * 0.75
                    && bounds.bottom > 0 && bounds.top < getResources().getDisplayMetrics().heightPixels
                    && !containsAdMarker(node, 0)) {
                if (!candidates.contains(node)) candidates.add(node);
                break;
            }
        }
    }

    private void collectVideoDescriptions(AccessibilityNodeInfo node, ArrayList<AccessibilityNodeInfo> candidates, int[] visited, int depth) {
        if (node == null || depth > 30 || visited[0]++ >= 800 || !node.isVisibleToUser()) return;
        CharSequence description = node.getContentDescription();
        if (description != null && YouTubeDescriptionPolicy.isVideoCard(description.toString())) addVideoTarget(node, candidates);
        for (int i = 0; i < node.getChildCount(); i++) collectVideoDescriptions(node.getChild(i), candidates, visited, depth + 1);
    }

    private boolean containsAdMarker(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 5) return false;
        String text = ((node.getText() == null ? "" : node.getText().toString()) + " " +
                (node.getContentDescription() == null ? "" : node.getContentDescription().toString())).toLowerCase(Locale.ROOT);
        if (text.contains("sponsored") || text.contains("বিজ্ঞাপন") || text.matches(".*\\bad\\b.*")) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            if (containsAdMarker(node.getChild(i), depth + 1)) return true;
        }
        return false;
    }

    private static class ScreenLabel {
        final String text;
        final Rect bounds;
        ScreenLabel(String text, Rect bounds) { this.text = text; this.bounds = bounds; }
    }

    /** Reads only on an explicit user command. Nothing is saved or sent to an AI service. */
    public static String readVisibleScreen() {
        JarvisAccessibilityService service = connected;
        if (service == null) return null;
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return "";
        ArrayList<ScreenLabel> labels = new ArrayList<>();
        service.collectVisibleLabels(root, labels, new int[]{0}, 0);
        labels.sort(Comparator.comparingInt((ScreenLabel label) -> label.bounds.top)
            .thenComparingInt(label -> label.bounds.left));
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        StringBuilder result = new StringBuilder();
        for (ScreenLabel label : labels) {
            if (!distinct.add(label.text)) continue;
            int available = 2500 - result.length();
            if (available <= 2) break;
            if (result.length() > 0) result.append(". ");
            result.append(label.text, 0, Math.min(label.text.length(), 2500 - result.length()));
        }
        return result.toString();
    }

    private void collectVisibleLabels(AccessibilityNodeInfo node, ArrayList<ScreenLabel> labels, int[] visited, int depth) {
        if (node == null || depth > 30 || visited[0]++ >= 800 || labels.size() >= 100) return;
        if (!node.isVisibleToUser() || node.isPassword() || node.isEditable()) return;
        CharSequence className = node.getClassName();
        if (className != null && className.toString().contains("EditText")) return;
        CharSequence text = node.getText();
        if ((text == null || text.length() == 0) && node.getChildCount() == 0) text = node.getContentDescription();
        if (text != null && text.length() > 0) {
            String value = text.subSequence(0, Math.min(text.length(), 500)).toString().replaceAll("\\s+", " ").trim();
            if (!value.isEmpty()) {
                Rect bounds = new Rect();
                node.getBoundsInScreen(bounds);
                labels.add(new ScreenLabel(value, bounds));
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) collectVisibleLabels(node.getChild(i), labels, visited, depth + 1);
    }

    private String soleButtonLabel;
    private String soleButtonPackage;
    private long soleButtonExpiry;

    private static String nodeLabel(AccessibilityNodeInfo node) {
        CharSequence text = node.getText();
        if (text == null || text.toString().trim().isEmpty()) text = node.getContentDescription();
        if (text == null || text.toString().trim().isEmpty()) return "";
        return text.toString().replaceAll("\\s+", " ").trim();
    }

    private static boolean safeNode(AccessibilityNodeInfo node) {
        if (node == null || !node.isVisibleToUser() || !node.isEnabled() || node.isEditable() || node.isPassword()) return false;
        CharSequence klass = node.getClassName();
        return klass == null || !klass.toString().contains("EditText");
    }

    private void collectButtons(AccessibilityNodeInfo node, ArrayList<AccessibilityNodeInfo> out, int[] visited, int depth) {
        if (node == null || depth > 30 || visited[0]++ >= 800 || out.size() >= 100) return;
        if (!safeNode(node)) return;
        String label = nodeLabel(node);
        CharSequence klass = node.getClassName();
        if (!label.isEmpty() && label.length() <= 180 && (node.isClickable() || (klass != null && klass.toString().contains("Button")))) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) collectButtons(node.getChild(i), out, visited, depth + 1);
    }

    /** Returns spoken text; screen contents remain local and only requested labels are read. */
    public static String describeScreen(String mode) {
        JarvisAccessibilityService service = connected;
        if (service == null) return "স্ক্রিন দেখতে আগে অ্যাক্সেসিবিলিটি সেটিংসে নিও চালু করুন।";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        service.soleButtonLabel = null;
        if (root == null) return "বর্তমান স্ক্রিন পড়া যাচ্ছে না।";
        if ("buttons".equals(mode)) {
            ArrayList<AccessibilityNodeInfo> nodes = new ArrayList<>();
            service.collectButtons(root, nodes, new int[]{0}, 0);
            LinkedHashSet<String> labels = new LinkedHashSet<>();
            for (AccessibilityNodeInfo node : nodes) labels.add(nodeLabel(node));
            if (labels.isEmpty()) return "এই স্ক্রিনে নামসহ কোনো দৃশ্যমান বাটন খুঁজে পাইনি।";
            if (labels.size() == 1 && nodes.size() == 1 && root.getPackageName() != null) {
                service.soleButtonLabel = labels.iterator().next();
                service.soleButtonPackage = root.getPackageName().toString();
                service.soleButtonExpiry = SystemClock.uptimeMillis() + 60000;
            }
            StringBuilder output = new StringBuilder("দৃশ্যমান বাটনগুলোর নাম: ");
            int count = 0;
            for (String label : labels) {
                if (count++ >= 12 || output.length() + label.length() > 1200) break;
                output.append(label).append("। ");
            }
            return output.append("কোন বাটন চাপতে হবে, নাম বলে নির্দেশ দিন।").toString();
        }
        if ("songs".equals(mode)) {
            if (root.getPackageName() == null || !"com.google.android.youtube".contentEquals(root.getPackageName()))
                return "এই অ্যাপে গানের নাম আলাদা করে চিনতে পারছি না। স্ক্রিনের লেখা পড়তে বলতে পারেন।";
            List<AccessibilityNodeInfo> titles = root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/video_title");
            LinkedHashSet<String> labels = new LinkedHashSet<>();
            for (AccessibilityNodeInfo node : titles) if (safeNode(node) && !nodeLabel(node).isEmpty()) labels.add(nodeLabel(node));
            if (labels.isEmpty()) return "দৃশ্যমান গানের নাম আলাদা করে চিনতে পারছি না। স্ক্রিনের লেখা পড়তে বলতে পারেন।";
            StringBuilder output = new StringBuilder("দৃশ্যমান ভিডিওর নাম: ");
            int count = 0;
            for (String label : labels) {
                if (count++ >= 10 || output.length() + label.length() > 1200) break;
                output.append(label).append("। ");
            }
            return output.toString();
        }
        String text = readVisibleScreen();
        return text == null || text.trim().isEmpty() ? "এই স্ক্রিনে পড়ার মতো দৃশ্যমান লেখা খুঁজে পাইনি।" : text;
    }

    public static String navigate(boolean home) {
        JarvisAccessibilityService service = connected;
        if (service == null) return "আগে অ্যাক্সেসিবিলিটি সেটিংসে নিও চালু করুন।";
        boolean success = service.performGlobalAction(home ? GLOBAL_ACTION_HOME : GLOBAL_ACTION_BACK);
        if (!success) return "স্ক্রিন বদলানো যায়নি।";
        return home ? "হোম স্ক্রিনে গিয়েছি।" : "আগের স্ক্রিনে গিয়েছি।";
    }

    private static String normalizeLabel(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static boolean riskyLabel(String text) {
        return normalizeLabel(text).matches(".*(delete|remove|send|pay|purchase|buy|confirm|submit|transfer|ডিলিট|মুছ|মুছে|পাঠা|পাঠান|প্রেরণ|পেমেন্ট|কিনুন|নিশ্চিত|भेज|हटाओ|खरीद|भुगतान).*" );
    }

    /** Exact, unique, visible label only; no coordinates or fuzzy guesses. */
    public static String clickVisibleButton(String requested) {
        JarvisAccessibilityService service = connected;
        if (service == null) return "বাটন চাপতে আগে অ্যাক্সেসিবিলিটি সেটিংসে নিও চালু করুন।";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return "বর্তমান স্ক্রিন খুঁজে পাইনি।";
        String label = requested == null ? "" : requested.trim();
        if (label.isEmpty()) {
            if (service.soleButtonLabel == null || SystemClock.uptimeMillis() > service.soleButtonExpiry || root.getPackageName() == null || !service.soleButtonPackage.contentEquals(root.getPackageName()))
                return "কোন বাটনটি বোঝাচ্ছেন বুঝতে পারছি না। বাটনের পুরো নাম বলুন।";
            label = service.soleButtonLabel;
        }
        service.soleButtonLabel = null;
        if (riskyLabel(label)) return "এই বাটনে চাপলে গুরুত্বপূর্ণ কাজ হতে পারে। নিরাপত্তার জন্য নিজে চাপুন।";
        ArrayList<AccessibilityNodeInfo> nodes = new ArrayList<>();
        service.collectButtons(root, nodes, new int[]{0}, 0);
        ArrayList<AccessibilityNodeInfo> matches = new ArrayList<>();
        for (AccessibilityNodeInfo node : nodes) if (normalizeLabel(nodeLabel(node)).equals(normalizeLabel(label))) matches.add(node);
        if (matches.size() != 1) return "বাটনটি অনন্যভাবে খুঁজে পাইনি। দৃশ্যমান বাটনের পুরো নাম বলুন।";
        AccessibilityNodeInfo target = matches.get(0);
        for (int depth = 0; target != null && depth < 4; depth++, target = target.getParent()) {
            if (!safeNode(target)) return "এই বাটন চাপা নিরাপদ নয়।";
            if (target.isClickable()) return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                ? label + " বাটনে চাপ দিয়েছি।" : "বাটনটি চাপা যায়নি।";
        }
        return "এই বাটনটি চাপার উপায় খুঁজে পাইনি।";
    }

    private void collectScrollable(AccessibilityNodeInfo node, ArrayList<AccessibilityNodeInfo> out, int[] visited, int depth) {
        if (node == null || depth > 30 || visited[0]++ >= 800 || !safeNode(node)) return;
        if (node.isScrollable()) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) collectScrollable(node.getChild(i), out, visited, depth + 1);
    }

    public static String scrollVisibleScreen(boolean down) {
        JarvisAccessibilityService service = connected;
        if (service == null) return "স্ক্রল করতে আগে অ্যাক্সেসিবিলিটি সেটিংসে নিও চালু করুন।";
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        service.soleButtonLabel = null;
        if (root == null) return "বর্তমান স্ক্রিন খুঁজে পাইনি।";
        ArrayList<AccessibilityNodeInfo> nodes = new ArrayList<>();
        service.collectScrollable(root, nodes, new int[]{0}, 0);
        nodes.sort((a, b) -> { Rect x = new Rect(), y = new Rect(); a.getBoundsInScreen(x); b.getBoundsInScreen(y); return Long.compare((long)y.width()*y.height(), (long)x.width()*x.height()); });
        for (AccessibilityNodeInfo node : nodes) {
            if (node.performAction(down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))
                return down ? "নিচে স্ক্রল করেছি।" : "উপরে স্ক্রল করেছি।";
        }
        return "এই স্ক্রিনে স্ক্রল করা যায়নি।";
    }

    public static volatile boolean pendingWhatsAppAutoSend = false;
    public static volatile boolean watchingUserScreen = false;
    public static volatile String lastObservedPkg = "";
    public static volatile String lastObservedQuery = "";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;

        // 1. Observe & Learn what user searches and opens when Watch Mode is ON
        if (watchingUserScreen) {
            CharSequence pkgCs = event.getPackageName();
            String pkg = pkgCs != null ? pkgCs.toString() : "";
            if (!pkg.isEmpty() && !pkg.equals("com.jarvis.banglaai") && !pkg.contains("systemui")) {
                lastObservedPkg = pkg;
                if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
                    List<CharSequence> texts = event.getText();
                    if (texts != null && !texts.isEmpty() && texts.get(0) != null) {
                        String typed = texts.get(0).toString().trim();
                        if (typed.length() >= 2) {
                            lastObservedQuery = typed;
                        }
                    }
                }
                MainActivity.notifyWatchedStepFromAccessibility(lastObservedPkg, lastObservedQuery);
            }
        }

        // 2. Auto-Click Send in WhatsApp when triggered by Jarvis
        if (!pendingWhatsAppAutoSend) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        String[] sendButtonIds = new String[]{
            "com.whatsapp:id/send",
            "com.whatsapp.w4b:id/send"
        };

        for (String viewId : sendButtonIds) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(viewId);
            if (nodes != null && !nodes.isEmpty()) {
                for (AccessibilityNodeInfo node : nodes) {
                    if (node.isClickable()) {
                        pendingWhatsAppAutoSend = false;
                        node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        return;
                    }
                }
            }
        }
    }

    @Override
    public void onInterrupt() {
        pendingWhatsAppAutoSend = false;
        youtubeRequestId++;
    }

    @Override
    public void onDestroy() {
        youtubeRequestId++;
        if (connected == this) connected = null;
        super.onDestroy();
    }
}
