package dev.gcy.roamconnect;

import java.net.URI;
import java.net.URLDecoder;
import java.io.UnsupportedEncodingException;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only entry is suitable for the connection list. url belongs to this navigation. */
final class PiLink {
    private static final String ENTRY_HINT = "roam-entry=";
    private static final Pattern SERVER = Pattern.compile("/pi/([^/]+)/([^/]+)");
    final String url;
    final String entry;
    final String authority;
    final boolean radius;
    final String kind;

    // A quick code belongs to the scanner, not to the list of persistent addresses.
    static final class Quick {
        final PiLink link;
        final String name;

        private Quick(PiLink link, String name) {
            this.link = link;
            this.name = name;
        }
    }

    static Quick quick(String raw) {
        String prefix = "pi-remote:open:";
        if (raw == null || !raw.startsWith(prefix)) return null;
        int end = raw.indexOf('\n');
        if (end <= prefix.length()) return null;
        PiLink link = parse(raw.substring(end + 1));
        if (link == null) return null;
        try {
            String name = URLDecoder.decode(raw.substring(prefix.length(), end), "UTF-8").trim();
            if (name.isEmpty() || name.contains("\n") || name.contains("\r")) return null;
            return new Quick(link, name);
        } catch (IllegalArgumentException | UnsupportedEncodingException invalid) {
            return null;
        }
    }

    static PiLink parse(String text) {
        if (text == null) return null;
        try {
            URI uri = new URI(text.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || uri.getPort() > 65535 || uri.getPort() == 0) return null;
            return new PiLink(uri);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /** Only a canonical shell URL is eligible for unattended startup.
     * Never auto-open an arbitrary URL, __grant, invite or sign-in link. */
    boolean regularEntry() {
        return radius && authority.equals("radius.earendil.com") && url.equals(entry)
                && serverPath(URI.create(url).getRawPath(), true) != null;
    }

    private PiLink(URI uri) {
        authority = uri.getRawAuthority().toLowerCase(Locale.ROOT);
        String origin = "https://" + authority;
        radius = "radius.earendil.com".equalsIgnoreCase(uri.getHost());
        String fragment = uri.getRawFragment();
        String path = uri.getPath();
        boolean hinted = radius && !path.contains("/_pi-roam/sign-in/link/")
                && fragment != null && fragment.startsWith(ENTRY_HINT);
        if (radius) {
            String base = hinted ? serverPath(fragment.substring(ENTRY_HINT.length()), true)
                    : serverPath(uri.getRawPath(), false);
            if (hinted) fragment = null;
            entry = base == null ? null : origin + base;
        } else {
            entry = origin + "/";
        }
        url = "https:" + uri.getRawSchemeSpecificPart() + (fragment == null ? "" : "#" + fragment);
        if (hinted || path.contains("/_pi-roam/invite/") || path.contains("/_p4/invite/")
                || (radius && (path.startsWith("/pi/link/") || path.startsWith("/pi/join/")
                || path.startsWith("/pi/invite/")))) kind = "加入邀请";
        else if (path.contains("/_pi-roam/sign-in/link/")) kind = "登录我的 Pi";
        else kind = "连接 Pi";
    }

    // Validate decoded segments but keep their original percent escapes in the saved path.
    private static String serverPath(String raw, boolean exact) {
        Matcher match = SERVER.matcher(raw);
        if (!match.lookingAt() || (match.end() != raw.length() && (exact || raw.charAt(match.end()) != '/'))) {
            return null;
        }
        try {
            URI base = new URI(match.group());
            if (base.getRawQuery() != null || base.getRawFragment() != null || match.group().contains("&")) return null;
            Matcher parts = SERVER.matcher(base.getPath());
            if (!parts.matches() || !validPart(parts.group(1)) || !validPart(parts.group(2))) return null;
            String org = parts.group(1).toLowerCase(Locale.ROOT);
            if (org.equals("forward") || org.equals("open") || org.equals("__grant") || org.equals("link") || org.equals("join") || org.equals("invite")) return null;
            return match.group();
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private static boolean validPart(String value) {
        return !value.trim().isEmpty() && !value.contains("%") && !value.contains("&")
                && !value.matches(".*[\\p{Cntrl}].*") && !value.equals(".") && !value.equals("..") && !value.contains("\\")
                && !value.contains("?") && !value.contains("#") && !value.equals("_pi-roam") && !value.equals("_p4");
    }
}
