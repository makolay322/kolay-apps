package io.github.makolay322.haber

internal data class Source(val topic: String, val name: String, val url: String)

internal val sources = listOf(
    Source("Gündem", "TRT Haber", "https://www.trthaber.com/gundem_articles.rss"),
    Source("Gündem", "NTV", "https://www.ntv.com.tr/turkiye.rss"),
    Source("Dünya", "DW Türkçe", "https://rss.dw.com/rdf/rss-tur-all"),
    Source("Dünya", "BBC Türkçe", "https://feeds.bbci.co.uk/turkce/rss.xml"),
    Source("Dünya", "TRT Haber", "https://www.trthaber.com/dunya_articles.rss"),
    Source("Ekonomi", "Bloomberg HT", "https://www.bloomberght.com/rss/tum-haberler.xml"),
    Source("Ekonomi", "Dünya", "https://www.dunya.com/rss"),
    Source("Ekonomi", "TRT Haber", "https://www.trthaber.com/ekonomi_articles.rss"),
    Source("Yapay Zeka", "ShiftDelete.Net", "https://shiftdelete.net/yapay-zeka/feed"),
    Source("Yapay Zeka", "Webrazzi", "https://webrazzi.com/kategori/yapay-zeka/feed/"),
    Source("Oyun", "Merlin’in Kazanı", "https://www.merlininkazani.com/feed"),
    Source("Oyun", "Oyun Günlüğü", "https://www.oyungunlugu.com/feed/"),
    Source("Oyun", "ShiftDelete.Net", "https://shiftdelete.net/oyun/feed"),
    Source("Teknoloji", "DonanımHaber", "https://www.donanimhaber.com/rss/tum/"),
    Source("Teknoloji", "ShiftDelete.Net", "https://shiftdelete.net/feed"),
)
