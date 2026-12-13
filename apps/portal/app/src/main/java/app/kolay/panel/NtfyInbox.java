package app.kolay.panel;

/** İlk sonlu sorgu sessizdir. Canlı akış ve arka plan sorguları aynı kimlik denetimini kullanır. */
final class NtfyInbox {
    interface Insert { boolean save(NtfyMsg message, boolean read); }

    private final Insert insert;
    private final boolean history;
    private long since;

    NtfyInbox(Insert insert, long since, long now) {
        this.insert = insert;
        history = since == 0;
        this.since = history ? now : since;
    }

    String query(boolean live) {
        // Aynı saniyedeki diğer mesajları da al. Tekrarları SQLite birincil anahtarı eler.
        return "?since=" + (history ? "all" : Long.toString(Math.max(1, since - 1)))
            + (history || !live ? "&poll=1" : "");
    }

    long since() { return since; }

    NtfyMsg accept(String line) {
        NtfyMsg m = NtfyMsg.parse(line);
        if (m == null || m.id.isEmpty()) return null;
        boolean added = insert.save(m, history);
        since = Math.max(since, m.time);
        return added && !history ? m : null;
    }
}
