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

    private static JarvisAccessibilityService connected;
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

    public static boolean playVisibleYouTubeResult(int position) {
        if (connected == null || position < 1 || position > 2) return false;
        connected.armYouTubeSearch("", position, false);
        return true;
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
        titles.sort(Comparator.comparingInt(node -> { Rect bounds = new Rect(); node.getBoundsInScreen(bounds); return bounds.top; }));
        ArrayList<AccessibilityNodeInfo> candidates = new ArrayList<>();
        for (AccessibilityNodeInfo title : titles) {
            AccessibilityNodeInfo node = title;
            for (int depth = 0; node != null && depth < 5; depth++, node = node.getParent()) {
                Rect bounds = new Rect();
                node.getBoundsInScreen(bounds);
                if (node.isClickable() && node.isEnabled() && bounds.height() > 0
                        && bounds.height() < getResources().getDisplayMetrics().heightPixels * 0.75
                        && !containsAdMarker(node, 0)) {
                    if (!candidates.contains(node)) candidates.add(node);
                    break;
                }
            }
        }
        return candidates.size() >= position ? candidates.get(position - 1) : null;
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
