package io.github.makolay322.dosyalar;

import static io.github.makolay322.core.ui.R.string.core_ui_language_tag;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Everything a screen needs: host services, theme, navigation, a UI handler and a background pool. */
public final class Ctx {
    public final Activity a;
    public final Palette p;
    public final Handler ui = new Handler(Looper.getMainLooper());
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    public final ExecutorService io = POOL;
    public Nav nav;
    /** The activity's content root (screens, snackbars). Set by {@link Nav}. */
    public android.widget.FrameLayout root;
    /** Current system bar + keyboard insets in px (top: status bar, bottom: navigation bar or keyboard). */
    public final android.graphics.Rect insets = new android.graphics.Rect();

    public Ctx(Activity activity, Palette p) {
        this.a = activity;
        this.p = p;
        Label.use(activity.getString(core_ui_language_tag));
    }

    private Ctx(Ctx base, Palette p) {
        this.a = base.a; this.p = p;
        this.nav = base.nav; this.root = base.root;
        this.insets.set(base.insets);
    }

    /** Lightweight copy sharing the activity, pool and navigation with a different {@link Palette} (e.g. dark overlay on light theme). */
    public Ctx withPalette(Palette p) { return new Ctx(this, p); }

    /** Status bar icons dark (for light backgrounds) or light (over the home hero / dark theme). */
    public void lightBars(boolean darkIcons) {
        // enableEdgeToEdge sets the appearance through the insets controller (following the system night mode), which
        // overrides the legacy systemUiVisibility flags; the in-app light theme must use the same channel.
        androidx.core.view.WindowInsetsControllerCompat bars =
            new androidx.core.view.WindowInsetsControllerCompat(a.getWindow(), a.getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(darkIcons);
        bars.setAppearanceLightNavigationBars(!p.dark);
    }

    public int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics())); }
}
