package app.kolay.app.viewer;

import org.junit.Test;
import static org.junit.Assert.*;

public class PdfMathTest {
    @Test public void coverAndUnpairedLastPageStandAlone() {
        assertEquals(4, PdfMath.spreads(6, true));
        assertEquals(1, PdfMath.pagesIn(0, 6, true));
        assertEquals(2, PdfMath.pagesIn(1, 6, true));
        assertEquals(1, PdfMath.pagesIn(3, 6, true));
        assertEquals(5, PdfMath.firstPage(PdfMath.spreadOf(5, true), true));
    }

    @Test public void scrubberReachesBothEndsAndRoundTrips() {
        assertEquals(0, PdfMath.indexAt(1, 1));
        assertEquals(99, PdfMath.indexAt(1.1f, 100));
        for (int i = 0; i < 100; i++)
            assertEquals(i, PdfMath.indexAt(PdfMath.thumbFraction(i, 100), 100));
    }

    @Test public void restoredPositionIsBounded() {
        PdfMath.Pos p = PdfMath.decode(PdfMath.encode(new PdfMath.Pos(7, .125f, 99, 123)));
        assertEquals(7, p.page);
        assertEquals(.125f, p.frac, .001f);
        assertEquals(PdfMath.MAX_ZOOM, p.zoom, 0);
        assertNull(PdfMath.decode("invalid"));
    }

    @Test public void namesAndMimeTypesRouteToReader() {
        assertEquals(Viewer.Kind.PPTX, Viewer.kind("slides.PPSX", null));
        assertEquals(Viewer.Kind.CSV, Viewer.kind(null, "text/tab-separated-values; charset=utf-8"));
        assertEquals(Viewer.Kind.PDF, Viewer.kind("document.pdf", "text/plain"));
        assertFalse(Viewer.canOpen("install.apk"));
    }
}
