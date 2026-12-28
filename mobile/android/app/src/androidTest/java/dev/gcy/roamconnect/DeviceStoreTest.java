package dev.gcy.roamconnect;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

/** Runs on an emulator with a dedicated store and no Google or Pi sign-in. */
public final class DeviceStoreTest extends Instrumentation {
    private static void check(boolean value, String test) {
        if (!value) throw new AssertionError(test);
    }

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        SharedPreferences prefs = getTargetContext().getSharedPreferences("console-test", Context.MODE_PRIVATE);
        Bundle result = new Bundle();
        int status = Activity.RESULT_CANCELED;
        try {
            String base = "https://radius.earendil.com/pi/lab/";
            prefs.edit().clear().putString("entry", base + "desktop").commit();
            DeviceStore store = new DeviceStore(prefs);
            check(!store.signedIn(), "first launch");
            store.login("google:101", "a@example.test");
            check(store.verified() && store.devices().size() == 1 && !prefs.contains("entry"), "upgrade");
            store.remember(PiLink.parse(base + "laptop?one-use=test#fake"), "Laptop");
            store.remember(PiLink.parse("https://radius.earendil.com/pi/join/private/fixture#roam-entry=/pi/lab/laptop"), "Notebook");
            store.remember(PiLink.parse("https://radius.earendil.com/pi/join/private/fixture"), "Transient");
            store.remember(PiLink.parse("https://work.example.test/_pi-roam/invite/#fixture"), "Direct");
            check(store.devices().size() == 3, "multiple devices, duplicate and transient invites");
            check(!prefs.getAll().toString().contains("fixture") && !prefs.getAll().toString().contains("one-use"), "permanent entries only");
            check(store.startup()==null,"manual by default");
            store.setStartup(store.find(base+"laptop"));
            store = new DeviceStore(prefs);
            check(store.startup()!=null && store.startup().link.url.equals(base+"laptop"),"cold start keeps only normal URL");
            check(!prefs.getAll().toString().contains("fixture"),"never retain any invitation secret");
            store.login(DeviceStore.LOCAL,"");
            check(store.startup()==null,"separate profiles");
            store.login("google:101","a@example.test");
            store.remember(PiLink.parse(base+"laptop"),"Notebook");
            check(store.startup()==store.find(base+"laptop"),"reconnect updates device");
            store.rename(store.find(base + "laptop"), "Personal");
            store = new DeviceStore(prefs);
            check(store.email().equals("a@example.test") && store.find(base + "laptop").name.equals("Personal"), "restore");
            store.logout();
            check(!store.signedIn() && store.devices().isEmpty(), "logout");
            store.login("google:102", "b@example.test");
            check(store.devices().isEmpty(), "isolated Google profile");
            store.remember(PiLink.parse(base + "laptop"), "Other account");
            store.logout();
            store.login(DeviceStore.LOCAL, "");
            check(store.local() && store.devices().isEmpty(), "local mode");
            store.logout();
            store.login("google:101", "a@example.test");
            check(store.devices().size() == 3 && store.find(base + "laptop").name.equals("Personal"), "account restored");
            check(store.startup()==null,"logout cancels auto connect");
            store.setStartup(store.find(base+"desktop"));
            store.remove(store.find(base + "desktop"));
            check(new DeviceStore(prefs).startup()==null,"removal cancels auto connect");
            check(new DeviceStore(prefs).devices().size() == 2, "remove");
            result.putString("stream", "DeviceStore tests passed");
            status = Activity.RESULT_OK;
        } catch (Throwable error) {
            result.putString("stream", error.toString());
        } finally {
            prefs.edit().clear().commit();
            finish(status, result);
        }
    }
}
