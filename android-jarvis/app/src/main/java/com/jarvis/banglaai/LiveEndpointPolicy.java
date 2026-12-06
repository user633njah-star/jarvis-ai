package com.jarvis.banglaai;

import java.net.URI;

/** No secrets in URLs; cleartext is restricted to numeric private IPv4 networks. */
public final class LiveEndpointPolicy {
    private LiveEndpointPolicy() { }
    public static boolean allows(String value) {
        try {
            URI uri = new URI(value == null ? "" : value.trim());
            if (uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getFragment() != null || uri.getHost() == null) return false;
            if ("wss".equalsIgnoreCase(uri.getScheme())) return true;
            if (!"ws".equalsIgnoreCase(uri.getScheme())) return false;
            String host = uri.getHost();
            if (!host.matches("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+")) return false;
            String[] parts = host.split("\\.");
            int a = Integer.parseInt(parts[0]), b = Integer.parseInt(parts[1]);
            for (String part : parts) if (Integer.parseInt(part) > 255) return false;
            return a == 10 || (a == 172 && b >= 16 && b <= 31) || (a == 192 && b == 168);
        } catch (Exception e) { return false; }
    }
}
