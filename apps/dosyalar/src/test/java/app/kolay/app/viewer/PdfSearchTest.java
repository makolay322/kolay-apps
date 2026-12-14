package app.kolay.app.viewer;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import java.util.ArrayList;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PdfSearchTest {
    @Test public void searchIsLiteralAndCountsBlankPages() throws Exception {
        PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication());
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            for (String line : new String[]{"Page A.B", "Page AxB"}) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(PDType1Font.HELVETICA, 12);
                    stream.newLineAtOffset(25, 100);
                    stream.showText(line);
                    stream.endText();
                }
            }
            ArrayList<Integer> hits = new ArrayList<>();
            new PdfSearch("a.b", () -> false, hits::add).scan(document);
            assertEquals(Collections.singletonList(1), hits);
            assertThrows(java.io.InterruptedIOException.class,
                () -> new PdfSearch("page", () -> true, hits::add).scan(document));
        }
    }
}
