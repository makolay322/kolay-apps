package app.kolay.panel;

/** Tema kimlikleri, adları ve sabit paletleri (saf Java; web ui-kit ile aynı değerler). "sistem" paleti Th'de: cihaz açık/koyusunu izler. */
final class Palet {
    private Palet() {}
    static final String[] IDS = {"sistem", "takimyildiz", "uzay", "mor", "gravur", "kutup", "derin", "yagmur", "kar", "bocek", "neon", "sakura", "col", "fosfor", "dalga"};
    private static final String[][] NAMES = {
        {"System", "Sistem"},
        {"Constellation", "Takımyıldız"},
        {"Space", "Uzay"},
        {"Violet Sky", "Mor Gök"},
        {"Engraving", "Gravür"},
        {"Northern Lights", "Kutup Işığı"},
        {"Deep Sea", "Derin Deniz"},
        {"Rainy Night", "Yağmurlu Gece"},
        {"Snow Forest", "Kar Ormanı"},
        {"Fireflies", "Ateş Böcekleri"},
        {"Neon Sunset", "Neon Gün Batımı"},
        {"Sakura", "Sakura"},
        {"Desert Night", "Çöl Gecesi"},
        {"Phosphor Terminal", "Fosfor Terminal"},
        {"Great Wave", "Büyük Dalga"},
    };
    /* sıra: bg surface surface2 well line ink ink2 ink3 accent accentInk onAccent accentSoft ok warn danger info */
    private static final int[][] COLORS = {
        {0xFF100E1A, 0xFF1C1930, 0xFF28233F, 0xFF0D0B17, 0x24C8BEFF, 0xFFECE9FF, 0xFFB7B1D9, 0xFFA19BCB, 0xFFB6A4FF, 0xFFC3B5FF, 0xFF17132B, 0x29B6A4FF, 0xFF8FF0C4, 0xFFFFD27F, 0xFFFFA3A3, 0xFF7FD1FF},   // takimyildiz
        {0xFF030207, 0xFF15111A, 0xFF211B28, 0xFF0A070F, 0x29F3E9DC, 0xFFF3E9DC, 0xFFC8BBB0, 0xFFA99C94, 0xFFF0946A, 0xFFF0946A, 0xFF1C0C04, 0x29F0946A, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // uzay
        {0xFF160C2E, 0xFF241545, 0xFF321F5C, 0xFF100822, 0x29F2EBFF, 0xFFF2EBFF, 0xFFC9BBEA, 0xFFAD9FD2, 0xFFD3A6FF, 0xFFD3A6FF, 0xFF23093F, 0x29D3A6FF, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // mor
        {0xFF100F0F, 0xFF171414, 0xFF241F1D, 0xFF0B0A0A, 0x29F2E6C9, 0xFFF2E6C9, 0xFFCFC3A8, 0xFFB3A892, 0xFFD2303A, 0xFFDE736F, 0xFFFFF8E8, 0x29D2303A, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // gravur
        {0xFF04101A, 0xFF0C1C2A, 0xFF15293A, 0xFF020A12, 0x29E9FBF6, 0xFFE9FBF6, 0xFFB2D4CF, 0xFF93B8B6, 0xFF6EF2C2, 0xFF6EF2C2, 0xFF03241A, 0x296EF2C2, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // kutup
        {0xFF032330, 0xFF083545, 0xFF0E485A, 0xFF021A24, 0x29E6FBFF, 0xFFE6FBFF, 0xFFA9D9E4, 0xFF8FC0CC, 0xFFFFB454, 0xFFFCBD69, 0xFF2B1800, 0x29FFB454, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // derin
        {0xFF0E131B, 0xFF19212D, 0xFF243040, 0xFF090D13, 0x29E8EEF7, 0xFFE8EEF7, 0xFFB4C0D0, 0xFF98A6B8, 0xFFFFC861, 0xFFFFC861, 0xFF261900, 0x29FFC861, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // yagmur
        {0xFF14202E, 0xFF1F2E40, 0xFF2B3D52, 0xFF0E1823, 0x29F1F6FC, 0xFFF1F6FC, 0xFFC0CFE0, 0xFFA2B4C8, 0xFFFF8F7A, 0xFFFCA99A, 0xFF2E0A03, 0x29FF8F7A, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // kar
        {0xFF0B140E, 0xFF142118, 0xFF1E3023, 0xFF070E09, 0x29EEF6E6, 0xFFEEF6E6, 0xFFBFD0B4, 0xFFA2B598, 0xFFE6E85A, 0xFFE6E85A, 0xFF202100, 0x29E6E85A, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // bocek
        {0xFF130A26, 0xFF21113D, 0xFF2F1A54, 0xFF0C0519, 0x29FDEEFF, 0xFFFDEEFF, 0xFFD3B7E8, 0xFFB79BD0, 0xFFFF5FA8, 0xFFFF70B2, 0xFF2B0016, 0x29FF5FA8, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // neon
        {0xFFFDF1F2, 0xFFFFFAFA, 0xFFF8E3E7, 0xFFFBE9EC, 0x293A2029, 0xFF3A2029, 0xFF684650, 0xFF765660, 0xFFB12A57, 0xFFA02951, 0xFFFFFFFF, 0x29B12A57, 0xFF02694A, 0xFF7A5200, 0xFFB00D24, 0xFF015A88},   // sakura
        {0xFF171226, 0xFF261D36, 0xFF362A48, 0xFF100C1C, 0x29FBF0DC, 0xFFFBF0DC, 0xFFD5C3A8, 0xFFB9A890, 0xFFF2A65A, 0xFFF2A65A, 0xFF2B1400, 0x29F2A65A, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // col
        {0xFF020A04, 0xFF08160B, 0xFF102413, 0xFF010602, 0x29B8FFC4, 0xFFB8FFC4, 0xFF86D894, 0xFF6FBC7D, 0xFF39FF6E, 0xFF39FF6E, 0xFF002B0C, 0x2939FF6E, 0xFF7EE2A8, 0xFFFFD27F, 0xFFFF9D9D, 0xFF8FD0FF},   // fosfor
        {0xFFF3EAD7, 0xFFFDF8EA, 0xFFE9DCC0, 0xFFEFE3CA, 0x2915253D, 0xFF15253D, 0xFF3D4D66, 0xFF54627A, 0xFF1D4F8C, 0xFF1D4F8C, 0xFFFFFFFF, 0x291D4F8C, 0xFF02694A, 0xFF7A5200, 0xFFB00D24, 0xFF015A88},   // dalga
    };

    static int index(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return -1;
    }
    static String name(String id) {
        int i = Math.max(0, index(id));
        return Language.text(NAMES[i][0], NAMES[i][1]);
    }
    /** "sistem" ve bilinmeyen kimlik için null. */
    static int[] colors(String id) {
        int i = index(id);
        return i <= 0 ? null : COLORS[i - 1];
    }
}
