package io.github.makolay322.haber;

import android.app.Application;
import android.net.ConnectivityManager;
import java.io.InputStream;
import java.net.URI;
import java.util.HashSet;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class FeedAssetTest {
    @Test public void onlyPublicFeedAttributesArePackaged() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        Set<String> feeds = new HashSet<>();
        Set<String> groups = new HashSet<>();
        int enabled = 0;
        try (InputStream input = app.getAssets().open("kaynaklar.opml")) {
            NodeList entries = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(input).getElementsByTagName("outline");
            for (int i = 0; i < entries.getLength(); i++) {
                Element item = (Element) entries.item(i);
                if (!item.hasAttribute("xmlUrl")) {
                    assertEquals(1, item.getAttributes().getLength());
                    assertTrue(groups.add(item.getAttribute("text")));
                    continue;
                }
                if (item.hasAttribute("enabled")) {
                    assertEquals("true", item.getAttribute("enabled"));
                    enabled++;
                }
                assertEquals(item.hasAttribute("enabled") ? 4 : 3, item.getAttributes().getLength());
                assertEquals("rss", item.getAttribute("type"));
                URI uri = URI.create(item.getAttribute("xmlUrl"));
                assertEquals("https", uri.getScheme());
                assertNull(uri.getUserInfo());
                assertNull(uri.getFragment());
                assertTrue(uri.getHost().contains("."));
                assertFalse(item.getAttribute("text").isBlank());
                assertFalse(item.getAttribute("text").contains(","));
                if (uri.getQuery() != null) for (String part : uri.getQuery().split("&"))
                    assertTrue(part.matches("(cat|q|points)=.+"));
                assertTrue(feeds.add(uri.toString()));
            }
        }
        assertTrue(groups.containsAll(Set.of("Gündem", "Ekonomi", "Spor", "Teknoloji", "Bilim",
            "Sağlık", "Kültür-sanat", "Dünya", "Yerel")));
        assertEquals(12, groups.size());
        assertEquals(137, feeds.size());
        assertEquals(11, enabled);
    }

    @Test @Config(qualifiers = "tr-w360dp-h720dp-notnight")
    public void homeAndSettingsLaunch() {
        launchReader();
    }

    @Test @Config(qualifiers = "tr-w360dp-h720dp-night")
    public void homeAndSettingsLaunchInDarkMode() {
        launchReader();
    }

    private void launchReader() {
        Application app = RuntimeEnvironment.getApplication();
        var connectivity = Shadows.shadowOf(app.getSystemService(ConnectivityManager.class));
        connectivity.setActiveNetworkInfo(null);
        connectivity.clearAllNetworks();
        try (var home = Robolectric.buildActivity(MainActivity.class).setup();
             var settings = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            assertEquals("Haber", home.get().getString(R.string.app_name));
            assertTrue(settings.get().getWindow().getDecorView().isShown());
        }
    }
}
