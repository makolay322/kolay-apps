package app.kolay.panel;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Kabuk: altta 5 sekme (Haber, Bildirim, Ev, Sunucu, Portal) + isteğe bağlı Beyin katmanı + ayarlar katmanı. */
public class MainActivity extends Activity {
    static final int[] ICONS = {R.drawable.ic_news, R.drawable.ic_bell, R.drawable.ic_home, R.drawable.ic_panel, R.drawable.ic_globe};
    static final String[] NAMES = {"Haber", "Bildirim", "Ev", "Sunucu", "Portal"};
    static final int REQ_FILE = 41;

    FrameLayout root, content;
    NewsView news; NotifView notif; WebPane home, panel, portal, beyin; SettingsView settings;
    final View[] panes = new View[5];
    final ImageView[] tabIcons = new ImageView[5];
    final TextView[] tabLabels = new TextView[5];
    TextView badge;
    int cur = -1;
    int lastTab = 0;
    static volatile boolean foreground;   // UpdJob/UpdReceiver: uygulama ekrandayken otomatik kurulum yapılmaz
    volatile boolean lanDown;             // Yerel/özel ağ adaylarının hiçbiri erişilemiyor -> Portal kullanılır
    private final java.util.concurrent.atomic.AtomicBoolean picking = new java.util.concurrent.atomic.AtomicBoolean();
    Dl dl;
    View customView; WebChromeClient.CustomViewCallback customCb; WebView customOwner;
    ValueCallback<Uri[]> fileCb;
    ConnectivityManager.NetworkCallback netCb; boolean netFirst = true;
    final Runnable badgeRx = this::updateBadge;

    @Override protected void onCreate(Bundle b) {
        Th.load(this);
        if (Th.light) setTheme(R.style.AppThemeLight);
        super.onCreate(b);
        Th.bars(getWindow(), Th.surface);
        themeCookies();
        if (Build.VERSION.SDK_INT >= 28) getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        dl = new Dl(this);
        IntentFilter df = new IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(dl.dlDone, df, Context.RECEIVER_NOT_EXPORTED); else registerReceiver(dl.dlDone, df);

        root = new FrameLayout(this); root.setBackgroundColor(Th.bg); root.setFitsSystemWindows(true);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        content = new FrameLayout(this);
        col.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        col.addView(tabBar());
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        news = new NewsView(this); notif = new NotifView(this);
        home = new WebPane(this, dl, false, "Ev", "/ev?app=1");
        panel = new WebPane(this, dl, false, "Sunucu", "/");
        portal = new WebPane(this, dl, true, "", "/");
        panes[0] = news; panes[1] = notif; panes[2] = home; panes[3] = panel; panes[4] = portal;
        for (View v : panes) { v.setVisibility(View.GONE); content.addView(v, new FrameLayout.LayoutParams(-1, -1)); }

        // Beyin açılış katmanı: yalnızca adres ayarlandıysa gösterilir; kapatınca veya sekmeye basınca kapanır.
        beyin = new WebPane(this, dl, false, "Beyin", "/", Store.BEYIN_URLS);
        beyin.setVisibility(View.GONE);
        content.addView(beyin, new FrameLayout.LayoutParams(-1, -1));
        settings = new SettingsView(this); settings.setVisibility(View.GONE);
        root.addView(settings, new FrameLayout.LayoutParams(-1, -1));
        refreshBeyinButtons();

        NtfyService.channels(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 11);
        NtfyService.start(this);

        int tab = getIntent().getIntExtra("tab", b != null ? b.getInt("tab", 0) : 0);
        lastTab = (tab >= 0 && tab <= 4) ? tab : 0;
        boolean hasBeyin = !Store.urls(this, Store.BEYIN_URLS).isEmpty();
        boolean unconfigured = Store.urls(this, Store.PANEL_URLS).isEmpty()
            && Store.get(this, Store.PORTAL_URL).isEmpty()
            && Store.urls(this, Store.NEWS_URLS).isEmpty()
            && Store.urls(this, Store.NTFY_URLS).isEmpty();
        boolean showBeyin = hasBeyin && !unconfigured && !getIntent().hasExtra("tab")
            && (b == null || b.getBoolean("beyin", false));

        if (showBeyin) openBeyin();
        else select(lastTab);

        if (SettingsView.hasPendingDraft()) {
            settings.restoreDraft(SettingsView.takePendingDraft());
        } else if (unconfigured) {
            openSettings();
        }
        reselect();
        Bus.add(badgeRx);
        watchNetwork();
    }

    @Override protected void onStart() {
        super.onStart();
        Upd.check(this, false);
    }

