package io.github.makolay322.dosyalar;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Read just the text nodes needed for a bounded, non-executable preview. */
final class Documents {
    private static final int LIMIT = 128 * 1024;
    private final ZipFile zip;
    private final StringBuilder out = new StringBuilder();
    private final List<String> strings = new ArrayList<>();
    private int budget = 16 << 20;

    private Documents(ZipFile zip) { this.zip = zip; }

    static String read(File file, String type) throws Exception {
        try (ZipFile zip = new ZipFile(file)) {
            Documents d = new Documents(zip);
            switch (type) {
                case "docx": d.text("word/document.xml", type); break;
                case "xlsx":
                    if (zip.getEntry("xl/sharedStrings.xml") != null) d.text("xl/sharedStrings.xml", "strings");
                    Enumeration<? extends ZipEntry> entries = zip.entries();
                    while (entries.hasMoreElements() && d.out.length() < LIMIT) {
                        String path = entries.nextElement().getName();
                        if (path.matches("xl/worksheets/[^/]+\\.xml")) d.text(path, type);
                    }
                    break;
                case "epub": d.book(); break;
                default: d.text("content.xml", type);
            }
            if (d.out.length() == 0) throw new IOException();
            return d.out.length() >= LIMIT ? d.out.substring(0, LIMIT) + "…" : d.out.toString();
        }
    }

    private interface Tag { void accept(XmlPullParser p, int event) throws Exception; }

    private void parse(String path, Tag tag) throws Exception {
        ZipEntry entry = zip.getEntry(path);
        if (entry == null || entry.getSize() > budget || entry.getSize() < 0) throw new IOException();
        budget -= (int) entry.getSize();
        try (InputStream in = zip.getInputStream(entry)) {
            XmlPullParser p = Xml.newPullParser();
            p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
            p.setInput(in, null);
            while (out.length() < LIMIT) {
                int event = p.next();
                if (event == XmlPullParser.END_DOCUMENT) break;
                if (p.getDepth() > 128) throw new IOException();
                tag.accept(p, event);
            }
        }
    }

    private void book() throws Exception {
        Map<String,String> paths = new HashMap<>();
        List<String> order = new ArrayList<>();
        parse("META-INF/container.xml", (p,e) -> {
            if (e == XmlPullParser.START_TAG && "rootfile".equals(p.getName()))
                paths.putIfAbsent("", p.getAttributeValue(null, "full-path"));
        });
        String opf = paths.get("");
        String dir = opf.substring(0, opf.lastIndexOf('/') + 1);
        parse(opf, (p,e) -> {
            if (e != XmlPullParser.START_TAG) return;
            if (paths.size() + order.size() > 10000) throw new IOException();
            if ("item".equals(p.getName())) paths.put(p.getAttributeValue(null,"id"), p.getAttributeValue(null,"href"));
            if ("itemref".equals(p.getName())) order.add(p.getAttributeValue(null,"idref"));
        });
        for (String id : order) {
            if (out.length() >= LIMIT) break;
            String href = paths.get(id);
            if (href == null) continue;
            String path = new java.net.URI(dir + href.replace(" ", "%20")).normalize().getPath();
            if (path != null && zip.getEntry(path) != null) text(path, "epub");
        }
    }

    private void text(String path, String type) throws Exception {
        boolean book = type.equals("epub"), word = type.equals("docx"), shared = type.equals("strings");
        boolean excel = type.equals("xlsx") || shared;
        parse(path, new Tag() {
            boolean index;
            int hidden, paragraph;
            final StringBuilder value = new StringBuilder();
            @Override public void accept(XmlPullParser p, int event) throws Exception {
                String name = p.getName();
                if (event == XmlPullParser.START_TAG) {
                    if (book && ("head".equals(name) || "style".equals(name) || "script".equals(name))) hidden++;
                    if ("p".equals(name) || "h".equals(name)) paragraph++;
                    if (excel && ("si".equals(name) || "c".equals(name))) {
                        index = "s".equals(p.getAttributeValue(null, "t"));
                        value.setLength(0);
                    }
                    if ((word || excel) && ("t".equals(name) || (excel && "v".equals(name)))) {
                        String t = p.nextText();
                        if (word) out.append(t); else value.append(t);
                    }
                    if ("br".equals(name) || "line-break".equals(name)) out.append('\n');
                    if ("tab".equals(name)) out.append('\t');
                } else if (event == XmlPullParser.TEXT && !word && !excel && hidden == 0 && (book || paragraph > 0)) {
                    out.append(p.getText());
                } else if (event == XmlPullParser.END_TAG) {
                    if (book && ("head".equals(name) || "style".equals(name) || "script".equals(name))) hidden--;
                    if ("p".equals(name) || "h".equals(name)) paragraph--;
                    if (shared && "si".equals(name)) {
                        if (strings.size() >= 100000) throw new IOException();
                        strings.add(value.toString());
                    }
                    if (excel && "c".equals(name)) {
                        out.append(index ? strings.get(Integer.parseInt(value.toString())) : value.toString()).append('\t');
                    }
                    if ("table-cell".equals(name)) out.append('\t');
                    if (("p".equals(name) && !"ods".equals(type)) || "h".equals(name) || "row".equals(name)
                            || "table-row".equals(name) || (book && name.matches("h[1-6]|li|div"))) out.append('\n');
                }
            }
        });
    }
}
