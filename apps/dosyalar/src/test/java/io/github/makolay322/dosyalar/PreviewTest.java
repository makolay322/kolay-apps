package io.github.makolay322.dosyalar;

import java.io.*;
import java.util.zip.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PreviewTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private File zip(String... parts) throws IOException {
        File file = tmp.newFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            for (int i = 0; i < parts.length; i += 2) {
                out.putNextEntry(new ZipEntry(parts[i]));
                out.write(parts[i + 1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return file;
    }

    @Test public void sheetResolvesSharedAndNumericCells() throws Exception {
        File f = zip("xl/sharedStrings.xml", "<sst><si><t>total</t></si></sst>",
            "xl/worksheets/sheet1.xml", "<row><c t='s'><v>0</v></c><c><v>42</v></c></row>");
        assertEquals("total\t42", Documents.read(f,"xlsx").trim());
    }

    @Test public void wordJoinsRuns() throws Exception {
        File f = zip("word/document.xml", "<w:p xmlns:w='urn:word'><w:t>hi</w:t><w:t>!</w:t></w:p>");
        assertEquals("hi!", Documents.read(f,"docx").trim());
    }

    @Test public void epubUsesSpineAndSkipsScripts() throws Exception {
        File f = zip("META-INF/container.xml", "<rootfile full-path='book/content.opf'/>",
            "book/content.opf", "<package><item id='a' href='a.xhtml'/><item id='b' href='b.xhtml'/>"
                + "<spine><itemref idref='b'/><itemref idref='a'/></spine></package>",
            "book/a.xhtml", "<p>second</p>", "book/b.xhtml", "<p>first<script>hidden</script></p>");
        assertEquals("first\nsecond", Documents.read(f,"epub").trim());
    }

    @Test public void extractOnlyChosenLeafAndRejectTraversal() throws Exception {
        ArchivePreview a = new ArchivePreview(zip("a.txt","one","sub/b.txt","two"), false);
        File f = a.extract(1, tmp.newFolder());
        assertEquals("b.txt", f.getName());
        assertEquals("two", new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> new ArchivePreview(zip("../outside", "bad"), false));
    }
}
