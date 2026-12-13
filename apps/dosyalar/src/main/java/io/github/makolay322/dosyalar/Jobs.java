package io.github.makolay322.dosyalar;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.IOException;

/**
 * Runs long operations one at a time on their own thread (later ones wait in a queue), with a progress sheet (cancel and
 * "Arka planda sürdür" buttons) and the conflict question. The sheet can be hidden while the job keeps running; {@link #chip}
 * shows the state on a screen and reopens the sheet. All state and all listeners live on the main thread.
 */
public final class Jobs {
    private static final ExecutorService RUN = Executors.newSingleThreadExecutor();
    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static final List<Runnable> LISTENERS = new ArrayList<>();
    private static final ExecutorService JOURNAL = Executors.newSingleThreadExecutor();
    private static final List<JobStore.Task> PAUSED = new ArrayList<>();
    private static JobStore store;
    private static Job cur;
    private static volatile boolean resumed;   // the activity is in the foreground (set by Entry); conflicts are not asked otherwise

    private Jobs() {}

    /** Called by the activity's onResume / onPause. */
    public static void resumed(boolean r) { resumed = r; }

    public static boolean busy() { return cur != null; }

    /** e.g. "Kopyalanıyor · %42 · Sırada: 2"; "" when idle. */
    static String status() {
        Job j = cur;
        if (j == null) return "";
        String s = j.title;
        if (j.total > 0) s += " · %" + (int) Math.min(100, j.done * 100 / j.total);
        if (!QUEUE.isEmpty()) s += " · Sırada: " + QUEUE.size();
        return s;
    }

    /** {@code r} runs on the main thread whenever the state or progress changes. Always {@link #unlisten} (screen onDestroy). */
    static void listen(Runnable r) { if (!LISTENERS.contains(r)) LISTENERS.add(r); }

    static void unlisten(Runnable r) { LISTENERS.remove(r); }

    /** A listener that runs {@code r} each time the queue becomes idle (a job ended). */
    static Runnable onIdle(Runnable r) {
        boolean[] was = {busy()};
        return () -> { boolean b = busy(); if (was[0] && !b) r.run(); was[0] = b; };
    }

    private static void changed() { for (Runnable r : new ArrayList<>(LISTENERS)) r.run(); }

