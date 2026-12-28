package dev.gcy.roamconnect;

import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;

/** Each profile owns an ordered list of permanent Pi entries, never the invitation URLs. */
final class DeviceStore {
    static final String LOCAL = "local";
    private final SharedPreferences prefs;
    private final List<Device> devices = new ArrayList<>();
    private String profile;

    static final class Device {
        final PiLink link;
        String name;
        long opened;

        Device(PiLink link, String name, long opened) {
            this.link = link;
            this.name = name;
            this.opened = opened;
        }
    }

    DeviceStore(SharedPreferences prefs) {
        this.prefs = prefs;
        profile = prefs.getString("profile", null);
        if (profile != null) load();
    }

    boolean signedIn() { return profile != null; }
    String email() { return prefs.getString("email", ""); }
    boolean verified() { return profile != null && profile.startsWith("google:"); }
    boolean local() { return LOCAL.equals(profile); }
    List<Device> devices() { return devices; }

    void login(String account, String email) {
        profile = account;
        prefs.edit().putString("profile", account).putString("email", email).apply();
        load();
    }

    void logout() {
        setStartup(null);
        profile = null;
        devices.clear();
        prefs.edit().remove("profile").remove("email").apply();
    }

    static String suggestedName(PiLink link) {
        if (link.entry == null) return "受邀设备";
        return link.radius ? Uri.parse(link.entry).getLastPathSegment() : Uri.parse(link.entry).getHost();
    }

    Device find(String entry) {
        for (Device device : devices) if (device.link.entry.equals(entry)) return device;
        return null;
    }

    void remember(PiLink link, String name) {
        if (link.entry == null) return;
        Device old = find(link.entry);
        if (old != null) devices.remove(old);
        devices.add(0, new Device(PiLink.parse(link.entry), name, System.currentTimeMillis()));
        save();
    }

    void rename(Device device, String name) {
        device.name = name;
        save();
    }

    Device startup() {
        if (profile == null) return null;
        Device saved = find(prefs.getString("startup:" + profile, null));
        return saved != null && saved.link.regularEntry() ? saved : null;
    }

    void setStartup(Device device) {
        if (profile == null) return;
        String key = "startup:" + profile;
        if (device == null) prefs.edit().remove(key).apply();
        else if (device.link.regularEntry() && devices.contains(device)) {
            prefs.edit().putString(key, device.link.entry).apply();
        }
    }

    void remove(Device device) {
        if (startup() == device) setStartup(null);
        devices.remove(device);
        save();
    }

    private void load() {
        devices.clear();
        try {
            JSONArray rows = new JSONArray(prefs.getString("devices:" + profile, "[]"));
            for (int i = 0; i < rows.length(); i++) {
                JSONArray row = rows.getJSONArray(i);
                PiLink link = PiLink.parse(row.getString(0));
                if (link != null && link.url.equals(link.entry)) {
                    devices.add(new Device(link, row.getString(1), row.getLong(2)));
                }
            }
        } catch (org.json.JSONException invalid) {
            // Skip unreadable records; the rest of the console stays usable.
        }
        PiLink previous = PiLink.parse(prefs.getString("entry", null));
        if (previous != null && previous.entry != null) {
            if (find(previous.entry) == null) devices.add(new Device(PiLink.parse(previous.entry), suggestedName(previous), 0));
            save();
        }
    }

    private void save() {
        JSONArray rows = new JSONArray();
        for (Device device : devices) {
            rows.put(new JSONArray().put(device.link.entry).put(device.name).put(device.opened));
        }
        prefs.edit().putString("devices:" + profile, rows.toString()).remove("entry").apply();
    }
}
