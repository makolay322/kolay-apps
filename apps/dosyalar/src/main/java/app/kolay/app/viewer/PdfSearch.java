package app.kolay.app.viewer;

import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.StringWriter;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/** Stream one page at a time. Never persist search terms or extracted text. */
final class PdfSearch extends PDFTextStripper {
    private final StringWriter buffer = new StringWriter();
    private final Pattern query;
    private final BooleanSupplier stopped;
    private final IntConsumer hit;

    PdfSearch(String query, BooleanSupplier stopped, IntConsumer hit) throws IOException {
        this.query = Pattern.compile(Pattern.quote(query), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        this.stopped = stopped;
        this.hit = hit;
    }

    void scan(PDDocument document) throws IOException { writeText(document, buffer); }

    @Override public void processPage(PDPage page) throws IOException {
        if (stopped.getAsBoolean()) throw new InterruptedIOException();
        buffer.getBuffer().setLength(0);
        super.processPage(page);
        if (query.matcher(buffer.getBuffer()).find()) hit.accept(getCurrentPageNo() - 1);
    }
}