    @Override protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        o.putInt("tab", cur >= 0 ? cur : lastTab);
        o.putBoolean("beyin", isBeyinOpen());
        if (settings != null && settings.getVisibility() == View.VISIBLE) settings.stashDraft();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (customView != null) hideCustom();
        if (settings != null && settings.getVisibility() == View.VISIBLE) closeSettings();
        if (i != null && i.hasExtra("tab")) select(i.getIntExtra("tab", 0));
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Th.density = getResources().getDisplayMetrics().density;
        if (customView == null) Th.bars(getWindow(), Th.surface);
        else immersive(true);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) { NtfyService.start(this); }

    private View tabBar() {
        LinearLayout bar = new LinearLayout(this); bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(Th.barBg(Th.surface, Th.line, true));
        bar.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            FrameLayout cell = new FrameLayout(this);
            cell.setBackground(Th.rippleBorderless(Th.alpha(Th.accent, 42), new ColorDrawable(Color.WHITE)));
            LinearLayout it = new LinearLayout(this); it.setOrientation(LinearLayout.VERTICAL); it.setGravity(Gravity.CENTER);
            ImageView ic = new ImageView(this); ic.setImageResource(ICONS[i]); ic.setPadding(Ui.dp(2), Ui.dp(2), Ui.dp(2), Ui.dp(2));
            it.addView(ic, new LinearLayout.LayoutParams(Ui.dp(28), Ui.dp(28)));
            TextView l = Ui.tv(this, NAMES[i], 11, Th.ink3, true); l.setGravity(Gravity.CENTER);
            l.setSingleLine(true); l.setEllipsize(TextUtils.TruncateAt.END); l.setPadding(Ui.dp(2), 0, Ui.dp(2), 0);
            it.addView(l);
            tabIcons[i] = ic; tabLabels[i] = l;
            cell.addView(it, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
            if (i == 1) {
                badge = Ui.tv(this, "", 10, Th.onAccent, true); badge.setGravity(Gravity.CENTER);
                badge.setBackground(Th.box(Th.accent, 9, 0)); badge.setMinWidth(Ui.dp(18)); badge.setPadding(Ui.dp(4), 0, Ui.dp(4), 0); badge.setVisibility(View.GONE);
                FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, Ui.dp(18), Gravity.CENTER_HORIZONTAL | Gravity.TOP); bp.leftMargin = Ui.dp(22); bp.topMargin = Ui.dp(0);
                cell.addView(badge, bp);
            }
            cell.setMinimumHeight(Ui.dp(52));
            cell.setOnClickListener(v -> select(idx));
            bar.addView(cell, new LinearLayout.LayoutParams(0, Ui.dp(52), 1));
        }
        return bar;
    }

    boolean isBeyinOpen() { return beyin != null && beyin.getVisibility() == View.VISIBLE; }

    void openBeyin() {
        if (cur == 1) notif.onHidden();
        if (cur >= 0) lastTab = cur;
        cur = -1;
        for (int k = 0; k < 5; k++) {
            if (panes[k] != null) panes[k].setVisibility(View.GONE);
            tabIcons[k].setColorFilter(Th.ink3);
            tabLabels[k].setTextColor(Th.ink3);
        }
        beyin.setVisibility(View.VISIBLE);
        beyin.onShown();
        updateBadge();
    }

    void closeBeyin() {
        beyin.setVisibility(View.GONE);
        select(lastTab);
    }

    void refreshBeyinButtons() {
        boolean show = !Store.urls(this, Store.BEYIN_URLS).isEmpty();
        news.refreshBeyin(show);
        notif.refreshBeyin(show);
        home.refreshBeyin(show);
        panel.refreshBeyin(show);
        portal.refreshBeyin(show);
    }

    void select(int i) {
        if (i < 0 || i > 4) i = 0;
        if (cur == 1 && i != 1) notif.onHidden();
        cur = i;
        lastTab = i;
        beyin.setVisibility(View.GONE);
        for (int k = 0; k < 5; k++) {
            boolean s = k == i;
            if (panes[k] != null) panes[k].setVisibility(s ? View.VISIBLE : View.GONE);
            tabIcons[k].setColorFilter(s ? Th.accent : Th.ink3); tabLabels[k].setTextColor(s ? Th.accentInk : Th.ink3);
        }
        if (i == 0) news.onShown(); else if (i == 1) notif.onShown(); else if (i == 2) home.onShown(); else if (i == 3) panel.onShown(); else portal.onShown();
        updateBadge();
    }

    void updateBadge() {
        new Thread(() -> {
            final int n = NtfyDb.get(this).unread();
            runOnUiThread(() -> { badge.setText(n > 99 ? "99+" : String.valueOf(n)); badge.setVisibility(n > 0 ? View.VISIBLE : View.GONE); });
        }).start();
    }

    // ---- ayarlar ----
    void openSettings() { settings.open(); }
    void closeSettings() {
        hideIme();
        settings.setVisibility(View.GONE);
    }

    private void hideIme() {
        try {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            View focus = getCurrentFocus();
            if (imm != null) imm.hideSoftInputFromWindow((focus != null ? focus : root).getWindowToken(), 0);
        } catch (Exception ignored) {}
    }

    /** Seçili temayı WebView'da açılan tüm yapılandırılmış adreslere `tema` çerezi olarak yazar. */
    void themeCookies() {
        try {
            CookieManager cm = CookieManager.getInstance();
            List<String> all = new ArrayList<>();
            for (String k : new String[]{Store.PANEL_URLS, Store.BEYIN_URLS, Store.PORTAL_URL, Store.DESK_URL}) {
                all.addAll(Store.urls(this, k));
            }
            for (String u : all) {
                String shared = Tm.sharedDomain(u, all);
                cm.setCookie(u, Tm.cookie(Th.name, Uri.parse(u).getHost(), shared));
            }
            cm.flush();
        } catch (Exception ignored) {}
    }

    void afterSave() {
        themeCookies();
        Store.setActive(this, "news", "");
        Store.setActive(this, "beyin", "");
        NtfyService.poke(this);
        reselect();
        closeSettings();
        refreshBeyinButtons();
        if (news.isStarted() || cur == 0) news.reload();
        panel.start();
        home.start();
        portal.refreshChips();
        if (portal.getVisibility() == View.VISIBLE) portal.start();
        if (!Store.urls(this, Store.BEYIN_URLS).isEmpty()) {
            if (isBeyinOpen()) beyin.start();
        } else if (isBeyinOpen()) {
            closeBeyin();
        }
    }

    void checkUpdate(Runnable onDone) {
        Upd.check(this, true, onDone);
    }

    void toast(String m) { runOnUiThread(() -> android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show()); }

    /** Yerel ve uzak servisler için en hızlı adresi paralel seçer (arka planda). */
    void reselect() {
        if (!picking.compareAndSet(false, true)) return;
        new Thread(() -> {
            ExecutorService ex = Executors.newFixedThreadPool(4);
            try {
                final List<String> panelUrls = Store.urls(this, Store.PANEL_URLS);
                final List<String> beyinUrls = Store.urls(this, Store.BEYIN_URLS);
                final List<String> newsUrls = Store.urls(this, Store.NEWS_URLS);
                final List<String> ntfyUrls = Store.urls(this, Store.NTFY_URLS);
                final AtomicReferenceArray<String> res = new AtomicReferenceArray<>(4);
                final CountDownLatch latch = new CountDownLatch(4);
                ex.execute(() -> { try { res.set(0, Net.pick(panelUrls, "/", 1500)); } finally { latch.countDown(); } });
                ex.execute(() -> { try { res.set(1, Net.pick(beyinUrls, "/", 1500)); } finally { latch.countDown(); } });
                ex.execute(() -> { try { res.set(2, Net.pick(newsUrls, "/api/status", 1500)); } finally { latch.countDown(); } });
                ex.execute(() -> { try { res.set(3, Net.pick(ntfyUrls, "/v1/health", 1500)); } finally { latch.countDown(); } });
                try { latch.await(2500, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }

                final String p = res.get(0), by = res.get(1), n = res.get(2), nt = res.get(3);
                Store.setActive(this, "panel", p);
                Store.setActive(this, "beyin", by);
                Store.setActive(this, "news", n);
                Store.setActive(this, "ntfy", nt);

                final boolean anyLocalConfigured = !panelUrls.isEmpty() || !newsUrls.isEmpty();
                final boolean hasRemote = !Store.get(this, Store.PORTAL_URL).isEmpty();
                final boolean down = anyLocalConfigured && p == null && n == null;
                final boolean was = lanDown;
                lanDown = down;
                panel.rebase(p); home.rebase(p); beyin.rebase(by);
                runOnUiThread(() -> {
                    settings.refreshActive();
                    if (down && hasRemote && (cur == 0 || cur == 2 || cur == 3)) select(4);
                    else if (!down && was && (cur == 0 || news.isStarted())) news.reload();
                    if (down) root.postDelayed(this::reselect, 15000);
                });
            } finally {
                ex.shutdownNow();
                picking.set(false);
            }
        }).start();
    }

    private void watchNetwork() {
        netCb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { reselect(); if (netFirst) netFirst = false; else NtfyService.poke(MainActivity.this); }
        };
        try { getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(netCb); } catch (Exception ignored) {}
    }

    // ---- dosya seçici (<input type="file">) ----
    void pickFiles(ValueCallback<Uri[]> cb, WebChromeClient.FileChooserParams params) {
        if (fileCb != null) {
            try { fileCb.onReceiveValue(null); } catch (Exception ignored) {}
            fileCb = null;
        }
        fileCb = cb;
        Intent i;
        try {
            i = params != null ? params.createIntent()
                : new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            if (params != null && params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
        } catch (Exception e) {
            i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        }
        try {
            startActivityForResult(Intent.createChooser(i, "Dosya seç"), REQ_FILE);
        } catch (Exception e) {
            if (fileCb != null) {
                try { fileCb.onReceiveValue(null); } catch (Exception ignored) {}
                fileCb = null;
            }
            toast("Dosya seçici açılamadı");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_FILE) return;
        ValueCallback<Uri[]> cb = fileCb;
        fileCb = null;
        if (cb == null) return;
        Uri[] out = null;
        if (res == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null && clip.getItemCount() > 0) {
                List<Uri> uris = new ArrayList<>();
                for (int k = 0; k < clip.getItemCount(); k++) {
                    Uri u = clip.getItemAt(k).getUri();
                    if (u != null) uris.add(u);
                }
                if (!uris.isEmpty()) out = uris.toArray(new Uri[0]);
            } else if (data.getData() != null) {
                out = new Uri[]{data.getData()};
            }
        }
        cb.onReceiveValue(out);
    }

    // ---- tam ekran video ----
    void showCustom(WebView owner, View v, WebChromeClient.CustomViewCallback cb) {
        if (customView != null) { cb.onCustomViewHidden(); return; }
        customView = v; customCb = cb; customOwner = owner;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        v.setBackgroundColor(Color.BLACK);
        root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        immersive(true);
        owner.evaluateJavascript("(function(){var e=document.fullscreenElement||document.webkitFullscreenElement;"
            + "var v=e&&(e.tagName=='VIDEO'?e:e.querySelector('video'));"
            + "if(!v){var a=document.querySelectorAll('video');for(var i=0;i<a.length;i++)if(!a[i].paused){v=a[i];break}}"
            + "return v&&v.videoWidth&&v.videoWidth<v.videoHeight?1:0})()", r -> {
            if (customView != null && !"1".equals(r)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        });
    }
    void hideCustom() {
        if (customView == null) return;
        root.removeView(customView); customView = null; customOwner = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        customCb.onCustomViewHidden(); immersive(false);
    }
    @SuppressWarnings("deprecation")
    void immersive(boolean on) {
        getWindow().getDecorView().setSystemUiVisibility(on
            ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            : Th.barFlags());
    }

    private WebPane[] webPanes() { return new WebPane[]{home, panel, portal, beyin}; }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        for (WebPane wp : webPanes()) if (wp != null) wp.onResumePane();
        Upd.clearNotifs(this);
        if (cur == 1) notif.refresh(); else updateBadge();
    }
    @Override protected void onPause() {
        foreground = false;
        for (WebPane wp : webPanes()) if (wp != null) wp.onPausePane();
        try { CookieManager.getInstance().flush(); } catch (Exception ignored) {}
        super.onPause();
    }
    @Override protected void onStop() { super.onStop(); if (!isChangingConfigurations() && Upd.ready(this)) UpdJob.scheduleInstall(this, UpdJob.INSTALL_DELAY_MS); }

    @Override protected void onDestroy() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (fileCb != null) { try { fileCb.onReceiveValue(null); } catch (Exception ignored) {} fileCb = null; }
        if (!isChangingConfigurations()) SettingsView.clearDraft();
        try { unregisterReceiver(dl.dlDone); } catch (Exception ignored) {}
        try { getSystemService(ConnectivityManager.class).unregisterNetworkCallback(netCb); } catch (Exception ignored) {}
        if (notif != null) { Bus.remove(notif.getOnNew()); notif.shutdown(); }
        Bus.remove(badgeRx);
        for (WebPane wp : webPanes()) if (wp != null) wp.onDestroyPane();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (customView != null) { hideCustom(); return; }
        if (settings.getVisibility() == View.VISIBLE) { closeSettings(); return; }
        if (isBeyinOpen()) { if (!beyin.back()) closeBeyin(); return; }
        if (cur == 2 && home.back()) return;
        if (cur == 3 && panel.back()) return;
        if (cur == 4 && portal.back()) return;
        if (cur != 0) { select(0); return; }
        super.onBackPressed();
    }
}
