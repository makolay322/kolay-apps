package io.github.makolay322.link;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;

public class MainActivity extends Activity {
    private TextView results;
    private Button permission;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            (prefs, key) -> refresh();

    private static SharedPreferences history(Context context) {
        return context.getSharedPreferences("results", MODE_PRIVATE);
    }

    static void record(Context context, String result) {
        Log.i("LinkTest", result);
        SharedPreferences prefs = history(context);
        String time = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(new Date());
        String previous = prefs.getString("log", "");
        prefs.edit().putString("log", time + "  " + result + "\n\n"
                + previous.substring(0, Math.min(3000, previous.length()))).apply();
    }

    static void showLength(Activity activity, String source, CharSequence text) {
        String result = source + (text == null ? " • metin yok" : " • uzunluk " + text.length());
        record(activity, result);
        android.widget.Toast.makeText(activity, result, android.widget.Toast.LENGTH_SHORT).show();
        activity.finish();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad * 2, pad, pad);
        TextView title = new TextView(this);
        title.setText("Link • Pano denemesi");
        title.setTextSize(22);
        layout.addView(title);
        permission = new Button(this);
        permission.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        layout.addView(permission);
        Button write = new Button(this);
        write.setText("Panoya test metni yaz");
        write.setOnClickListener(v -> startForegroundService(new Intent(this, ClearService.class)));
        layout.addView(write);
        ScrollView scroll = new ScrollView(this);
        results = new TextView(this);
        scroll.addView(results);
        layout.addView(scroll);
        setContentView(layout);
    }

    private void refresh() {
        permission.setText("Üzerinde göster izni • " + (Settings.canDrawOverlays(this) ? "var" : "yok"));
        results.setText(history(this).getString("log", ""));
    }

    @Override public void onResume() {
        super.onResume();
        history(this).registerOnSharedPreferenceChangeListener(listener);
        refresh();
    }

    @Override public void onPause() {
        history(this).unregisterOnSharedPreferenceChangeListener(listener);
        super.onPause();
    }
}
