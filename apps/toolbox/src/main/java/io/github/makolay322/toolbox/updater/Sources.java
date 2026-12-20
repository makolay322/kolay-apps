package io.github.makolay322.toolbox.updater;

import android.net.Uri;
import android.os.Build;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import io.github.makolay322.toolbox.R;

/**
 * The three APK sites. Each one finds the newest version of an installed app (by package name) and then opens the
 * download in {@link Browser}. The pages are read with small DOM scripts in the site's own page; the selectors are
 * written defensively (several fallbacks each) because these sites change their markup from time to time. When the
 * automatic path fails, {@link Browser} shows the page so the user can tap the link themselves.
 */
public final class Sources {
    private Sources() {}

    /** The source per app: "Official" (APKMirror + APKPure together), "Lite" (LiteAPKs), or GitHub Releases (Kolay apps only, never offered as a choice). */
    public static final int MIRRORS = 0, LITE = 1, GITHUB = 2;

    /** The installed app being looked up. */
    public static final class App {
        public final String pkg, label, version; public final long code;
        public App(String pkg, String label, String version, long code) { this.pkg = pkg; this.label = label; this.version = version; this.code = code; }
    }

    /** A version found on a site and where its download starts. */
    public static final class Found {
        public final String site, version, start; public final String[] hosts; public final String hop; public final int hops;
        Found(String site, String version, String start, String[] hosts, String hop, int hops) {
            this.site = site; this.version = version; this.start = start; this.hosts = hosts; this.hop = hop; this.hops = hops;
        }
    }

    public interface Result { void found(Found f); void fail(String why); }

    public static void find(int choice, Browser b, App a, Result r) {
        if (choice == LITE) liteApks(b, a, r);
        else bothMirrors(b, a, r);
    }

    /**
     * APKMirror and APKPure one after the other; the newer version wins (APKMirror on a tie: it only hosts files signed
     * like the Play Store original). If one site fails, the other's result is used.
     */
    private static void bothMirrors(Browser b, App a, Result r) {
        apkMirror(b, a, new Result() {
            @Override public void found(Found m) { apkPure(b, a, new Result() {
                @Override public void found(Found p) { r.found(Ver.compare(p.version, m.version) > 0 ? p : m); }
                @Override public void fail(String why) { r.found(m); }
            }); }
            @Override public void fail(String whyMirror) { apkPure(b, a, new Result() {
                @Override public void found(Found p) { r.found(p); }
                @Override public void fail(String whyPure) { r.fail(b.s(R.string.f_none_both)); }
            }); }
        });
    }

    // ---- APKPure --------------------------------------------------------------------------------

    private static final String[] PURE_HOSTS = {"apkpure.com", "apkpure.net", "pureapk.com", "winudf.com"};

    /** Search page → the app's own page (…/<slug>/<package>). */
    private static final String PURE_SEARCH = """
        (function(){var pkg=%PKG%;var as=document.querySelectorAll('a[href]');
        for(var i=0;i<as.length;i++){var h=as[i].href.split('#')[0].split('?')[0];var k=h.indexOf('/'+pkg);
          if(k<0||h.indexOf('apkpure.')<0)continue;var end=h.charAt(k+pkg.length+1);if(end!==''&&end!=='/')continue;
          return h.substring(0,k+pkg.length+1);}
        return '';})()""";

    /** Download page → version and the d.apkpure.com file link. */
    private static final String PURE_PAGE = """
        (function(){var pkg=%PKG%;var v='';
        var e=document.querySelector('[data-dt-app="'+pkg+'"][data-dt-version]')||document.querySelector('[data-dt-version]');
        if(e)v=e.getAttribute('data-dt-version')||'';
        if(!v){var ld=document.querySelectorAll('script[type="application/ld+json"]');
          for(var i=0;i<ld.length&&!v;i++){try{var arr=[].concat(JSON.parse(ld[i].textContent));
            for(var k=0;k<arr.length;k++)if(arr[k]&&arr[k].softwareVersion){v=String(arr[k].softwareVersion);break;}}catch(x){}}}
        if(!v){var q=document.querySelector('[itemprop=softwareVersion],.version-name,.info-sdk span,.details-sdk span,.ver-name');
          if(q)v=q.getAttribute('content')||q.textContent||'';}
        if(!v){var h=document.querySelector('h1');if(h)v=h.textContent;}
        var dl='';var as=document.querySelectorAll('a[href*="d.apkpure."]');
        for(var j=0;j<as.length;j++){var u=as[j].href;if(u.indexOf(pkg)>=0){dl=u;if(u.indexOf('/APK/')>=0)break;}}
        return JSON.stringify({v:v,dl:dl});})()""";

