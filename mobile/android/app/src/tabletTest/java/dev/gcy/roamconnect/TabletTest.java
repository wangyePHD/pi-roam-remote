package dev.gcy.roamconnect;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.WebView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Emulator only. Fill a synthetic DOM, never request a host, scan a code or use a model. */
public final class TabletTest extends Instrumentation {
    private MainActivity host;
    private WebView web;
    private View toolbar;
    private Throwable failed;

    private interface Step { void run() throws Exception; }
    private void ui(Step step) throws Throwable {
        runOnMainSync(() -> {
            try { step.run(); } catch (Throwable error) { failed=error; }
        });
        if (failed != null) throw failed;
    }
    private Field field(String name) throws Exception {
        Field f=MainActivity.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
    private void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }
    @Override public void onStart() {
        int result = Activity.RESULT_CANCELED;
        Bundle out = new Bundle();
        try {
            host=(MainActivity)startActivitySync(new Intent(getTargetContext(), MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            CountDownLatch loaded = new CountDownLatch(1);
            ui(() -> {
                field("deviceName").set(host,"Offline fixture");
                Method page=MainActivity.class.getDeclaredMethod("addPage",boolean.class,boolean.class,PiLink.class);
                page.setAccessible(true);
                web=(WebView)page.invoke(host,false,false,null);
                field("web").set(host,web);
                toolbar=(View)field("toolbar").get(host);
                web.getSettings().setBlockNetworkLoads(true);
                web.setWebViewClient(new android.webkit.WebViewClient() {
                    @Override public void onPageFinished(WebView v, String url) { loaded.countDown(); }
                });
                web.loadDataWithBaseURL("https://example.invalid/","<textarea id='draft'>unsent</textarea>","text/html","UTF-8",null);
            });
            check(loaded.await(10,TimeUnit.SECONDS),"fixture load");
            ui(() -> {
                check(web.getTop()>=toolbar.getBottom() && toolbar.getHeight()>0,"no overlap");
                check(!web.getSettings().getAllowFileAccess() && !web.getSettings().getAllowContentAccess(),"WebView isolation");
                host.dispatchKeyEvent(new KeyEvent(0,0,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_F,0,
                        KeyEvent.META_CTRL_ON|KeyEvent.META_SHIFT_ON));
                check(toolbar.getVisibility()==View.GONE,"focus");
                host.onBackPressed();
                check(toolbar.getVisibility()==View.VISIBLE && field("web").get(host)==web,"back restores toolbar");
            });
            for (int r : new int[]{1,2,3,0}) {
                int before=web.getWidth();
                try (android.os.ParcelFileDescriptor fd=getUiAutomation().executeShellCommand("wm user-rotation lock "+r)) {
                    new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).read();
                }
                for (int i=0; i<40 && web.getWidth()==before; i++) Thread.sleep(100);
                waitForIdleSync();
                CountDownLatch read = new CountDownLatch(1);
                ui(() -> {
                    check(web.getWidth()!=before && !host.isDestroyed() && field("web").get(host)==web,"rotation " + r);
                    web.evaluateJavascript("document.getElementById('draft').value",value -> {
                        if ("\"unsent\"".equals(value)) read.countDown();
                    });
                });
                check(read.await(3,TimeUnit.SECONDS),"draft retained " + r);
            }
            out.putString("stream","Tablet tests passed: toolbar, focus, isolation, 4 rotations and draft retention");
            result=Activity.RESULT_OK;
        } catch (Throwable e) {
            out.putString("stream",android.util.Log.getStackTraceString(e));
        } finally {
            if(host!=null) runOnMainSync(host::finish);
            finish(result,out);
        }
    }
}
