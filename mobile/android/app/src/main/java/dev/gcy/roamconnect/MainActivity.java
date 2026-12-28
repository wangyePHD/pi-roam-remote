package dev.gcy.roamconnect;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.app.Dialog;
import android.webkit.WebStorage;
import android.graphics.drawable.ColorDrawable;
import android.text.InputFilter;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Space;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.util.ArrayList;
import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public final class MainActivity extends Activity {
    private static final int SCAN = 1, UPLOAD = 2, GOOGLE = 3;
    private ValueCallback<Uri[]> pendingFiles;
    private static final int NAVY = 0xff081426, PANEL = 0xff10243b, MINT = 0xff53e4c0;
    private static final int WHITE = 0xfff0f7ff, MUTED = 0xffa4bad0;
    private DeviceStore store;
    private String deviceName;
    private String connectionStatus;
    private boolean quickConnection;
    private PiLink regular;
    private boolean authorizing;
    private Dialog sheet;
    private FrameLayout root;
    private WebView web, popup;
    private boolean pad;
    private LinearLayout toolbar;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new DeviceStore(getSharedPreferences("connections", MODE_PRIVATE));
        pad = "dev.wangye.piremote.pad".equals(getPackageName());
        if ((pad || "dev.wangye.piremote.mobile".equals(getPackageName())) && !getPreferences(MODE_PRIVATE).getBoolean("started",false)) {
            if (!store.signedIn()) store.login(DeviceStore.LOCAL, "");
            getPreferences(MODE_PRIVATE).edit().putBoolean("started",true).apply();
        }
        root = new FrameLayout(this);
        if (pad) root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> layoutSheet());
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(edges.left, edges.top, edges.right, edges.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        setContentView(root);
        if (store.signedIn() && !store.local() && !GoogleLogin.present(this, store.email())) logout();
        else {
            DeviceStore.Device start = state == null && Intent.ACTION_MAIN.equals(getIntent().getAction())
                    ? store.startup() : null;
            if (start != null) open(start.link, start.name);
            else home();
        }
    }

    private void home() {
        closeSheet();
        closeWeb();
        root.removeAllViews();
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff102f43, NAVY, 0xff081221}));
        if (pad && store.signedIn()) {
            root.addView(new PadHome());
            return;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll);
        LinearLayout outer = column();
        outer.setGravity(Gravity.CENTER_HORIZONTAL | (store.signedIn() ? Gravity.TOP : Gravity.CENTER_VERTICAL));
        outer.setPadding(dp(20), dp(24), dp(20), dp(28));
        scroll.addView(outer, MATCH_PARENT, WRAP_CONTENT);
        LinearLayout content = column();
        outer.addView(content, MATCH_PARENT, WRAP_CONTENT);
        outer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int width = Math.min(dp(560), r - l - dp(40));
            if (width > 0 && width != content.getLayoutParams().width) {
                content.setLayoutParams(new LinearLayout.LayoutParams(width, WRAP_CONTENT));
            }
        });
        if (store.signedIn()) dashboard(content);
        else welcome(content);
    }

    /** Reflow only the local console. The browser and dialogs never belong to this view. */
    private final class PadHome extends LinearLayout {
        private DeviceStore.Device selected = store.devices().isEmpty() ? null : store.devices().get(0);
        private int previousRail = -1;
        private final ArrayList<View> items = new ArrayList<>();
        private LinearLayout details;

        PadHome() { super(MainActivity.this); }

        @Override protected void onMeasure(int w, int h) {
            int width = Math.round(MeasureSpec.getSize(w) / getResources().getDisplayMetrics().density);
            int rail = PadLayout.rail(width);
            if (previousRail != rail) {
                previousRail = rail;
                removeAllViews();
                items.clear();
                if (rail > 0) wide(rail);
                else compact();
            }
            super.onMeasure(w,h);
        }

        private LinearLayout brand(boolean small) {
            LinearLayout line = row();
            line.addView(logo(34));
            line.addView(label("  Pi Remote", 19, WHITE, true), weight());
            if (small) line.addView(action("设置", Color.TRANSPARENT, MINT, v -> accountSheet()));
            else {
                TextView badge = centered("PAD", 11, MINT, true);
                badge.setBackground(round(0xff153f45, 8));
                badge.setLetterSpacing(.1f);
                line.addView(badge,dp(48),dp(26));
            }
            return line;
        }

        private void compact() {
            ScrollView scroll = new ScrollView(getContext());
            addView(scroll, MATCH_PARENT, MATCH_PARENT);
            LinearLayout page = column();
            page.setPadding(dp(20),dp(14),dp(20),dp(22));
            scroll.addView(page, MATCH_PARENT, WRAP_CONTENT);
            page.addView(brand(true));
            if (store.devices().isEmpty()) pairing(page);
            else {
                add(page,label("我的电脑",22,WHITE,true),22);
                for (DeviceStore.Device d : store.devices()) add(page,device(d,false),10);
                connectActions(page);
            }
        }

        private void wide(int width) {
            LinearLayout rail = column();
            rail.setBackgroundColor(0xff091626);
            rail.setPadding(dp(18),dp(24),dp(18),dp(12));
            addView(rail,dp(width),MATCH_PARENT);
            rail.addView(brand(false));
            LinearLayout header = row();
            header.addView(label("我的电脑  ·  " + store.devices().size(),14,MUTED,true),weight());
            header.addView(action("＋ 添加",Color.TRANSPARENT,MINT,v -> {
                if (selected == null) addDevice();
                else select(null);
            }));
            add(rail,header,22);
            ScrollView scroll = new ScrollView(getContext());
            rail.addView(scroll,new LayoutParams(MATCH_PARENT,0,1));
            LinearLayout list = column();
            scroll.addView(list,MATCH_PARENT,WRAP_CONTENT);
            if (store.devices().isEmpty()) {
                LinearLayout empty = panel();
                empty.addView(label("尚未添加电脑",15,WHITE,true));
                add(empty,label("连接后，常用电脑会保存在这里。",13,MUTED,false),6);
                add(list,empty,8);
            }
            for (DeviceStore.Device d : store.devices()) {
                View item = device(d,true);
                items.add(item);
                add(list,item,8);
            }
            LinearLayout footer = row();
            TextView profile = label(store.local() ? "本机模式" : store.email(),13,MUTED,false);
            profile.setSingleLine(); profile.setEllipsize(TextUtils.TruncateAt.END);
            footer.addView(profile,weight());
            footer.addView(action("设置",Color.TRANSPARENT,MINT,v -> accountSheet()));
            add(rail,footer,8);
            View divider = new View(getContext());
            divider.setBackgroundColor(0xff25364c);
            addView(divider,dp(1),MATCH_PARENT);
            ScrollView right = new ScrollView(getContext());
            right.setFillViewport(true);
            addView(right,new LayoutParams(0,MATCH_PARENT,1));
            LinearLayout center = column();
            center.setGravity(Gravity.CENTER);
            center.setPadding(dp(30),dp(24),dp(30),dp(24));
            right.addView(center,MATCH_PARENT,WRAP_CONTENT);
            details = column();
            center.addView(details,MATCH_PARENT,WRAP_CONTENT);
            center.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
                int limit = Math.min(dp(520),r-l-dp(60));
                if (limit > 0 && details.getLayoutParams().width != limit)
                    details.setLayoutParams(new LayoutParams(limit,WRAP_CONTENT));
            });
            select(selected);
        }

        private LinearLayout device(DeviceStore.Device d, boolean wide) {
            LinearLayout line = row();
            line.setFocusable(true);
            line.setPadding(dp(12),dp(13),dp(8),dp(13));
            line.setBackground(round(PANEL,14));
            line.addView(new ConsoleArt(getContext(),ConsoleArt.Kind.MONITOR,MINT),dp(29),dp(29));
            LinearLayout words = column();
            words.setPadding(dp(10),0,dp(4),0);
            TextView name = label(d.name,16,WHITE,true);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(name);
            add(words,label(store.startup()==d ? "启动时自动连接" : lastOpened(d.opened),12,MUTED,false),3);
            line.addView(words,weight());
            if (!wide) {
                Button more = action("•••",Color.TRANSPARENT,MUTED,v -> deviceSheet(d));
                more.setContentDescription("管理 " + d.name);
                line.addView(more,dp(52),dp(48));
            }
            line.setOnClickListener(v -> { if (wide) select(d); else open(d.link,d.name); });
            return line;
        }

        private void select(DeviceStore.Device d) {
            selected = d;
            for (int i=0; i<items.size(); i++) {
                boolean active = store.devices().get(i)==d;
                GradientDrawable bg = round(active ? 0xff143c47 : PANEL,14);
                if (active) bg.setStroke(dp(1),0xff36827d);
                items.get(i).setSelected(active);
                items.get(i).setBackground(bg);
            }
            details.removeAllViews();
            if (d == null) { pairing(details); return; }
            details.addView(label("远程工作区",14,MINT,true));
            add(details,label(d.name,30,WHITE,true),10);
            add(details,label(d.link.authority,15,MUTED,false),4);
            LinearLayout card = panel();
            card.addView(label(d.link.radius ? "通过 Radius 连接" : "通过 HTTPS 连接",17,WHITE,true));
            add(card,label("请保持电脑联网并运行 Pi Roam。连接后可查看项目、继续已有会话。",14,MUTED,false),7);
            add(card,action("连接电脑   ↗",MINT,NAVY,v -> open(d.link,d.name)),20);
            add(details,card,26);
            LinearLayout buttons = row();
            buttons.addView(action("管理设备",Color.TRANSPARENT,MINT,v -> deviceSheet(d)),weight());
            buttons.addView(action("重新扫码",Color.TRANSPARENT,MINT,v -> scan()),weight());
            add(details,buttons,12);
            add(details,centered("外接键盘   ·   Ctrl + Shift + F  切换专注模式",13,MUTED,false),24);
        }

        private void pairing(LinearLayout body) {
            body.addView(new ConsoleArt(getContext(),ConsoleArt.Kind.NETWORK,MINT),MATCH_PARENT,dp(164));
            add(body,centered("连接你的电脑",27,WHITE,true),10);
            add(body,centered("在平板上查看项目，继续和 Agent 对话。",15,MUTED,false),6);
            add(body,label("在 Mac 上点 Pi Roam 左下角二维码，扫描「常用设备」入口，在本机登录同一个 Radius 账号。",15,WHITE,false),24);
            connectActions(body);
            add(body,centered("常用设备只需保存一次地址，手机和平板分别登录。",13,MUTED,false),14);
        }

        private void connectActions(LinearLayout body) {
            add(body,action("扫描二维码",MINT,NAVY,v -> scan()),22);
            add(body,action("填写链接",0xff19374d,WHITE,v -> linkSheet()),10);
        }
    }

    private ImageView logo(int size) {
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.pi_roam);
        logo.setBackground(round(Color.WHITE, size / 4));
        logo.setClipToOutline(true);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return logo;
    }

    private void welcome(LinearLayout page) {
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.addView(logo(60));
        add(page, centered(getString(R.string.app_name), 28, WHITE, true), 12);
        add(page, centered("随时连接你的电脑与 Agent", 15, MUTED, false), 6);
        page.addView(new ConsoleArt(this, ConsoleArt.Kind.NETWORK, MINT), MATCH_PARENT, dp(219));
        if (authorizing) {
            add(page, centered("正在验证 Google 账号…", 16, MINT, false), 16);
            return;
        }
        LinearLayout google = row();
        google.setGravity(Gravity.CENTER);
        google.setBackground(round(WHITE, 16));
        google.setMinimumHeight(dp(54));
        google.addView(new ConsoleArt(this, ConsoleArt.Kind.GOOGLE, NAVY), dp(23), dp(23));
        google.addView(label("   使用 Google 账号登录", 16, NAVY, true));
        google.setOnClickListener(v -> chooseAccount());
        add(page, google, 12);
        add(page, action("仅在本机使用", 0xff173048, MINT, v -> login(DeviceStore.LOCAL, "")), 12);
        add(page, centered("设备列表按账号保存在本机。连接电脑时仍需 Pi 授权。", 12, MUTED, false), 22);
    }

    private void chooseAccount() {
        if (!GoogleLogin.available(this)) { googleUnavailable(null); return; }
        try {
            startActivityForResult(GoogleLogin.choose(), GOOGLE);
        } catch (ActivityNotFoundException | SecurityException e) {
            googleUnavailable(null);
        }
    }

    private void googleUnavailable(String email) {
        authorizing = false;
        home();
        AlertDialog.Builder alert = new AlertDialog.Builder(this).setTitle("暂时无法验证 Google 账号")
                .setNegativeButton("取消", null);
        if (email != null) {
            alert.setMessage("可以使用设备上已添加的 " + email + " 管理本机设备。此模式未通过 Google 在线验证，不会同步到其他设备。")
                 .setPositiveButton("使用系统账号", (d, i) -> login("android:" + email.toLowerCase(Locale.ROOT), email));
        } else {
            alert.setMessage("请检查设备上的 Google 服务和已添加的账号，也可以先在本机使用。")
                 .setPositiveButton("仅在本机使用", (d, i) -> login(DeviceStore.LOCAL, ""));
        }
        alert.show();
    }

    private void login(String profile, String email) {
        authorizing = false;
        store.login(profile, email);
        home();
    }

    private void logout() {
        closeSheet();
        closeWeb();
        root.removeAllViews();
        root.addView(centered("正在退出…", 16, MUTED, false));
        // Clear Pi's browser identity before the next account can open any device.
        WebStorage.getInstance().deleteAllData();
        CookieManager cookies = CookieManager.getInstance();
        cookies.removeAllCookies(removed -> {
            cookies.flush();
            store.logout();
            if (!isFinishing() && !isDestroyed()) home();
        });
    }

    private void dashboard(LinearLayout page) {
        LinearLayout brand = row();
        brand.addView(logo(34));
        brand.addView(label("  Pi remote", 19, WHITE, true), weight());
        String badge = store.local() ? "本机" : store.email().substring(0,1).toUpperCase(Locale.ROOT);
        TextView avatar = centered(badge, store.local() ? 13 : 17, MINT, true);
        avatar.setBackground(round(0xff183c4d, 24));
        avatar.setContentDescription("账号与设置");
        avatar.setOnClickListener(v -> accountSheet());
        brand.addView(avatar, dp(44), dp(44));
        add(page, brand, 0);
        int count = store.devices().size();
        LinearLayout heading = row();
        heading.addView(label("我的设备", 26, WHITE, true), weight());
        if (count > 0) heading.addView(action("＋ 添加设备", 0xff163c46, MINT, v -> addDevice()));
        add(page, heading, 34);
        if (count == 0) {
            LinearLayout empty = panel();
            empty.addView(new ConsoleArt(this, ConsoleArt.Kind.NETWORK, MINT), MATCH_PARENT, dp(188));
            add(empty, centered("添加第一台电脑", 21, WHITE, true), 6);
            add(empty, centered("在电脑上打开 Pi Roam，扫描连接码\n或粘贴主机链接。", 14, MUTED, false), 9);
            add(empty, action("＋ 添加设备", MINT, NAVY, v -> addDevice()), 26);
            add(page, empty, 24);
        } else {
            add(page, label(count + " 台设备  ·  按最近打开排序", 13, MUTED, false), 6);
            int index=0;
            for (DeviceStore.Device device : store.devices()) {
                add(page, card(device, index == 0), index++ == 0 ? 20 : 14);
            }
        }
    }

    private LinearLayout card(DeviceStore.Device device, boolean first) {
        LinearLayout card = panel();
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                first ? new int[]{0xff154152,0xff10283e} : new int[]{0xff122a42,0xff0f2136});
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), first ? 0xff275a62 : 0xff1a344b);
        card.setBackground(bg);
        LinearLayout top = row();
        ConsoleArt screen = new ConsoleArt(this, ConsoleArt.Kind.MONITOR, first ? MINT : 0xff9ac3ff);
        screen.setPadding(dp(9),dp(9),dp(9),dp(9));
        screen.setBackground(round(first ? 0xff18505b : 0xff1e3d5a, 14));
        top.addView(screen, dp(48), dp(48));
        LinearLayout text = column();
        text.setPadding(dp(13),0,0,0);
        TextView title = label(device.name, 19, WHITE, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        text.addView(title);
        add(text, label(device.link.radius ? "Radius 中继" : device.link.authority, 13, MUTED, false), 3);
        top.addView(text, weight());
        TextView more = centered("•••", 16, MUTED, true);
        more.setContentDescription("管理 " + device.name);
        more.setOnClickListener(v -> deviceSheet(device));
        top.addView(more, dp(44), dp(48));
        card.addView(top);
        LinearLayout bottom = row();
        String when = store.startup()==device ? "启动时自动连接" : lastOpened(device.opened);
        bottom.addView(label(when, 12, MUTED, false), weight());
        View.OnClickListener connect = v -> open(device.link, device.name);
        bottom.addView(action("连接   ↗", first ? MINT : 0xff20435a, first ? NAVY : MINT, connect), dp(108), dp(48));
        card.setOnClickListener(connect);
        add(card, bottom, 19);
        return card;
    }

    private static String lastOpened(long time) {
        if (time == 0) return "已保存";
        long minutes = (System.currentTimeMillis() - time) / 60000;
        if (minutes < 1) return "刚刚打开";
        if (minutes < 60) return minutes + " 分钟前打开";
        if (minutes < 1440) return minutes / 60 + " 小时前打开";
        return minutes / 1440 + " 天前打开";
    }

    private void accountSheet() {
        LinearLayout body = sheet("账号与设置");
        add(body, label(store.local() ? "本机模式" : store.email(), 18, WHITE, true), 6);
        String mode = store.verified() ? "Google 已验证" : store.local() ? "未登录 Google" : "系统 Google 账号 · 未在线验证";
        add(body, label(mode + "\n设备列表只保存在本机。", 14, MUTED, false), 8);
        add(body, action(store.local() ? "切换账号" : "退出登录", 0xff1d384f, MINT, v -> {
            new AlertDialog.Builder(this).setTitle("退出当前控制台？")
                    .setMessage("本机保留设备列表，但会清除 App 内的 Radius 和 Pi 登录状态。下次连接可能需要重新授权。")
                    .setPositiveButton("退出", (d,i) -> logout()).setNegativeButton("取消",null).show();
        }), 18);
        showSheet();
    }

    private void deviceSheet(DeviceStore.Device device) {
        LinearLayout body = sheet(device.name);
        add(body, label(device.link.entry, 13, MUTED, false), 5);
        if (device.link.regularEntry()) {
            boolean selected = store.startup() == device;
            add(body,action(selected ? "取消启动时自动连接" : "启动时自动连接这台电脑",0xff193b4f,MINT,v -> {
                store.setStartup(selected ? null : device);
                home();
            }),14);
            add(body,label("只保存常用地址，不保存授权码。Radius 要求验证时请在本机登录。",13,MUTED,false),8);
        }
        add(body, action("修改设备名", 0xff1b344c, WHITE, v -> {
            LinearLayout editor = sheet("修改设备名");
            EditText name = nameInput(device.name);
            add(editor, name, 12);
            add(editor, action("保存", MINT, NAVY, ok -> {
                String value = name.getText().toString().trim();
                if (value.isEmpty()) { name.setError("请输入设备名"); return; }
                store.rename(device, value);
                home();
            }), 18);
            showSheet();
        }), 20);
        add(body, action("移除设备", 0xff392d3e, 0xffffacaa, v -> new AlertDialog.Builder(this)
                .setTitle("移除“" + device.name + "”？")
                .setMessage("仅从此控制台移除，不会删除电脑上的会话，也不会撤销访问权限。")
                .setNegativeButton("取消",null).setPositiveButton("移除", (d,i) -> {
                    store.remove(device);
                    home();
                }).show()), 10);
        showSheet();
    }

    private void addDevice() {
        LinearLayout body = sheet("添加设备");
        add(body, label("点 Mac 左下角的二维码图标，选择「常用设备」。",14,MUTED,false), 5);
        choice(body, ConsoleArt.Kind.SCAN, "扫描二维码", "用相机扫描或从相册选择二维码图片", v -> scan());
        choice(body, ConsoleArt.Kind.LINK, "填写链接", "粘贴 Radius 或 HTTPS 链接", v -> linkSheet());
        showSheet();
    }

    private void choice(LinearLayout body, ConsoleArt.Kind kind, String title, String subtitle, View.OnClickListener click) {
        LinearLayout line = row();
        line.setPadding(dp(16),dp(16),dp(16),dp(16));
        line.setBackground(round(0xff19354c,15));
        line.addView(new ConsoleArt(this,kind,MINT),dp(28),dp(28));
        LinearLayout text = column();
        text.setPadding(dp(15),0,0,0);
        text.addView(label(title,17,WHITE,true));
        add(text,label(subtitle,13,MUTED,false),3);
        line.addView(text,weight());
        line.addView(label("›",24,MUTED,false));
        line.setOnClickListener(click);
        add(body,line,14);
    }

    private void linkSheet() {
        LinearLayout body = sheet("填写链接");
        EditText input = field("https://…");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setOnEditorActionListener((v,id,key) -> {
            if (id!=EditorInfo.IME_ACTION_GO) return false;
            confirm(input.getText().toString());
            return true;
        });
        add(body,input,12);
        LinearLayout buttons = row();
        buttons.addView(action("粘贴",0xff193b4f,MINT,v -> {
            ClipData data = getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence value = data == null || data.getItemCount() == 0 ? null : data.getItemAt(0).getText();
            if (TextUtils.isEmpty(value)) { toast("剪贴板里没有文本链接"); return; }
            input.setText(value.toString().trim());
            input.setSelection(0);
        }),weight());
        buttons.addView(new Space(this),dp(12),1);
        buttons.addView(action("下一步",MINT,NAVY,v -> confirm(input.getText().toString())),weight());
        add(body,buttons,18);
        showSheet();
    }

    private EditText field(String hint) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setTextColor(WHITE);
        input.setHintTextColor(MUTED);
        input.setTextSize(16);
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setBackground(round(NAVY,12));
        input.setPadding(dp(15),dp(14),dp(15),dp(14));
        return input;
    }

    private EditText nameInput(String suggested) {
        EditText edit = field("例如：书房 Mac");
        edit.setFilters(new InputFilter[] { new InputFilter.LengthFilter(48) });
        edit.setText(suggested);
        edit.setSelectAllOnFocus(true);
        return edit;
    }

    private void scan() {
        closeSheet();
        startActivityForResult(new Intent(this, ScanActivity.class), SCAN);
    }

    private void confirm(String raw) {
        PiLink link = PiLink.parse(raw);
        if (link == null) { toast("请输入完整的 HTTPS 链接，或重新扫码"); return; }
        DeviceStore.Device saved = store.find(link.entry);
        LinearLayout body = sheet(saved!=null ? "设备已添加" : link.entry == null ? "打开邀请" : "确认设备");
        add(body,label(link.entry == null ? link.authority : link.entry,14,MUTED,false),6);
        EditText name = nameInput(saved == null ? DeviceStore.suggestedName(link) : saved.name);
        if (link.entry != null) {
            add(body,label("设备名称",13,MUTED,false),19);
            add(body,name,8);
        }
        String hint = link.entry == null ? "未识别到固定入口。请在加入后添加主机链接。" :
                saved == null ? "请确认你信任这台电脑。只保存设备入口，不保存一次性登录码或邀请码。" : "这台电脑已在列表中，将使用本次链接打开。";
        if (link.regularEntry()) {
            hint = "这是常用设备入口。首次请登录与 Mac 相同的 Radius 账号。以后点设备卡片即可，账号到期时在这里重新登录。";
        }
        add(body,label(hint,13,MUTED,false),12);
        android.widget.CheckBox auto = new android.widget.CheckBox(this);
        if (link.regularEntry()) {
            auto.setText("启动 App 时自动连接这台电脑");
            auto.setTextColor(WHITE);
            auto.setMinHeight(dp(48));
            auto.setChecked(saved != null && store.startup() == saved);
            add(body,auto,8);
        }
        add(body,action(link.entry == null ? "在应用内打开" : saved == null ? "添加并连接" : "连接设备",MINT,NAVY,v -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) { name.setError("请输入设备名");return; }
            open(link, value);
            if (link.regularEntry()) {
                if (auto.isChecked()) store.setStartup(store.find(link.entry));
                else if (saved != null && store.startup() == store.find(link.entry)) store.setStartup(null);
            }
        }),18);
        showSheet();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == GOOGLE && result == RESULT_OK && data != null) {
            authorizing = true;
            home();
            GoogleLogin.verify(this, data, new GoogleLogin.Result() {
                public void verified(String id, String email) { login("google:" + id, email); }
                public void unavailable(String email) { googleUnavailable(email); }
                public void cancelled() { authorizing = false; home(); }
            });
        }
        if (request == SCAN && result == RESULT_OK && data != null && store.signedIn()) {
            String raw = data.getStringExtra("scan");
            PiLink.Quick quick = PiLink.quick(raw);
            if (quick == null) {
                confirm(raw);
            } else {
                DeviceStore.Device saved = store.find(quick.link.entry);
                open(quick.link, saved == null ? quick.name : saved.name, true);
            }
        }
        if (request == UPLOAD && pendingFiles != null) {
            if (result != RESULT_OK || data == null) {
                finishFiles(null);
            } else if (data.getClipData() != null) {
                ClipData selected = data.getClipData();
                Uri[] files = new Uri[selected.getItemCount()];
                for (int i = 0; i < files.length; i++) files[i] = selected.getItemAt(i).getUri();
                finishFiles(files);
            } else {
                finishFiles(WebChromeClient.FileChooserParams.parseResult(result, data));
            }
        }
    }

    private void finishFiles(Uri[] files) {
        ValueCallback<Uri[]> callback = pendingFiles;
        pendingFiles = null;
        if (callback != null) callback.onReceiveValue(files);
    }

    private void chooseFiles(WebChromeClient.FileChooserParams params) {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        ArrayList<String> types = new ArrayList<>();
        for (String item : params.getAcceptTypes()) {
            for (String token : item.split(",")) {
                String type = token.trim().toLowerCase(Locale.ROOT);
                if (type.startsWith(".")) type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(type.substring(1));
                if (type != null && type.contains("/")) types.add(type);
            }
        }
        picker.setType(types.size() == 1 ? types.get(0) : "*/*");
        if (types.size() > 1) picker.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
        picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE);
        try {
            startActivityForResult(picker, UPLOAD);
        } catch (ActivityNotFoundException e) {
            finishFiles(null);
            toast("未找到系统文件选择器");
        }
    }

    private LinearLayout sheet(String title) {
        closeSheet();
        sheet = new Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar);
        Window window = sheet.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setDimAmount(.58f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        sheet.setCanceledOnTouchOutside(true);
        LinearLayout body = panel();
        body.setPadding(dp(20),dp(15),dp(20),dp(26));
        LinearLayout heading = row();
        heading.addView(label(title,22,WHITE,true),weight());
        TextView dismiss = centered("×",26,MUTED,false);
        dismiss.setContentDescription("关闭");
        dismiss.setOnClickListener(v -> closeSheet());
        heading.addView(dismiss,dp(45),dp(45));
        body.addView(heading);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body,MATCH_PARENT,WRAP_CONTENT);
        sheet.setContentView(scroll);
        return body;
    }

    private void showSheet() {
        sheet.show();
        layoutSheet();
    }

    private void closeSheet() {
        if (sheet != null) {
            sheet.dismiss();
            sheet = null;
        }
    }

    private TextView centered(String value, int size, int color, boolean bold) {
        TextView text = label(value,size,color,bold);
        text.setGravity(Gravity.CENTER);
        return text;
    }

    private void open(PiLink link, String name) {
        open(link, name, false);
    }

    private void open(PiLink link, String name, boolean quick) {
        closeSheet();
        if (!quick) store.remember(link, name);
        deviceName = name;
        root.removeAllViews();
        root.setBackgroundColor(NAVY);
        quickConnection = quick;
        regular = !quick && link.regularEntry() ? link : null;
        connectionStatus = quick ? "短时授权" : regular != null ? "常用设备入口" : link.kind;
        web = addPage(link.radius || quick, false, quick ? link : null);
        web.loadUrl(link.url);
    }

    private void controlMenu(WebView current, boolean child) {
        LinearLayout body = sheet(deviceName);
        add(body, label((quickConnection ? "快速连接 · " : "普通连接 · ") + connectionStatus, 14, MUTED, false), 6);
        if (pad) zoomControls(body);
        if (!child && regular != null) {
            final PiLink target = regular;
            add(body,action("通过常用入口重新连接",0xff193b4f,WHITE,v -> {
                closeSheet();
                current.loadUrl(target.entry);
            }),12);
            DeviceStore.Device device = store.find(target.entry);
            if (device != null) {
                boolean selected = store.startup() == device;
                add(body,action(selected ? "取消启动时自动连接" : "启动时自动连接这台电脑",0xff193b4f,MINT,v -> {
                    store.setStartup(selected ? null : device);
                    closeSheet();
                    toast(selected ? "已取消自动连接" : "下次启动时自动连接");
                }),12);
            }
        } else if (!child && (quickConnection || "Radius 登录页".equals(connectionStatus))) {
            add(body, action("扫描常用设备码", 0xff193b4f, WHITE, v -> { home(); scan(); }), 12);
        }
        if (current.canGoBack()) add(body,action("后退",0xff193b4f,WHITE,v -> {closeSheet();current.goBack();}),12);
        if (child) add(body,action("关闭子窗口",0xff193b4f,WHITE,v -> {closeSheet();closePopup();}),14);
        add(body,action("重新加载",0xff193b4f,WHITE,v -> {closeSheet();current.reload();}),12);
        add(body,action("返回设备列表",MINT,NAVY,v -> home()),12);
        showSheet();
    }

    private void padToolbar(FrameLayout page, WebView browser, boolean child) {
        LinearLayout strip = row();
        strip.setBackgroundColor(NAVY);
        strip.setPadding(dp(4),0,dp(4),0);
        strip.addView(action(child ? "关闭" : "‹ 设备",Color.TRANSPARENT,MINT,
                v -> { if (child) closePopup(); else home(); }));
        TextView name = centered(child ? "子窗口" : deviceName,15,WHITE,true);
        name.setSingleLine(); name.setEllipsize(TextUtils.TruncateAt.END);
        strip.addView(name,weight());
        if (!child) {
            toolbar = strip;
            strip.addView(action("专注",Color.TRANSPARENT,WHITE,v -> toggleFocus()));
        }
        strip.addView(action("菜单",Color.TRANSPARENT,MINT,v -> controlMenu(browser,child)));
        page.addView(strip,MATCH_PARENT,dp(50));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)browser.getLayoutParams();
        lp.topMargin = dp(50);
        browser.setLayoutParams(lp);
        browser.getSettings().setTextZoom(textZoom());
    }

    private int textZoom() {
        return PadLayout.zoom(getPreferences(MODE_PRIVATE).getInt("textZoom",100));
    }

    private void toggleFocus() {
        if (toolbar == null || web == null || popup != null) return;
        boolean hide = toolbar.getVisibility() == View.VISIBLE;
        toolbar.setVisibility(hide ? View.GONE : View.VISIBLE);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)web.getLayoutParams();
        lp.topMargin = hide ? 0 : dp(50);
        web.setLayoutParams(lp);
        if (hide) toast("按系统返回键或 Ctrl + Shift + F 恢复工具栏");
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (pad && web != null && popup == null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_F
                && event.isCtrlPressed() && event.isShiftPressed()) {
            if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) toggleFocus();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void zoomControls(LinearLayout body) {
        LinearLayout controls = row();
        TextView value = centered("文字  " + textZoom() + "%",15,WHITE,true);
        View.OnClickListener change = v -> {
            int zoom = PadLayout.zoom(textZoom() + (int)v.getTag());
            getPreferences(MODE_PRIVATE).edit().putInt("textZoom",zoom).apply();
            if (web != null) web.getSettings().setTextZoom(zoom);
            if (popup != null) popup.getSettings().setTextZoom(zoom);
            value.setText("文字  " + zoom + "%");
        };
        Button minus = action("A −",0xff193b4f,WHITE,change);
        Button plus = action("A ＋",0xff193b4f,WHITE,change);
        minus.setTag(-10); plus.setTag(10);
        controls.addView(minus);
        controls.addView(value,weight());
        controls.addView(plus);
        add(body,controls,16);
    }

    private void layoutSheet() {
        if (sheet == null || !sheet.isShowing()) return;
        int available = root.getWidth() - root.getPaddingLeft() - root.getPaddingRight();
        if (available <= 0) available = getResources().getDisplayMetrics().widthPixels;
        Window window = sheet.getWindow();
        window.setGravity(pad && available >= dp(600) ? Gravity.CENTER : Gravity.BOTTOM);
        window.setLayout(Math.min(dp(560), available), WRAP_CONTENT);
    }

    private void addHandle(FrameLayout page, WebView browser, boolean child) {
        TextView handle = centered("•••",14,WHITE,true);
        handle.setContentDescription("设备菜单");
        handle.setBackground(round(0xdc163449,20));
        handle.setElevation(dp(4));
        handle.setOnClickListener(v -> controlMenu(browser,child));
        FrameLayout.LayoutParams pos = new FrameLayout.LayoutParams(dp(42), dp(39), Gravity.END | Gravity.TOP);
        pos.setMargins(0,dp(90),dp(6),0);
        page.addView(handle,pos);
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        handle.setOnTouchListener(new View.OnTouchListener() {
            float down;
            int start;
            boolean dragged;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        down=e.getRawY(); start=pos.topMargin; dragged=false; return true;
                    case MotionEvent.ACTION_MOVE:
                        int delta = Math.round(e.getRawY()-down);
                        if (Math.abs(delta)>slop) dragged=true;
                        if (dragged) {
                            pos.topMargin = Math.max(0,Math.min(start+delta,page.getHeight()-v.getHeight()));
                            v.setLayoutParams(pos);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!dragged) v.performClick();
                        return true;
                    default: return true;
                }
            }
        });
        page.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (b-t>pos.height && pos.topMargin+pos.height>b-t) {
                pos.topMargin = b-t-pos.height;
                handle.setLayoutParams(pos);
            }
        });
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private WebView addPage(boolean radius, boolean child, PiLink pairing) {
        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(NAVY);
        root.addView(page);
        WebView browser = new WebView(this);
        browser.setSaveEnabled(false);
        browser.setBackgroundColor(NAVY);
        page.addView(browser, MATCH_PARENT, MATCH_PARENT);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        page.addView(progress, MATCH_PARENT, dp(2));
        if (pad) padToolbar(page,browser,child);
        else addHandle(page,browser,child);
        WebSettings settings = browser.getSettings();
        settings.setSupportMultipleWindows(!child);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        // Radius embeds the Pi on a separate origin inside its shell.
        cookies.setAcceptThirdPartyCookies(browser, radius);
        browser.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message result) {
                if (!userGesture || child || popup != null) return false;
                popup = addPage(cookies.acceptThirdPartyCookies(view), true, null);
                ((WebView.WebViewTransport) result.obj).setWebView(popup);
                result.sendToTarget();
                return true;
            }

            @Override public void onCloseWindow(WebView window) {
                if (window == popup) { closeSheet(); closePopup(); }
            }

            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                finishFiles(null);
                pendingFiles = callback;
                chooseFiles(params);
                return true;
            }

            @Override public void onProgressChanged(WebView view, int value) {
                progress.setProgress(value);
                progress.setVisibility(value == 100 ? View.INVISIBLE : View.VISIBLE);
            }
        });
        browser.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                Uri url = request.getUrl();
                if ("https".equalsIgnoreCase(url.getScheme())) {
                    if ("radius.earendil.com".equalsIgnoreCase(url.getHost())) {
                        cookies.setAcceptThirdPartyCookies(view, true);
                    }
                    return false;
                }
                if ("about:blank".equals(url.toString())) return false;
                toast("只支持 HTTPS 链接");
                return true;
            }

            private boolean pairingPending = pairing != null;
            private boolean sawSignIn;
            private boolean recovered;

            @Override public void onPageFinished(WebView view, String url) {
                if (web != view || view.getVisibility() != View.VISIBLE) return;
                PiLink page = PiLink.parse(url);
                if (page == null) return;
                if (pairingPending) {
                    connectionStatus = sawSignIn ? "已到 Pi 授权页" : page.radius ? "Radius 入口" :
                            page.authority.equals(pairing.authority) ? "等待 Pi 授权" : "已跳转到其他站点";
                }
                if (regular != null && page.radius) cookies.flush();
                if (pairingPending || page.radius) {
                    view.evaluateJavascript("!!document.querySelector('input[type=email],input[autocomplete=email]') && document.body.innerText.includes('Enter Radius')", result -> {
                        if (web == view && url.equals(view.getUrl()) && "true".equals(result)) {
                            connectionStatus = "Radius 登录页";
                        }
                    });
                }
                if (!pairingPending) return;
                if (!page.authority.equals(pairing.authority) || page.entry == null) return;
                String path = Uri.parse(url).getPath();
                if (!url.equals(page.entry) && !path.startsWith("/at/") && !"/".equals(path)) return;
                if (!sawSignIn && url.equals(pairing.url)) return;
                pairingPending = false;
                connectionStatus = sawSignIn ? "已从 Pi 授权页返回" : "已打开主机入口";
                store.remember(page, deviceName);
                view.clearHistory();
                cookies.flush();
            }

            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                if (view.getVisibility() != View.VISIBLE) view.setVisibility(View.VISIBLE);
                if (pairingPending) {
                    String path = Uri.parse(url).getPath();
                    if ("/_pi-roam/sign-in/radius/".equals(path) || "/_p4/sign-in/radius/".equals(path)) sawSignIn = true;
                }
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError error) {
                if (req.isForMainFrame()) failed(view, "请检查网络、服务器地址和 HTTPS 证书。");
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest req, WebResourceResponse error) {
                if (view != (child ? popup : web) || isFinishing() || isDestroyed()) return;
                if (!child && req.isForMainFrame() && regular != null && !recovered
                        && error.getStatusCode() == 401 && "GET".equals(req.getMethod())) {
                    PiLink failed = PiLink.parse(req.getUrl().toString());
                    if (failed != null && regular.entry.equals(failed.entry) && !regular.url.equals(failed.url)) {
                        recovered = true;
                        view.loadUrl(regular.entry);
                        return;
                    }
                }
                if (req.isForMainFrame() && pairingPending && error.getStatusCode() >= 400 && error.getStatusCode() < 500) {
                    view.setVisibility(View.INVISIBLE);
                    new AlertDialog.Builder(MainActivity.this).setTitle("快速连接码不可用")
                            .setMessage("此临时授权可能已经过期。请改扫 Mac 的「常用设备」入口，并在本机登录 Radius。")
                            .setPositiveButton("重新扫码", (d, i) -> {
                                home();
                                startActivityForResult(new Intent(MainActivity.this, ScanActivity.class), SCAN);
                            }).setNegativeButton("设备列表", (d, i) -> home()).setOnCancelListener(d -> home()).show();
                } else if (req.isForMainFrame() && error.getStatusCode() >= 500) {
                    failed(view, "服务器暂时不可用（" + error.getStatusCode() + "）");
                }
            }

            private void failed(WebView view, String reason) {
                if (view != (child ? popup : web) || isFinishing() || isDestroyed()) return;
                // Chromium's error document prints the entire failed URL, including one-use fragments.
                view.setVisibility(View.INVISIBLE);
                new AlertDialog.Builder(MainActivity.this).setTitle("连接失败").setMessage(reason)
                        .setPositiveButton("重试", (d, i) -> view.reload())
                        .setNegativeButton(child ? "关闭" : "设备列表", (d, i) -> dismissPage())
                        .setOnCancelListener(d -> dismissPage()).show();
            }

            private void dismissPage() {
                if (child) closePopup();
                else home();
            }
        });
        return browser;
    }

    @Override public void onBackPressed() {
        WebView current = popup != null ? popup : web;
        if (current == null) super.onBackPressed();
        else if (popup == null && toolbar != null && toolbar.getVisibility() == View.GONE) toggleFocus();
        else if (current.canGoBack()) current.goBack();
        else if (popup != null) closePopup();
        else home();
    }

    @Override protected void onPause() {
        if (popup != null) popup.onPause();
        if (web != null) {
            web.onPause();
            CookieManager.getInstance().flush();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        if (popup != null) popup.onResume();
    }

    private void closePopup() {
        if (popup == null) return;
        finishFiles(null);
        FrameLayout page = (FrameLayout) popup.getParent();
        root.removeView(page);
        page.removeView(popup);
        popup.destroy();
        popup = null;
    }

    private void closeWeb() {
        closePopup();
        if (web == null) return;
        finishFiles(null);
        ((FrameLayout) web.getParent()).removeView(web);
        web.destroy();
        regular = null;
        web = null;
        toolbar = null;
        CookieManager.getInstance().flush();
    }

    @Override protected void onDestroy() {
        closeSheet();
        closeWeb();
        super.onDestroy();
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int fill, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout panel() {
        LinearLayout layout = column();
        layout.setPadding(dp(18), dp(18), dp(18), dp(18));
        layout.setBackground(round(PANEL, 22));
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1); }

    private void add(LinearLayout parent, View v, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.topMargin = dp(margin);
        parent.addView(v, params);
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setLineSpacing(dp(2), 1.08f);
        if (bold) text.setTypeface(Typeface.DEFAULT_BOLD);
        return text;
    }

    private Button action(String name, int fill, int color, View.OnClickListener click) {
        Button btn = new Button(this);
        btn.setText(name);
        btn.setTextColor(color);
        btn.setTextSize(fill == Color.TRANSPARENT ? 14 : 16);
        btn.setAllCaps(false);
        btn.setStateListAnimator(null);
        btn.setMinWidth(dp(60));
        btn.setMinHeight(dp(48));
        btn.setPadding(dp(10), dp(9), dp(10), dp(9));
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), round(fill, 14), round(WHITE, 14)));
        btn.setOnClickListener(click);
        return btn;
    }
}