    private static void apkPure(Browser b, App a, Result r) {
        b.eval("https://apkpure.com/search?q=" + Uri.encode(a.pkg), PURE_HOSTS, js(PURE_SEARCH, a), new Browser.Done() {
            @Override public void ok(String page) {
                if (page == null || page.isEmpty()) { r.fail(b.s(R.string.f_none, "APKPure")); return; }
                b.eval(page + "/download", PURE_HOSTS, js(PURE_PAGE, a), new Browser.Done() {
                    @Override public void ok(String v) {
                        try {
                            JSONObject o = new JSONObject(v == null ? "{}" : v);
                            String ver = Ver.clean(o.optString("v"));
                            if (ver.isEmpty()) { r.fail(b.s(R.string.f_nover, "APKPure")); return; }
                            String dl = o.optString("dl");
                            if (dl.isEmpty()) dl = "https://d.apkpure.com/b/APK/" + a.pkg + "?version=latest";
                            r.found(new Found("APKPure", ver, dl, PURE_HOSTS, null, 0));
                        } catch (Exception e) { r.fail(b.s(R.string.f_bad, "APKPure")); }
                    }
                    @Override public void fail(String why) { r.fail(why); }
                });
            }
            @Override public void fail(String why) { r.fail(why); }
        });
    }

    // ---- APKMirror ------------------------------------------------------------------------------

    private static final String[] MIRROR_HOSTS = {"apkmirror.com"};

    /** Search results (searching by package name): release titles and links, newest first. */
    private static final String MIRROR_SEARCH = """
        (function(){var r=[];document.querySelectorAll('.appRow .appRowTitle a, h5.appRowTitle a').forEach(function(a){
          if(r.length<20)r.push({t:a.textContent.trim(),h:a.href});});
        return r.length?JSON.stringify(r):'';})()""";

    /** Release page: does it belong to this package, and its variants (badge, architecture, Android, dpi). */
    private static final String MIRROR_RELEASE = """
        (function(){var pkg=%PKG%;%HAS%var rows=[];
        document.querySelectorAll('.variants-table .table-row').forEach(function(r){
          var a=r.querySelector('a.accent_color')||r.querySelector('a[href*="-download/"]');if(!a)return;
          var cells=[].map.call(r.querySelectorAll('.table-cell'),function(x){return x.innerText.replace(/\\s+/g,' ').trim();});
          var bd=r.querySelector('.apkm-badge');rows.push({h:a.href,c:cells,b:bd?bd.textContent.trim():''});});
        return JSON.stringify({ok:has(document.body.innerText,pkg),rows:rows});})()""";

    /** Variant page: package check and the "Download APK" button. */
    private static final String MIRROR_VARIANT = """
        (function(){var pkg=%PKG%;%HAS%var a=document.querySelector('a.downloadButton')||document.querySelector('a[href*="/download/?key="]');
        return JSON.stringify({ok:has(document.body.innerText,pkg),dl:a?a.href:''});})()""";

    /** Download page: the file link (it usually also starts by itself). */
    private static final String MIRROR_HOP = """
        (function(){var a=document.querySelector('#download-link')||document.querySelector('a[href*="download.php"]')
          ||document.querySelector('a[rel="nofollow"][href*="/download/"]');return a?a.href:'';})()""";