    /** A small status surface (hidden while idle); tapping it reopens the progress sheet. Listens only while attached. */
    static View chip(Ctx c) {
        TextView t = Ui.text(c, "", 14, c.p.onPrimarySoft, 600);
        t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setClickable(true);
        t.setPadding(c.dp(16), 0, c.dp(16), 0);
        Ui.fillSurface(c, t, c.p.primarySoft, 16);
        t.setVisibility(View.GONE);
        Runnable refresh = () -> {
            boolean b = busy() || !PAUSED.isEmpty();
            if (b) t.setText(busy() ? status() : "Yarım kalan işlemler · " + PAUSED.size());
            t.setVisibility(b ? View.VISIBLE : View.GONE);
        };
        t.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { listen(refresh); refresh.run(); }
            @Override public void onViewDetachedFromWindow(View v) { unlisten(refresh); }
        });
        t.setOnClickListener(v -> showQueue(c));
        t.setLayoutParams(Ui.lp(-1, c.dp(48), c.dp(Ui.GUTTER), 0, c.dp(Ui.GUTTER), c.dp(8)));
        return t;
    }

    static void restore(Ctx c) {
        if (store != null) return;
        store = new JobStore(c.a);
        JOURNAL.execute(() -> {
            try {
                List<JobStore.Task> pending = store.pending();
                c.ui.post(() -> { PAUSED.addAll(pending); changed(); });
            } catch (Exception e) {
                c.ui.post(() -> Files.toast(c, "İşlem kuyruğu okunamadı"));
            }
        });
    }

    static void run(Ctx c, JobStore.Task task, Runnable after) {
        restore(c);
        JOURNAL.execute(() -> {
            try { store.add(task); }
            catch (RuntimeException e) {
                c.ui.post(() -> Files.toast(c, "Kuyruğa kaydedilemedi. İşlem başlatılmadı."));
                return;
            }
            c.ui.post(() -> enqueue(new Job(c, task, after)));
        });
    }

    private static void enqueue(Job j) {
        if (cur == null) j.start();
        else { QUEUE.add(j); Files.toast(j.c, "Sıraya alındı"); changed(); }
    }

    private static void forget(Ctx c, JobStore.Task task) {
        JOURNAL.execute(() -> {
            try { store.remove(task); }
            catch (RuntimeException e) {
                c.ui.post(() -> { PAUSED.add(task); changed(); Files.toast(c, "Kayıt kaldırılamadı"); });
            }
        });
        changed();
    }

    private static void showQueue(Ctx c) {
        if (cur != null && QUEUE.isEmpty() && PAUSED.isEmpty()) { cur.showSheet(c); return; }
        Sheet sh = new Sheet(c, "İşlem kuyruğu");
        Job active = cur;
        if (active != null) sh.row(status(), Icon.Kind.REFRESH, false, () -> active.showSheet(c));
        for (Job job : QUEUE) {
            sh.text(job.title + "\n" + job.task.description(c));
            sh.row("Sıradan çıkar", Icon.Kind.TRASH, false, () -> {
                if (QUEUE.remove(job)) forget(c, job.task);
            });
        }
        if (!PAUSED.isEmpty()) sh.text("Yarım kalan işlemler tamamlanan öğelerden sonra devam eder. Başlamadan önce kaynak ve hedefi kontrol et.");
        for (JobStore.Task t : PAUSED) {
            sh.text(t.kind.title + "\n" + t.description(c));
            if (t.expired()) {
                sh.text("Paylaşım süresi doldu. Geçici kopyayı temizledikten sonra kalan öğeleri yeniden paylaş.");
                sh.row("Geçici kaydı temizle", Icon.Kind.REFRESH, false, () -> {
                    if (PAUSED.remove(t)) enqueue(new Job(c, t, () -> {}));
                });
                continue;
            }
            boolean deletes = t.kind == JobStore.Kind.DELETE;
            sh.row("Yeniden dene", Icon.Kind.REFRESH, false, () ->
                Sheet.confirm(c, deletes ? "Kalıcı silme sürdürülsün mü?" : "İşlem sürdürülsün mü?",
                    t.description(c) + (t.stage == null ? "" : "\nVarsa bu geçici kopya silinip yeniden oluşturulacak.")
                        + (deletes ? "\nBu işlem geri alınamaz." : ""), deletes ? "Sil" : "Sürdür", deletes, () -> {
                        if (PAUSED.remove(t)) enqueue(new Job(c, t, () -> {}));
                    }));
            sh.row("Kuyruktan kaldır", Icon.Kind.TRASH, false, () -> { if (PAUSED.remove(t)) forget(c, t); });
        }
        sh.show();
    }

    private static final class Job {
        final Ctx c;
        final String title, verb;
        final JobStore.Task task;
        final Runnable after;
        final AtomicBoolean cancel = new AtomicBoolean();   // set on the UI thread, read by the worker
        final Object[] last = new Object[3];                // name, done, total (latest; read on the UI thread)
        boolean posted, finished, needsAnswer;
        Sheet conflict;
        long done, total;
        // the sheet, while shown (null when hidden)
        Sheet s; Ctx sc; TextView name, pct, stop; View fill;

        Job(Ctx c, JobStore.Task task, Runnable after) {
            this.c = c;
            this.task = task;
            title = task.kind.title;
            verb = task.kind.verb;
            this.after = after;
        }

        void cancelIt() {
            cancel.set(true);
            if (stop != null) { stop.setText("İptal ediliyor…"); stop.setEnabled(false); }
        }

        void hideSheet() {
            Sheet x = s;
            s = null; sc = null; name = null; pct = null; stop = null; fill = null;   // no view of a gone activity is kept
            if (x != null) x.dismiss();
        }

        void showSheet(Ctx cc) {
            if (s != null && (sc.a.isDestroyed() || !s.d.isShowing())) hideSheet();
            if (s != null || finished || cc.a.isDestroyed() || cc.a.isFinishing()) return;
            Sheet sh = new Sheet(cc, title);
            sh.text(task.description(cc));
            name = sh.text("Hazırlanıyor…");
            name.setSingleLine(true); name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            FrameLayout track = new FrameLayout(cc.a);
            track.setBackground(Ui.rounded(cc, cc.p.surface2, 4));
            fill = new View(cc.a);
            fill.setBackground(Ui.rounded(cc, cc.p.primary, 4));
            fill.setPivotX(0);
            track.addView(fill, new FrameLayout.LayoutParams(-1, -1));
            sh.body.addView(track, Ui.lp(-1, cc.dp(8), 0, 0, 0, cc.dp(8)));
            pct = Ui.text(cc, "", 13, cc.p.muted, 400);
            sh.body.addView(pct, Ui.lp(-1, -2, 0, 0, 0, cc.dp(10)));
            if (android.os.Build.VERSION.SDK_INT >= 33 && cc.a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                TextView notify = Ui.button(cc, "İlerleme bildirimini aç", Ui.Style.GHOST, null);
                notify.setOnClickListener(v -> {
                    notify.setVisibility(View.GONE);
                    cc.a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 4111);
                });
                sh.body.addView(notify, Ui.lp(-1, cc.dp(Ui.H_GHOST)));
            }
            TextView bg = Ui.button(cc, "Arka planda sürdür", Ui.Style.GHOST, null);
            bg.setOnClickListener(v -> hideSheet());
            sh.body.addView(bg, Ui.lp(-1, cc.dp(Ui.H_GHOST), 0, 0, 0, cc.dp(8)));
            stop = Ui.button(cc, "İptal", Ui.Style.TONAL, null);
            stop.setOnClickListener(v -> cancelIt());
            sh.body.addView(stop, Ui.lp(-1, cc.dp(Ui.H_GHOST)));
            sh.d.setCancelable(false);   // back = cancel; the sheet stays until the worker has stopped
            sh.d.setOnKeyListener((d, code, e) -> {
                if (code != android.view.KeyEvent.KEYCODE_BACK) return false;
                if (e.getAction() == android.view.KeyEvent.ACTION_UP) cancelIt();
                return true;
            });
            s = sh; sc = cc;
            sh.show();
            paint();
        }

        void paint() {
            synchronized (last) { posted = false; }
            if (sc != null && sc.a.isDestroyed()) { s = null; sc = null; name = null; pct = null; stop = null; fill = null; }
            synchronized (last) {
                if (last[0] != null && name != null) name.setText((String) last[0]);
                done = last[1] == null ? 0 : (Long) last[1]; total = last[2] == null ? 0 : (Long) last[2];
                if (fill != null) fill.setScaleX(total > 0 ? Math.min(1f, done / (float) total) : 0);
                if (pct != null) pct.setText(total <= 0 ? (done > 0 ? Files.size(done) : "") : task.kind == JobStore.Kind.DELETE
                    ? done + " / " + total : Files.size(done) + " / " + Files.size(total));
                TransferService.progress((String) last[0], done, total);
            }
            changed();
        }

        void start() {
            cur = this;
            showSheet(c);
            // Longer jobs continue with the screen off / app in the background (foreground service with its own İptal).
            TransferService.begin(c.a, title, () -> c.ui.post(() -> { if (!finished) cancelIt(); }));
            Ops.Progress p = new Ops.Progress() {
                long lastPost;
                final int startAt = task.offset;

                @Override public void staging(String path) throws IOException {
                    store.staging(task, path);
                }

                @Override public void completed(int count) throws IOException {
                    store.checkpoint(task, startAt + count, null, null);
                }
                @Override public void replacing(String original, String backup) throws IOException {
                    store.checkpoint(task, task.offset, original, backup);
                }
                @Override public void update(String n, long d, long t) {
                    synchronized (last) {
                        last[0] = n; last[1] = d; last[2] = t;
                        long now = System.currentTimeMillis();
                        if (posted || now - lastPost < 80) return;
                        posted = true; lastPost = now;
                    }
                    c.ui.post(Job.this::paint);
                }
                @Override public boolean cancelled() { return cancel.get(); }
            };
            Ops.Resolver r = new Ops.Resolver() {
                Ops.Conflict files, directories;
                @Override public Ops.Conflict resolve(FileItem ex, FileItem in) {
                    Ops.Conflict all = ex.dir ? directories : files;
                    if (ex.dir == in.dir && all != null) return all;
                    Ops.Conflict[] pick = {null};
                    boolean[] remember = {false};
                    CountDownLatch l = new CountDownLatch(1);
                    c.ui.post(() -> {
                        if (!resumed || c.a.isDestroyed() || cancel.get()) { l.countDown(); return; }
                        conflict = ask(c, ex, in, (k, rem) -> { pick[0] = k; remember[0] = rem; l.countDown(); });
                    });
                    try {
                        // The sheet can vanish without an answer (activity re-created, notification "İptal"): never wait forever,
                        // or the single worker and the foreground service would stay stuck.
                        while (!l.await(500, TimeUnit.MILLISECONDS)) {
                            if (cancel.get() || !resumed || c.a.isDestroyed()) break;
                        }
                    } catch (InterruptedException e) { Thread.currentThread().interrupt(); cancel.set(true); }
                    Ops.Conflict k = pick[0];
                    if (k == null) {
                        needsAnswer = !cancel.get() && (!resumed || c.a.isDestroyed() || c.a.isFinishing());
                        cancel.set(true);
                        return Ops.Conflict.SKIP;
                    }
                    if (remember[0] && ex.dir == in.dir) {
                        if (ex.dir) directories = k; else files = k;
                    }
                    return k;
                }
            };
            RUN.execute(() -> {
                Ops.Result res;
                try {
                    res = task.execute(c, p, r);
                    if (needsAnswer) res.errors.add("Aynı adlı öğe bulundu. Kuyruktan sürdürüp bir seçenek belirle.");
                    if (res.errors.isEmpty() && task.backup == null) store.remove(task);
                } catch (IOException e) {
                    res = new Ops.Result();
                    res.errors.add(e.getMessage());
                } catch (RuntimeException e) {
                    res = new Ops.Result();
                    res.errors.add("İşlem durdu. Erişimi ve boş alanı kontrol et.");
                }
                Ops.Result fr = res;
                c.ui.post(() -> finish(fr));
            });
            changed();
        }

        void finish(Ops.Result fr) {
            finished = true;
            if (conflict != null && conflict.d.isShowing()) conflict.dismiss();
            boolean paused = (!fr.errors.isEmpty() || task.backup != null) && task.offset < task.paths.size();
            if (paused) PAUSED.add(task);
            task.rescan(c.a.getApplicationContext());
            Job next = QUEUE.poll();
            cur = null;
            if (next == null) TransferService.end();   // with a job waiting the service just carries on
            hideSheet();
            if (!c.a.isDestroyed()) {   // activity re-created meanwhile (e.g. dark mode switch): its pool and views are gone
                if (!fr.errors.isEmpty()) {
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; i < fr.errors.size() && i < 15; i++) b.append("• ").append(fr.errors.get(i)).append('\n');
                    if (fr.errors.size() > 15) b.append("… ve ").append(fr.errors.size() - 15).append(" hata daha");
                    String heading = fr.done > 0 ? fr.done + " öğe " + verb + ", bazıları yapılamadı" : "İşlem yapılamadı";
                    if (paused && !task.expired()) {
                        Sheet sh = new Sheet(c, heading);
                        sh.text(b.toString().trim());
                        boolean deletes = task.kind == JobStore.Kind.DELETE;
                        sh.row("Yeniden dene", Icon.Kind.REFRESH, false, () -> {
                            Runnable resume = () -> { if (PAUSED.remove(task)) enqueue(new Job(c, task, after)); };
                            if (deletes) Sheet.confirm(c, "Kalıcı silme sürdürülsün mü?",
                                task.description(c) + "\nBu işlem geri alınamaz.", "Sil", true, resume);
                            else resume.run();
                        });
                        TextView ok = Ui.button(c, "Tamam", Ui.Style.TONAL, null);
                        ok.setOnClickListener(v -> sh.dismiss());
                        sh.body.addView(ok, Ui.lp(-1, c.dp(Ui.H_GHOST), 0, c.dp(4), 0, 0));
                        sh.show();
                    } else Sheet.info(c, heading, b.toString().trim());
                } else if (task.expired()) Files.toast(c, "Geçici kayıt temizlendi. Kalan öğeleri yeniden paylaş.");
                else if (fr.cancelled) Files.toast(c, "İptal edildi" + (fr.done > 0 ? " (" + fr.done + " öğe " + verb + ")" : ""));
                else Files.toast(c, fr.done + " öğe " + verb + (fr.skipped > 0 ? ", " + fr.skipped + " atlandı" : ""));
                if (!fr.cancelled && fr.errors.isEmpty()) after.run();
            }
            if (next != null) { if (cur == null) next.start(); else QUEUE.addFirst(next); }   // after() may itself have started a job
            changed();
        }
    }

    interface Answer { void pick(Ops.Conflict k, boolean all); }

    private static Sheet ask(Ctx c, FileItem ex, FileItem in, Answer a) {
        Sheet s = new Sheet(c, "“" + ex.name + "” zaten var");
        boolean[] answered = {false}, all = {false};
        s.text(ex.dir != in.dir ? "Aynı adda farklı türde bir öğe var." : ex.dir ? "Hedefte aynı adlı bir klasör var. Birleştirirsen içindeki aynı adlı dosyalar için ayrıca sorulur."
            : "Hedefteki: " + Files.size(ex.size) + ", " + Files.date(ex.modified) + "\nGelen: " + Files.size(in.size) + ", " + Files.date(in.modified));
        if (ex.dir == in.dir) s.toggle(ex.dir ? "Tüm klasörlere uygula" : "Tüm dosyalara uygula", false, v -> all[0] = v);
        Ops.Conflict[] ks = {Ops.Conflict.REPLACE, Ops.Conflict.SKIP, Ops.Conflict.KEEP_BOTH};
        String[] ls = {ex.dir ? "Birleştir" : "Değiştir", "Atla", "İkisini de tut"};
        Icon.Kind[] is = {Icon.Kind.REFRESH, Icon.Kind.CHEVRON, Icon.Kind.COPY};
        for (int i = ex.dir == in.dir ? 0 : 1; i < ks.length; i++) {
            Ops.Conflict k = ks[i];
            s.row(ls[i], is[i], false, () -> { answered[0] = true; a.pick(k, all[0]); });
        }
        s.d.setCanceledOnTouchOutside(false);
        s.d.setOnDismissListener(d -> { if (!answered[0]) { answered[0] = true; a.pick(null, false); } });   // back = cancel the job
        s.show();
        if (!s.d.isShowing() && !answered[0]) { answered[0] = true; a.pick(null, false); }   // activity gone: cancel, never leave the worker waiting
        return s;
    }
}
