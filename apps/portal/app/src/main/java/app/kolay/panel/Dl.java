package app.kolay.panel;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.WebView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.URLDecoder;

/** WebView indirmeleri (v1.3'ten taşındı, davranış aynı): DownloadManager, blob:/data: köprüsü. */
final class Dl {
    final Activity act;
    private final java.util.Set<Long> pending = new java.util.HashSet<>();
    Dl(Activity a) { act = a; }

    // ---- İndirme desteği (v1.3) ----
    // blob: ve data: URL indirmeleri için geçici Blob içeriğini köprüyle Android'e aktarır.
    static final String BLOB_SHIM = "(function(){if(window.__pdl)return;window.__pdl=1;var B={};"
        + "var c=URL.createObjectURL,r=URL.revokeObjectURL;"
        + "URL.createObjectURL=function(o){var u=c.apply(URL,arguments);if(o instanceof Blob)B[u]=o;return u};"
        + "URL.revokeObjectURL=function(u){setTimeout(function(){delete B[u]},60000);return r.apply(URL,arguments)};"
        + "function send(b,n){var f=new FileReader();f.onload=function(){PortalDl.save(f.result,n||'',b.type||'')};"
        + "f.onerror=function(){PortalDl.fail('read')};f.readAsDataURL(b)}"
        + "function grab(a){var h=a.href;if(h&&h.indexOf('blob:')==0&&B[h]&&a.hasAttribute('download')){send(B[h],a.download);return true}return false}"
        + "var k=HTMLAnchorElement.prototype.click;HTMLAnchorElement.prototype.click=function(){if(grab(this))return;return k.apply(this,arguments)};"
        + "var d=EventTarget.prototype.dispatchEvent;EventTarget.prototype.dispatchEvent=function(e){"
        + "if(e&&e.type=='click'&&this instanceof HTMLAnchorElement&&grab(this))return true;return d.apply(this,arguments)};"
        + "document.addEventListener('click',function(e){var a=e.target&&e.target.closest&&e.target.closest('a[download]');"
        + "if(a&&grab(a))e.preventDefault()},true);"
        + "window.__pdlGet=function(u){var b=B[u];if(b){send(b,'');return}"
        + "fetch(u).then(function(x){return x.blob()}).then(function(b){send(b,'')}).catch(function(){PortalDl.fail('blob')})};"
        + "})()";

    class DlBridge {
        @JavascriptInterface public void save(String dataUrl, String name, String mime) {
            try {
                int i = dataUrl.indexOf(',');
                byte[] data = Base64.decode(dataUrl.substring(i + 1), Base64.DEFAULT);
                if (mime == null || mime.isEmpty()) mime = "application/octet-stream";
                if (name == null || name.isEmpty()) name = URLUtil.guessFileName(null, null, mime);
                String saved = saveBytes(clean(name), mime, data);
                toast(Language.text("Downloaded: ", "İndirildi: ") + saved + Language.text(" (Downloads)", " (İndirilenler)"));
            } catch (Exception e) { toast(Language.text("Download failed: ", "İndirme başarısız: ") + e.getMessage()); }
        }
        @JavascriptInterface public void fail(String reason) {
            toast("read".equals(reason)
                ? Language.text("Cannot read download", "İndirme okunamadı")
                : Language.text("Cannot fetch download", "İndirme alınamadı"));
        }
        @JavascriptInterface public void openSettings() {
            if (act instanceof MainActivity) act.runOnUiThread(((MainActivity) act)::openSettingsFromWeb);
        }
        @JavascriptInterface public void tema(String id) {
            if (act instanceof MainActivity) act.runOnUiThread(() -> ((MainActivity) act).themeFromWeb(id));
        }
        @JavascriptInterface public void openRemote(String which) {
            if (act instanceof MainActivity) act.runOnUiThread(() -> ((MainActivity) act).openRemoteFromWeb(which));
        }
    }

    void toast(String m) { act.runOnUiThread(() -> Toast.makeText(act, m, Toast.LENGTH_LONG).show()); }

    static String clean(String n) {
        n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        return n.isEmpty() ? "indirme" : n;
    }

