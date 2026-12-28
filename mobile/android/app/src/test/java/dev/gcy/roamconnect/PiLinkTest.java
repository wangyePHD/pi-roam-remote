package dev.gcy.roamconnect;

import java.util.Objects;

public final class PiLinkTest {
    private static final String RADIUS = "https://radius.earendil.com";
    private static final String SERVER = RADIUS + "/pi/org/server";
    private static final String RELAY = RADIUS + "/pi/link/abc/secret?join=fake%2Fvalue";
    private static int cases;

    private static void check(String raw, String url, String entry) {
        PiLink link = PiLink.parse(raw);
        if (link == null || !url.equals(link.url) || !Objects.equals(entry, link.entry)) {
            throw new AssertionError(raw);
        }
        cases++;
    }

    private static void unchanged(String raw, String entry) { check(raw, raw, entry); }

    public static void main(String[] args) {
        for (String endpoint : new String[]{"/_pi-roam/invite/", "/_p4/invite/", "/_pi-roam/sign-in/link/"}) {
            String tail = endpoint + "sample?foo=%2F&bar=+%23#fake%2Bauth=abc";
            unchanged("https://pi.example:9443" + tail, "https://pi.example:9443/");
            unchanged(SERVER + tail, SERVER);
        }
        unchanged(SERVER + "/folder?x=1#view", SERVER);
        unchanged(SERVER, SERVER);
        unchanged(SERVER + "/_pi-roam/sign-in/link/test#roam-entry=/pi/other/server", SERVER);
        unchanged(RADIUS + "/pi/org/_pi-roam/invite/test#fake", null);
        String opaque = RADIUS + "/pi/other/opaque/demo";
        check(opaque + "#roam-entry=/pi/org/server", opaque, SERVER);
        check(opaque + "#roam-entry=/pi/org/server&secret", opaque, null);
        unchanged(RADIUS + "/pi/org%20name/Server-1/", RADIUS + "/pi/org%20name/Server-1");
        unchanged(RADIUS + "/pi/", null);
        for (String relay : new String[]{"link", "join", "invite", "LINK", "%6cink"}) {
            String url = RADIUS + "/pi/" + relay + "/abc/secret";
            unchanged(url, null);
            unchanged(url + "#session", null);
            check(url + "#roam-entry=/pi/org/server", url, SERVER);
        }
        check(RELAY + "#roam-entry=/pi/org%20name/Server%2D1", RELAY, RADIUS + "/pi/org%20name/Server%2D1");
        for (String bad : new String[]{"", "//invalid.example/pi/org/server", "https://invalid.example/pi/org/server",
                "/pi/org", "/pi//id", "/pi/org/id/other", "/pi/org/id?secret", "/pi/org/%2E%2E", "/pi/a%2Fb/c",
                "/pi/link/secret", "/pi/join/code", "/pi/invite/token", "/pi/org/id%23secret"}) {
            check(RELAY + "#roam-entry=" + bad, RELAY, null);
        }
        unchanged("https://pi.example/_p4/invite/test#roam-entry=/pi/no/change", "https://pi.example/");
        unchanged("https://radius.earendil.com.example/pi/link/abc/secret", "https://radius.earendil.com.example/");
        for (String bad : new String[]{"http://pi.example/", "file:///x", "https://user@pi.example/", "https:///", "not a URL"}) {
            if (PiLink.parse(bad) != null) throw new AssertionError(bad);
            cases++;
        }
        if (!PiLink.parse(SERVER).regularEntry()) throw new AssertionError("saved shell");
        for (String candidate : new String[]{SERVER+"?token=x", SERVER+"#auth=y",SERVER+"/_pi-roam/sign-in/link/x",
                RELAY, RELAY+"#roam-entry=/pi/x/y","https://example.rdtun.com/__grant?token=test",
                RADIUS+"/pi/%6aoin/demo", RADIUS+"/pi/link/demo", RADIUS+"/pi/forward/demo",
                RADIUS+"/pi/org/%0a", RADIUS+"/pi/org/test%2Fx", RADIUS+"/pi/open/demo",
                RADIUS+":444/pi/org/server","https://not-radius.example.test/"}) {
            PiLink parsed = PiLink.parse(candidate);
            if (parsed != null && parsed.regularEntry()) throw new AssertionError("unsafe startup: "+candidate);
            cases++;
        }
        String prefix = "pi-remote:open:Mac%20%E4%B9%A6%E6%88%BF\n";
        String grant = "https://studio.example.test/open?code=fixture%2B1#route=test";
        PiLink.Quick quick = PiLink.quick(prefix + grant);
        if (quick == null || !quick.name.equals("Mac 书房") || !grant.equals(quick.link.url)
                || !quick.link.entry.equals("https://studio.example.test/")) throw new AssertionError("quick");
        for (String invalid : new String[]{grant, prefix, prefix + "file:///test", prefix + "http://test.example/",
                prefix + "https://user@example.test/", "pi-remote:open:%ZZ\n" + grant}) {
            if (PiLink.quick(invalid) != null) throw new AssertionError("unexpected quick connection");
        }
        System.out.println("Quick-pair grant, display name and origin-only persistence passed");
        System.out.println(cases + " PiLink tests passed");
    }
}
