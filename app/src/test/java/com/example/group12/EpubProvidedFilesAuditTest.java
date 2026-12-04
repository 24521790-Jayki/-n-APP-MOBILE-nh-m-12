package com.example.group12;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.InlineSpan;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.parser.EpubArchiveReader;
import com.example.group12.parser.EpubContentParser;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

/**
 * Detailed EPUB parsing & formatting audit suite.
 * 1) Automatically audits any real .epub files placed in app/src/test/resources/epubs/
 *    or specified via -Depub.test.dir=<directory>.
 * 2) Characterizes & reproduces concrete parsing/formatting defects found in the current core.
 */
public class EpubProvidedFilesAuditTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    /**
     * Audits every provided .epub file for structural completeness, encoding integrity,
     * text-loss/duplication, heading false positives, inline span bounds, sentence bounds,
     * and missing image resources.
     */
    @Test
    public void auditAllProvidedEpubFiles() throws Exception {
        List<File> epubs = discoverProvidedEpubFiles();
        Assume.assumeFalse(
                "Chưa có file .epub nào trong app/src/test/resources/epubs/ hoặc -Depub.test.dir. "
                        + "Hãy copy file EPUB mẫu vào thư mục đó để chạy audit tự động.",
                epubs.isEmpty()
        );

        List<String> allFailures = new ArrayList<>();
        for (File epub : epubs) {
            File assetsOut = tempFolder.newFolder("assets_" + epub.getName().replaceAll("[^A-Za-z0-9_]", "_"));
            BookContent content = EpubContentParser.parse(epub, epub.getName().hashCode(), assetsOut);
            List<String> bookIssues = inspectBookContent(epub, content);
            if (!bookIssues.isEmpty()) {
                allFailures.add("=== FILE: " + epub.getAbsolutePath() + " ===");
                allFailures.addAll(bookIssues);
            }
        }

        if (!allFailures.isEmpty()) {
            fail("Phát hiện lỗi parse/định dạng trong các file EPUB được cung cấp:\n"
                    + String.join("\n", allFailures));
        }
    }

    /**
     * Regression #1 (Block Collection, Nested Lists, <dl>/<figure>, and <pre> Preservation):
     * - Nested <li> emits inner list items exactly ONCE (no duplication).
     * - <figcaption>, <dt>, <dd>, and mixed direct text before child <div> are preserved.
     * - <pre> preserves newlines and indentation.
     */
    @Test
    public void regression_blockCollectionPreservesDirectTextMetadataAndPre() throws Exception {
        File epub = createSingleChapterEpub(
                "fix1.epub",
                "chapter1.xhtml",
                "<html><body>"
                        + "<h1>Chương 1</h1>"
                        + "<ul><li>Mục cha<ul><li>Mục con lồng nhau</li></ul></li></ul>"
                        + "<div>Văn bản trực tiếp bị mất<div>Khối con bên trong</div></div>"
                        + "<dl><dt>Thuật ngữ A</dt><dd>Định nghĩa bị bỏ sót</dd></dl>"
                        + "<figure><figcaption>Chú thích ảnh bị bỏ sót</figcaption></figure>"
                        + "<pre>Dòng thơ 1\n    Dòng thơ 2 thụt lề</pre>"
                        + "</body></html>"
        );

        BookContent parsed = EpubContentParser.parse(epub, 1001, tempFolder.newFolder("a1"));
        List<Paragraph> paras = parsed.getChapters().get(0).getParagraphs();

        StringBuilder allText = new StringBuilder();
        int nestedChildCount = 0;
        for (Paragraph p : paras) {
            String t = p.getFullText() != null ? p.getFullText() : "";
            allText.append(t).append('\n');
            if (t.contains("Mục con lồng nhau")) {
                nestedChildCount++;
            }
        }

        String combined = allText.toString();
        assertEquals("Nested <li> must be emitted exactly once", 1, nestedChildCount);
        assertTrue("Direct div text must be preserved", combined.contains("Văn bản trực tiếp bị mất"));
        assertTrue("Nested div text must be preserved", combined.contains("Khối con bên trong"));
        assertTrue("<dt> must be preserved", combined.contains("Thuật ngữ A"));
        assertTrue("<dd> must be preserved", combined.contains("Định nghĩa bị bỏ sót"));
        assertTrue("<figcaption> must be preserved", combined.contains("Chú thích ảnh bị bỏ sót"));
        assertTrue("<pre> newlines & indentation must be preserved", combined.contains("Dòng thơ 1\n    Dòng thơ 2 thụt lề"));
    }

    /**
     * Regression #2 (No False-Positive Heading Classification on Vietnamese Prose):
     * Normal body sentences < 80 chars starting with "Phần ", "Hồi ", "Bài " stay "body".
     */
    @Test
    public void regression_normalProseNotMisclassifiedAsHeading() throws Exception {
        File epub = createSingleChapterEpub(
                "fix2.epub",
                "chapter1.xhtml",
                "<html><body>"
                        + "<h1>Chương 1: Khởi đầu</h1>"
                        + "<p>Phần lớn mọi người trong làng đều không biết chuyện gì đã xảy ra đêm qua.</p>"
                        + "<p>Hồi nhỏ tôi thường đi dọc bờ sông ngắm mặt trời lặn.</p>"
                        + "<p>Bài học hôm nay khiến cả lớp phải suy nghĩ rất nhiều.</p>"
                        + "</body></html>"
        );

        BookContent parsed = EpubContentParser.parse(epub, 1002, tempFolder.newFolder("a2"));
        List<Paragraph> paras = parsed.getChapters().get(0).getParagraphs();

        assertEquals("heading", paras.get(0).getParagraphType());
        assertEquals("body", paras.get(1).getParagraphType());
        assertEquals("body", paras.get(2).getParagraphType());
        assertEquals("body", paras.get(3).getParagraphType());
    }

    /**
     * Regression #3 (EpubSectionClassifier Does Not Drop Chapters Containing Substring "cover"):
     * A short chapter named "discover_secret.xhtml" must be preserved as a readable chapter.
     */
    @Test
    public void regression_sectionClassifierPreservesShortChapterWithCoverSubstring() throws Exception {
        File epub = createSingleChapterEpub(
                "fix3.epub",
                "discover_secret.xhtml",
                "<html><body>"
                        + "<h1>Chương 1: Khám phá</h1>"
                        + "<p>Cánh cửa bí mật từ từ mở ra trước mắt cậu bé.</p>"
                        + "</body></html>"
        );

        BookContent parsed = EpubContentParser.parse(epub, 1003, tempFolder.newFolder("a3"));
        assertEquals("Short chapter with 'cover' substring must not be dropped", 1, parsed.getChapters().size());
    }

    /**
     * Regression #4 (Sentence Splitter & Fragment Splitting):
     * 1) Closing quotation mark stays attached to its sentence.
     * 2) Preface content before the first #fragment anchor is preserved.
     * 3) Double <br/><br/> splits paragraphs cleanly.
     */
    @Test
    public void regression_sentenceQuoteAndFragmentPrefaceAndDoubleBr() throws Exception {
        File epub = tempFolder.newFile("fix4.epub");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">"
                            + "<rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>"
                            + "</container>");
            writeEntry(zos, "OEBPS/content.opf",
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\">"
                            + "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>Test</dc:title></metadata>"
                            + "<manifest>"
                            + "<item id=\"nav\" href=\"nav.xhtml\" properties=\"nav\" media-type=\"application/xhtml+xml\"/>"
                            + "<item id=\"all\" href=\"all.xhtml\" media-type=\"application/xhtml+xml\"/>"
                            + "</manifest>"
                            + "<spine><itemref idref=\"all\"/></spine>"
                            + "</package>");
            writeEntry(zos, "OEBPS/nav.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">"
                            + "<body><nav epub:type=\"toc\"><ol>"
                            + "<li><a href=\"all.xhtml#c1\">Chương 1</a></li>"
                            + "<li><a href=\"all.xhtml#c2\">Chương 2</a></li>"
                            + "</ol></nav></body></html>");
            writeEntry(zos, "OEBPS/all.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>"
                            + "<p>Đoạn dẫn nhập trước chương 1 phải được giữ lại.</p>"
                            + "<h1 id=\"c1\">Chương 1</h1>"
                            + "<p>Anh ấy nói: \"Đi thôi!\" rồi bước ra cửa.</p>"
                            + "<p>Đoạn A trước br kép.<br/><br/>Đoạn B sau br kép.</p>"
                            + "<h1 id=\"c2\">Chương 2</h1>"
                            + "<p>Nội dung chương hai đủ dài để hiển thị bình thường.</p>"
                            + "</body></html>");
        }

        BookContent parsed = EpubContentParser.parse(epub, 1004, tempFolder.newFolder("a4"));
        assertEquals(2, parsed.getChapters().size());

        List<Paragraph> ch1Paras = parsed.getChapters().get(0).getParagraphs();
        boolean prefaceKept = ch1Paras.stream()
                .anyMatch(p -> p.getFullText() != null && p.getFullText().contains("Đoạn dẫn nhập"));
        assertTrue("Preface content before first fragment must be preserved", prefaceKept);

        Paragraph dialoguePara = ch1Paras.stream()
                .filter(p -> p.getFullText() != null && p.getFullText().contains("Đi thôi!"))
                .findFirst()
                .orElseThrow(AssertionError::new);
        List<Sentence> sents = dialoguePara.getSentences();
        assertEquals(2, sents.size());
        assertEquals("Anh ấy nói: \"Đi thôi!\"", sents.get(0).getText());
        assertEquals("rồi bước ra cửa.", sents.get(1).getText());

        boolean splitA = ch1Paras.stream().anyMatch(p -> "Đoạn A trước br kép.".equals(p.getFullText()));
        boolean splitB = ch1Paras.stream().anyMatch(p -> "Đoạn B sau br kép.".equals(p.getFullText()));
        assertTrue("Double <br/> must split paragraphs cleanly", splitA && splitB);
    }

    // === Real-File Audit Engine ===

    private List<String> inspectBookContent(File epubFile, BookContent content) throws IOException {
        List<String> issues = new ArrayList<>();
        if (content == null || content.getChapters() == null || content.getChapters().isEmpty()) {
            issues.add("FATAL: Parse ra 0 chương.");
            return issues;
        }

        try (EpubArchiveReader archive = new EpubArchiveReader(epubFile)) {
            String container = archive.readEntryText("META-INF/container.xml");
            if (container == null || container.isEmpty()) {
                issues.add("ERROR: Thiếu META-INF/container.xml.");
                return issues;
            }
            Document cDoc = Jsoup.parse(container, "", Parser.xmlParser());
            Element rootfile = cDoc.selectFirst("rootfile[full-path]");
            if (rootfile != null) {
                String opfPath = EpubArchiveReader.normalizeArchivePath(rootfile.attr("full-path"));
                String opfDir = EpubArchiveReader.getParentDirectory(opfPath);
                String opfXml = archive.readEntryText(opfPath);
                if (opfXml != null) {
                    Document opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser());
                    int spineCount = opfDoc.select("spine > itemref").size();
                    if (spineCount > 3 && content.getChapters().size() < Math.max(1, spineCount / 3)) {
                        issues.add("WARN: Spine có " + spineCount + " item nhưng chỉ parse được "
                                + content.getChapters().size() + " chương (có thể bị SectionClassifier bỏ nhầm).");
                    }

                    // Check for SVG cover compatibility issue
                    for (Element item : opfDoc.select("manifest > item")) {
                        String props = item.attr("properties").toLowerCase(Locale.ROOT);
                        String mt = item.attr("media-type").toLowerCase(Locale.ROOT);
                        if (props.contains("cover-image") && mt.contains("svg")) {
                            issues.add("WARN: Cover image là SVG (" + item.attr("href") + ") — Glide mặc định không decode được SVG.");
                        }
                    }

                    // Inspect spine HTML vs parsed text for formatting signals
                    for (Element itemref : opfDoc.select("spine > itemref")) {
                        String idref = itemref.attr("idref");
                        Element mItem = opfDoc.selectFirst("manifest > item[id='" + idref + "']");
                        if (mItem == null) continue;
                        String archivePath = EpubArchiveReader.resolveRelativePath(opfDir, mItem.attr("href"));
                        String html = archive.readEntryText(archivePath);
                        if (html == null) continue;
                        Document doc = Jsoup.parse(html);
                        if (!doc.select("pre").isEmpty()) {
                            issues.add("FORMAT: Spine '" + archivePath + "' có thẻ <pre> (nguy cơ mất xuống dòng/thụt lề).");
                        }
                        if (!doc.select("dl, table, figcaption").isEmpty()) {
                            issues.add("FORMAT: Spine '" + archivePath + "' có thẻ <dl>/<table>/<figcaption> (nguy cơ sót nội dung).");
                        }
                        Elements nestedLi = doc.select("li li");
                        if (!nestedLi.isEmpty()) {
                            issues.add("FORMAT: Spine '" + archivePath + "' có <li> lồng nhau (" + nestedLi.size() + " mục) — nguy cơ lặp đoạn.");
                        }
                    }
                }
            }
        }

        // Inspect parsed Chapters & Paragraphs
        for (int c = 0; c < content.getChapters().size(); c++) {
            Chapter ch = content.getChapters().get(c);
            List<Paragraph> paras = ch.getParagraphs();
            if (paras == null || paras.isEmpty()) {
                issues.add("ERROR: Chương " + c + " ('" + ch.getTitle() + "') rỗng.");
                continue;
            }
            for (int p = 0; p < paras.size(); p++) {
                Paragraph para = paras.get(p);
                String text = para.getFullText() != null ? para.getFullText() : "";
                if (text.contains("\uFFFD")) {
                    issues.add("ENCODING: Chương " + c + " đoạn " + p + " chứa ký tự lỗi U+FFFD.");
                }
                if (text.startsWith("[Hình ảnh không khả dụng:")) {
                    issues.add("IMAGE: Chương " + c + " đoạn " + p + " không resolve được ảnh: " + text);
                }
                if ("heading".equals(para.getParagraphType()) && text.length() > 75 && (text.endsWith(".") || text.endsWith(","))) {
                    issues.add("FORMAT: Chương " + c + " đoạn " + p + " nghi ngờ nhận diện nhầm BODY thành HEADING: \"" + text + "\"");
                }
                for (InlineSpan span : para.getInlineSpans()) {
                    if (span.getStart() < 0 || span.getEnd() > text.length() || span.getEnd() <= span.getStart()) {
                        issues.add("SPAN: Chương " + c + " đoạn " + p + " có InlineSpan lệch offset [" + span.getStart() + "," + span.getEnd() + "] / len=" + text.length());
                    }
                }
                if (para.getSentences() != null) {
                    for (Sentence s : para.getSentences()) {
                        if (s.getCharStart() < 0 || s.getCharEnd() > text.length() || s.getCharEnd() < s.getCharStart()) {
                            issues.add("TTS_SENT: Chương " + c + " đoạn " + p + " có Sentence lệch offset.");
                        }
                    }
                }
            }
        }
        return issues;
    }

    private List<File> discoverProvidedEpubFiles() {
        List<File> found = new ArrayList<>();
        List<File> candidateDirs = new ArrayList<>();

        String propDir = System.getProperty("epub.test.dir");
        if (propDir != null && !propDir.trim().isEmpty()) {
            candidateDirs.add(new File(propDir.trim()));
        }
        candidateDirs.add(new File("src/test/resources/epubs"));
        candidateDirs.add(new File("app/src/test/resources/epubs"));

        for (File dir : candidateDirs) {
            if (dir.exists() && dir.isDirectory()) {
                collectEpubsRecursive(dir, found);
            }
        }
        return found;
    }

    private void collectEpubsRecursive(File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files);
        for (File f : files) {
            if (f.isDirectory()) {
                collectEpubsRecursive(f, out);
            } else if (f.getName().toLowerCase(Locale.ROOT).endsWith(".epub")) {
                out.add(f);
            }
        }
    }

    private File createSingleChapterEpub(String fileName, String chapterHref, String chapterHtml) throws IOException {
        File epub = tempFolder.newFile(fileName);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">"
                            + "<rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>"
                            + "</container>");
            writeEntry(zos, "OEBPS/content.opf",
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">"
                            + "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                            + "<dc:title>Audit Sample</dc:title><dc:creator>Author</dc:creator>"
                            + "</metadata>"
                            + "<manifest>"
                            + "<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>"
                            + "<item id=\"ch1\" href=\"" + chapterHref + "\" media-type=\"application/xhtml+xml\"/>"
                            + "</manifest>"
                            + "<spine toc=\"ncx\"><itemref idref=\"ch1\"/></spine>"
                            + "</package>");
            writeEntry(zos, "OEBPS/toc.ncx",
                    "<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\"><navMap>"
                            + "<navPoint id=\"n1\" playOrder=\"1\"><navLabel><text>Chương 1</text></navLabel>"
                            + "<content src=\"" + chapterHref + "\"/></navPoint>"
                            + "</navMap></ncx>");
            writeEntry(zos, "OEBPS/" + chapterHref, chapterHtml);
        }
        return epub;
    }

    private void writeEntry(ZipOutputStream zos, String path, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(path));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