    // Content-Disposition: önce filename*=UTF-8''..., sonra filename="..."
    static String fileName(String url, String cd, String mime) {
        if (cd != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("filename\\*\\s*=\\s*([^']*)'[^']*'([^;]+)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(cd);
            if (m.find()) try {
                return clean(URLDecoder.decode(m.group(2).trim().replace("+", "%2B"), m.group(1).isEmpty() ? "UTF-8" : m.group(1)));
            } catch (Exception ignored) {}
            m = java.util.regex.Pattern.compile("filename\\s*=\\s*\"([^\"]*)\"|filename\\s*=\\s*([^;]+)",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(cd);
            if (m.find()) {
                String f = m.group(1) != null ? m.group(1) : m.group(2).trim();
                if (!f.isEmpty()) return clean(f);
            }
        }
        return clean(URLUtil.guessFileName(url, cd, mime));
    }

    boolean needLegacyPerm() {
        if (android.os.Build.VERSION.SDK_INT >= 29) return false;
        if (act.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return false;
        act.runOnUiThread(() -> act.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7));
        toast(Language.text("Grant storage access and try again", "Depolama izni verip indirmeyi tekrar deneyin"));
        return true;
    }

    String saveBytes(String name, String mime, byte[] data) throws Exception {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri u = act.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new Exception(Language.text("cannot create entry", "kayıt oluşturulamadı"));
            try (OutputStream o = act.getContentResolver().openOutputStream(u)) { o.write(data); }
            return name;
        }
        if (needLegacyPerm()) throw new Exception(Language.text("permission denied", "izin yok"));
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        dir.mkdirs();
        File f = new File(dir, name);
        String base = name, ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
        for (int n = 1; f.exists(); n++) f = new File(dir, base + " (" + n + ")" + ext);
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); }
        android.media.MediaScannerConnection.scanFile(act, new String[]{f.getAbsolutePath()}, new String[]{mime}, null);
        return f.getName();
    }

    void download(WebView web, String url, String ua, String cd, String mime) {
        if (url.startsWith("blob:")) {
            web.evaluateJavascript("window.__pdlGet&&window.__pdlGet(" + org.json.JSONObject.quote(url) + ")", null);
            return;
        }
        if (url.startsWith("data:")) { new DlBridge().save(url, "", mime); return; }
        if (needLegacyPerm()) return;
        try {
            String name = fileName(url, cd, mime);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            String ck = CookieManager.getInstance().getCookie(url);
            if (ck != null) r.addRequestHeader("Cookie", ck);
            r.addRequestHeader("User-Agent", ua);
            String ref = web.getUrl();
            if (ref != null) r.addRequestHeader("Referer", ref);
            if (mime != null && !mime.isEmpty()) r.setMimeType(mime);
            r.setTitle(name);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            long id = ((DownloadManager) act.getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(r);
            if (id > 0) pending.add(id);
            toast(Language.text("Downloading: ", "İndiriliyor: ") + name);
        } catch (Exception e) { toast(Language.text("Cannot start download: ", "İndirme başlatılamadı: ") + e.getMessage()); }
    }


    final BroadcastReceiver dlDone = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(i.getAction())) return;
            long id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (id <= 0 || !pending.contains(id)) return;
            DownloadManager dm = (DownloadManager) act.getSystemService(Context.DOWNLOAD_SERVICE);
            try (Cursor q = dm.query(new DownloadManager.Query().setFilterById(id))) {
                if (q == null || !q.moveToFirst()) return;
                int status = q.getColumnIndex(DownloadManager.COLUMN_STATUS);
                int title = q.getColumnIndex(DownloadManager.COLUMN_TITLE);
                if (status < 0 || title < 0) return;
                int st = q.getInt(status);
                if (st != DownloadManager.STATUS_SUCCESSFUL && st != DownloadManager.STATUS_FAILED) return;
                pending.remove(id);
                String t = q.getString(title);
                if (st == DownloadManager.STATUS_SUCCESSFUL) toast(Language.text("Downloaded: ", "İndirildi: ") + t + Language.text(" (Downloads)", " (İndirilenler)"));
                else toast(Language.text("Download failed: ", "İndirme başarısız: ") + t);
            } catch (Exception ignored) {}
        }
    };
}
