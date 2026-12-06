package com.jarvis.banglaai;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

public class JarvisAccessibilityService extends AccessibilityService {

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
    }
}