    private static void apkMirror(Browser b, App a, Result r) {
        String url = "https://www.apkmirror.com/?post_type=app_release&searchtype=apk&s=" + Uri.encode(a.pkg);
        b.eval(url, MIRROR_HOSTS, MIRROR_SEARCH, new Browser.Done() {
            @Override public void ok(String v) {
                List<String[]> results = new ArrayList<>();
                try {
                    JSONArray arr = new JSONArray(v == null ? "[]" : v);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        results.add(new String[]{o.optString("t"), o.optString("h")});
                    }
                } catch (Exception ignored) { }
                // Group by app (/apk/<developer>/<app>/) and keep each app's newest release that is not a test build.
                List<String[]> releases = Picks.selectReleases(results, Ver.isPre(a.version));
                if (releases.isEmpty()) { r.fail(b.s(R.string.f_none, "APKMirror")); return; }
                tryRelease(b, a, releases, 0, r);
            }
            @Override public void fail(String why) { r.fail(why); }
        });
    }

    /** Checks candidate apps one by one (at most three) until one is this package. */
    private static void tryRelease(Browser b, App a, List<String[]> rel, int i, Result r) {
        if (i >= rel.size() || i >= 3) { r.fail(b.s(R.string.f_nopkg, "APKMirror")); return; }
        String title = rel.get(i)[0];
        b.eval(rel.get(i)[1], MIRROR_HOSTS, js(MIRROR_RELEASE, a), new Browser.Done() {
            @Override public void ok(String v) {
                try {
                    JSONObject o = new JSONObject(v == null ? "{}" : v);
                    String variant = pickVariant(o.optJSONArray("rows"));
                    if (variant == null) { tryRelease(b, a, rel, i + 1, r); return; }
                    boolean pkgOnPage = o.optBoolean("ok");
                    b.eval(variant, MIRROR_HOSTS, js(MIRROR_VARIANT, a), new Browser.Done() {
                        @Override public void ok(String v2) {
                            try {
                                JSONObject p = new JSONObject(v2 == null ? "{}" : v2);
                                if (!pkgOnPage && !p.optBoolean("ok")) { tryRelease(b, a, rel, i + 1, r); return; }
                                String dl = p.optString("dl");
                                if (dl.isEmpty()) { r.fail(b.s(R.string.f_nobtn, "APKMirror")); return; }
                                r.found(new Found("APKMirror", Ver.fromTitle(title), dl, MIRROR_HOSTS, MIRROR_HOP, 2));
                            } catch (Exception e) { r.fail(b.s(R.string.f_bad, "APKMirror")); }
                        }
                        @Override public void fail(String why) { r.fail(why); }
                    });
                } catch (Exception e) { r.fail(b.s(R.string.f_bad, "APKMirror")); }
            }
            @Override public void fail(String why) { r.fail(why); }
        });
    }

    private static String pickVariant(JSONArray rows) {
        if (rows == null) return null;
        List<Picks.Variant> list = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject o = rows.optJSONObject(i);
            if (o == null) continue;
            JSONArray c = o.optJSONArray("c");
            list.add(new Picks.Variant(o.optString("h"), o.optString("b"),
                c != null && c.length() > 1 ? c.optString(1) : "", c != null && c.length() > 3 ? c.optString(3) : ""));
        }
        return Picks.pickVariant(list, Build.SUPPORTED_ABIS);
    }

    // ---- LiteAPKs -------------------------------------------------------------------------------

    private static final String[] LITE_HOSTS = {"liteapks.com"};

    /** Search results: article links (searching by app name; the package is checked on the app page). */
    private static final String LITE_SEARCH = """
        (function(){var seen={},r=[];document.querySelectorAll('article a[href],.post a[href],h2 a[href],h3 a[href]').forEach(function(a){
          var h=a.href.split('#')[0];if(h.indexOf('liteapks.com/')<0||h.indexOf('/download/')>=0||!/\\.html$/.test(h)||seen[h])return;
          seen[h]=1;if(r.length<6)r.push(h);});
        return r.length?JSON.stringify(r):'';})()""";

    /** App page: package check (Google Play link or text), version row, download button. */
    private static final String LITE_PAGE = """
        (function(){var pkg=%PKG%;%HAS%var ok=has(document.body.innerText,pkg);
        document.querySelectorAll('a[href*="play.google.com"]').forEach(function(a){if(has(a.href,'id='+pkg))ok=true;});
        var v='';var els=document.querySelectorAll('th,td,dt,dd,span,div,li,strong,b,p');
        for(var i=0;i<els.length&&!v;i++){var t=(els[i].childElementCount?'':els[i].textContent).trim().replace(/:$/,'');
          if(/^(version|sürüm)$/i.test(t)){var n=els[i].nextElementSibling;
            v=n?n.textContent:els[i].parentElement.textContent.replace(els[i].textContent,'');}}
        if(!v){var h=document.querySelector('h1');if(h)v=h.textContent;}
        var dl='';document.querySelectorAll('a[href*="/download/"]').forEach(function(a){if(!dl&&a.href.indexOf('liteapks.com/')>=0)dl=a.href;});
        return JSON.stringify({ok:ok,v:v,dl:dl});})()""";

    /** Download pages: a direct file link if there is one, otherwise the next /download/… step. */
    private static final String LITE_HOP = """
        (function(){var as=[].map.call(document.querySelectorAll('a[href]'),function(a){return a.href;})
          .filter(function(h){return h.indexOf('https://')===0;});
        var f=as.filter(function(h){return /\\.(apk|xapk|apks)(\\?|$)/i.test(h);});if(f.length)return f[0];
        var cur=location.href.split('#')[0].replace(/\\/$/,'');
        var d=as.filter(function(h){var x=h.split('#')[0].replace(/\\/$/,'');return x!==cur&&x.indexOf(cur)===0;});
        return d.length?d[0]:'';})()""";

    private static void liteApks(Browser b, App a, Result r) {
        b.eval("https://liteapks.com/?s=" + Uri.encode(a.label), LITE_HOSTS, LITE_SEARCH, new Browser.Done() {
            @Override public void ok(String v) {
                List<String> pages = new ArrayList<>();
                try { JSONArray arr = new JSONArray(v == null ? "[]" : v); for (int i = 0; i < arr.length(); i++) pages.add(arr.getString(i)); }
                catch (Exception ignored) { }
                if (pages.isEmpty()) { r.fail(b.s(R.string.f_none, "LiteAPKs")); return; }
                tryLite(b, a, pages, 0, r);
            }
            @Override public void fail(String why) { r.fail(why); }
        });
    }

    private static void tryLite(Browser b, App a, List<String> pages, int i, Result r) {
        if (i >= pages.size() || i >= 4) { r.fail(b.s(R.string.f_nopkg, "LiteAPKs")); return; }
        b.eval(pages.get(i), LITE_HOSTS, js(LITE_PAGE, a), new Browser.Done() {
            @Override public void ok(String v) {
                try {
                    JSONObject o = new JSONObject(v == null ? "{}" : v);
                    if (!o.optBoolean("ok")) { tryLite(b, a, pages, i + 1, r); return; }
                    String ver = Ver.clean(o.optString("v")), dl = o.optString("dl");
                    if (ver.isEmpty()) { r.fail(b.s(R.string.f_nover, "LiteAPKs")); return; }
                    if (dl.isEmpty()) { r.fail(b.s(R.string.f_nobtn, "LiteAPKs")); return; }
                    r.found(new Found("LiteAPKs", ver, dl, LITE_HOSTS, LITE_HOP, 3));
                } catch (Exception e) { r.fail(b.s(R.string.f_bad, "LiteAPKs")); }
            }
            @Override public void fail(String why) { r.fail(why); }
        });
    }

    // ---- helpers --------------------------------------------------------------------------------

    /**
     * has(text, pkg): the package name occurs as a whole name, so "org.app" does not match "org.app.beta"
     * (package names are letters, digits, '_' and '.').
     */
    private static final String HAS = "function has(t,p){var i=-1;while((i=t.indexOf(p,i+1))>=0){var a=t.charAt(i-1),b=t.charAt(i+p.length),"
        + "c=t.charAt(i+p.length+1);if(!/[A-Za-z0-9_.]/.test(a)&&!(/[A-Za-z0-9_]/.test(b)||(b==='.'&&/[A-Za-z0-9_]/.test(c))))return true;}return false;}";

    /** Puts the package name into a script as a JS string literal (and the {@link #HAS} helper where asked for). */
    private static String js(String script, App a) { return script.replace("%HAS%", HAS).replace("%PKG%", JSONObject.quote(a.pkg)); }
}
