package com.example.group12;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.InlineSpan;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.parser.EpubContentParser;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class EpubContentParserTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void parseEpub2_nestedNcx_inlineSpans_imagesAndCoverExtractedToDisk() throws Exception {
        File epub = tempFolder.newFile("sample_epub2.epub");
        File assetsDir = tempFolder.newFolder("assets_epub2");

        // Minimal valid 1x1 PNG bytes
        byte[] fakePng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<?xml version=\"1.0\"?>" +
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles>" +
                    "    <rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/>" +
                    "  </rootfiles>" +
                    "</container>");

            writeEntry(zos, "OEBPS/content.opf",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>Dế Mèn Phiêu Lưu Ký</dc:title>" +
                    "    <dc:creator>Tô Hoài</dc:creator>" +
                    "    <meta name=\"cover\" content=\"cover-img\"/>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>" +
                    "    <item id=\"cover-img\" href=\"images/cover.png\" media-type=\"image/png\"/>" +
                    "    <item id=\"fig1\" href=\"images/scene1.png\" media-type=\"image/png\"/>" +
                    "    <item id=\"ch1\" href=\"text/ch1.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "    <item id=\"ch2\" href=\"text/ch2.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine toc=\"ncx\">" +
                    "    <itemref idref=\"ch1\"/>" +
                    "    <itemref idref=\"ch2\"/>" +
                    "  </spine>" +
                    "</package>");

            writeEntry(zos, "OEBPS/toc.ncx",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                    "<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">" +
                    "  <navMap>" +
                    "    <navPoint id=\"np1\" playOrder=\"1\">" +
                    "      <navLabel><text>Phần 1: Bài học đường đời đầu tiên</text></navLabel>" +
                    "      <content src=\"text/ch1.xhtml\"/>" +
                    "      <navPoint id=\"np2\" playOrder=\"2\">" +
                    "        <navLabel><text>Chương 1.1: Gặp Dế Choắt</text></navLabel>" +
                    "        <content src=\"text/ch2.xhtml\"/>" +
                    "      </navPoint>" +
                    "    </navPoint>" +
                    "  </navMap>" +
                    "</ncx>");

            writeEntry(zos, "OEBPS/text/ch1.xhtml",
                    "<html><body>" +
                    "  <h1>Bài học đường đời đầu tiên</h1>" +
                    "  <p>Tôi sống <strong>độc lập</strong> từ thuở bé. Đó là <em>tục lệ</em> lâu đời.</p>" +
                    "  <blockquote>Một câu trích dẫn đáng suy ngẫm.</blockquote>" +
                    "  <hr/>" +
                    "  <p><img src=\"../images/scene1.png\"/></p>" +
                    "</body></html>");

            writeEntry(zos, "OEBPS/text/ch2.xhtml",
                    "<html><body>" +
                    "  <h2>Gặp Dế Choắt</h2>" +
                    "  <p>Bên hàng xóm tôi có anh chàng Dế Choắt gầy gò và dài lêu nghêu.</p>" +
                    "</body></html>");

            writeBinaryEntry(zos, "OEBPS/images/cover.png", fakePng);
            writeBinaryEntry(zos, "OEBPS/images/scene1.png", fakePng);
        }

        BookContent result = EpubContentParser.parse(epub, 101, assetsDir);

        assertEquals("Dế Mèn Phiêu Lưu Ký", result.getTitle());
        assertEquals("Tô Hoài", result.getAuthor());
        assertNotNull("Cover image should be extracted to disk", result.getCoverImagePath());
        assertTrue("Extracted cover file must exist on disk", new File(result.getCoverImagePath()).exists());

        List<Chapter> chapters = result.getChapters();
        assertEquals(2, chapters.size());
        assertEquals(0, chapters.get(0).getDepth());
        assertEquals(1, chapters.get(1).getDepth());
        assertEquals("Phần 1: Bài học đường đời đầu tiên", chapters.get(0).getTitle());
        assertEquals("Chương 1.1: Gặp Dế Choắt", chapters.get(1).getTitle());

        // Inspect Chapter 1 paragraphs: heading, rich text, quote, divider, disk image
        List<Paragraph> ch1Paras = chapters.get(0).getParagraphs();
        boolean foundBoldAndItalic = false;
        boolean foundQuote = false;
        boolean foundDivider = false;
        boolean foundDiskImage = false;

        for (Paragraph p : ch1Paras) {
            if ("body".equals(p.getParagraphType()) && p.getFullText().contains("độc lập")) {
                List<InlineSpan> spans = p.getInlineSpans();
                assertNotNull(spans);
                assertTrue("Expected BOLD and ITALIC spans", spans.size() >= 2);
                boolean hasBold = false;
                boolean hasItalic = false;
                for (InlineSpan s : spans) {
                    assertTrue(s.getStart() >= 0 && s.getEnd() <= p.getFullText().length());
                    String sub = p.getFullText().substring(s.getStart(), s.getEnd());
                    if (InlineSpan.TYPE_BOLD.equals(s.getType()) && sub.contains("độc lập")) hasBold = true;
                    if (InlineSpan.TYPE_ITALIC.equals(s.getType()) && sub.contains("tục lệ")) hasItalic = true;
                }
                assertTrue(hasBold && hasItalic);
                // Verify Sentence offsets stay valid within fullText
                for (Sentence sent : p.getSentences()) {
                    assertTrue(sent.getCharStart() >= 0 && sent.getCharEnd() <= p.getFullText().length());
                }
                foundBoldAndItalic = true;
            } else if ("blockquote".equals(p.getParagraphType())) {
                foundQuote = true;
            } else if ("divider".equals(p.getParagraphType())) {
                foundDivider = true;
            } else if ("image".equals(p.getParagraphType())) {
                assertNotNull(p.getImageUrl());
                assertFalse("Image should be stored as disk path, not Base64 data URI",
                        p.getImageUrl().startsWith("data:"));
                assertTrue("Extracted image must exist on disk", new File(p.getImageUrl()).exists());
                foundDiskImage = true;
            }
        }

        assertTrue("Rich text paragraph with inline spans not found", foundBoldAndItalic);
        assertTrue("Blockquote paragraph not found", foundQuote);
        assertTrue("Divider (<hr>) paragraph not found", foundDivider);
        assertTrue("Disk-backed image paragraph not found", foundDiskImage);
    }

    @Test
    public void parseEpub3_navXhtmlAndFragmentSplitting() throws Exception {
        File epub = tempFolder.newFile("sample_epub3.epub");
        File assetsDir = tempFolder.newFolder("assets_epub3");

        byte[] fakeJpg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"EPUB/package.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");

            writeEntry(zos, "EPUB/package.opf",
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>EPUB 3 Fragment Book</dc:title>" +
                    "    <dc:creator>Test Author</dc:creator>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"nav\" href=\"nav.xhtml\" properties=\"nav\" media-type=\"application/xhtml+xml\"/>" +
                    "    <item id=\"cov\" href=\"cover.jpg\" properties=\"cover-image\" media-type=\"image/jpeg\"/>" +
                    "    <item id=\"all\" href=\"combined.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine>" +
                    "    <itemref idref=\"all\"/>" +
                    "  </spine>" +
                    "</package>");

            writeEntry(zos, "EPUB/nav.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">" +
                    "<body><nav epub:type=\"toc\"><ol>" +
                    "  <li><a href=\"combined.xhtml#sec1\">Chapter One</a></li>" +
                    "  <li><a href=\"combined.xhtml#sec2\">Chapter Two</a></li>" +
                    "</ol></nav></body></html>");

            writeEntry(zos, "EPUB/combined.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <h1 id=\"sec1\">Chapter One</h1>" +
                    "  <p>First chapter paragraph content goes here with enough words to be kept.</p>" +
                    "  <h1 id=\"sec2\">Chapter Two</h1>" +
                    "  <p>Second chapter paragraph content goes here cleanly split by fragment ID.</p>" +
                    "</body></html>");

            writeBinaryEntry(zos, "EPUB/cover.jpg", fakeJpg);
        }

        BookContent result = EpubContentParser.parse(epub, 202, assetsDir);

        assertEquals("EPUB 3 Fragment Book", result.getTitle());
        assertNotNull(result.getCoverImagePath());
        assertTrue(new File(result.getCoverImagePath()).exists());

        assertEquals("Single XHTML with 2 fragment TOC entries must split into 2 chapters",
                2, result.getChapters().size());
        assertEquals("Chapter One", result.getChapters().get(0).getTitle());
        assertEquals("Chapter Two", result.getChapters().get(1).getTitle());

        assertTrue(result.getChapters().get(0).getParagraphs().stream()
                .anyMatch(p -> p.getFullText() != null && p.getFullText().contains("First chapter paragraph")));
        assertTrue(result.getChapters().get(1).getParagraphs().stream()
                .anyMatch(p -> p.getFullText() != null && p.getFullText().contains("Second chapter paragraph")));
    }

    @Test
    public void resolveCoverImage_overwritesStaleCoverAndCleansDifferentExtension() throws Exception {
        File assetsDir = tempFolder.newFolder("shared_assets");
        File epubA = tempFolder.newFile("book_old.epub");
        File epubB = tempFolder.newFile("book_new.epub");

        byte[] oldCover = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02, 0x03};
        byte[] newCover = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x00
        };

        writeSimpleCoverEpub(epubA, "Old Book", "cover.jpg", "image/jpeg", oldCover);
        writeSimpleCoverEpub(epubB, "New Book", "cover.png", "image/png", newCover);

        BookContent parsedOld = EpubContentParser.parse(epubA, 28, assetsDir);
        assertNotNull(parsedOld.getCoverImagePath());
        File oldCoverFile = new File(parsedOld.getCoverImagePath());
        assertTrue(oldCoverFile.exists());
        assertEquals(oldCover.length, oldCoverFile.length());

        // Same extension overwrite check: replace cover.jpg with a larger jpg
        File epubA2 = tempFolder.newFile("book_old_updated.epub");
        byte[] updatedJpgCover = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x0A, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F};
        writeSimpleCoverEpub(epubA2, "Updated Book", "cover.jpg", "image/jpeg", updatedJpgCover);

        BookContent parsedUpdated = EpubContentParser.parse(epubA2, 28, assetsDir);
        File updatedCoverFile = new File(parsedUpdated.getCoverImagePath());
        assertTrue(updatedCoverFile.exists());
        assertEquals("Existing cover.jpg must be overwritten rather than skipped",
                updatedJpgCover.length, updatedCoverFile.length());

        // Different extension check: cover.png replaces cover.jpg and cleans up stale cover.jpg
        BookContent parsedNew = EpubContentParser.parse(epubB, 28, assetsDir);
        File newCoverFile = new File(parsedNew.getCoverImagePath());
        assertTrue(newCoverFile.exists());
        assertTrue(newCoverFile.getName().endsWith(".png"));
        assertEquals(newCover.length, newCoverFile.length());
        assertFalse("Stale cover.jpg must be removed when replaced by cover.png", oldCoverFile.exists());
    }

    @Test
    public void resolveCoverImage_supportsGuideCoverWithSvgImage() throws Exception {
        File assetsDir = tempFolder.newFolder("svg_guide_assets");
        File epub = tempFolder.newFile("svg_cover.epub");
        byte[] imgBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x42, 0x43, 0x44};

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");
            writeEntry(zos, "OEBPS/content.opf",
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>SVG Cover Book</dc:title>" +
                    "    <dc:creator>Author X</dc:creator>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"titlepage\" href=\"title.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "    <item id=\"art1\" href=\"img/front_art.jpg\" media-type=\"image/jpeg\"/>" +
                    "    <item id=\"ch1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine><itemref idref=\"ch1\"/></spine>" +
                    "  <guide><reference type=\"cover\" title=\"Cover\" href=\"title.xhtml\"/></guide>" +
                    "</package>");
            writeEntry(zos, "OEBPS/title.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:xlink=\"http://www.w3.org/1999/xlink\">" +
                    "<body><svg><image xlink:href=\"img/front_art.jpg\"/></svg></body></html>");
            writeEntry(zos, "OEBPS/ch1.xhtml",
                    "<html><body><h1>Chapter 1</h1><p>Body text inside chapter one.</p></body></html>");
            writeBinaryEntry(zos, "OEBPS/img/front_art.jpg", imgBytes);
        }

        BookContent parsed = EpubContentParser.parse(epub, 303, assetsDir);
        assertNotNull(parsed.getCoverImagePath());
        File cover = new File(parsed.getCoverImagePath());
        assertTrue(cover.exists());
        assertEquals(imgBytes.length, cover.length());
    }

    private void writeSimpleCoverEpub(
            File target,
            String title,
            String coverHref,
            String coverMediaType,
            byte[] coverBytes
    ) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(target))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"EPUB/package.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");
            writeEntry(zos, "EPUB/package.opf",
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>" + title + "</dc:title>" +
                    "    <dc:creator>Author</dc:creator>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"cov\" href=\"" + coverHref + "\" properties=\"cover-image\" media-type=\"" + coverMediaType + "\"/>" +
                    "    <item id=\"ch1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine><itemref idref=\"ch1\"/></spine>" +
                    "</package>");
            writeEntry(zos, "EPUB/ch1.xhtml",
                    "<html><body><h1>Ch1</h1><p>Content of " + title + ".</p></body></html>");
            writeBinaryEntry(zos, "EPUB/" + coverHref, coverBytes);
        }
    }

    private void writeEntry(ZipOutputStream zos, String path, String content) throws IOException {
        writeBinaryEntry(zos, path, content.getBytes(StandardCharsets.UTF_8));
    }

    private void writeBinaryEntry(ZipOutputStream zos, String path, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(path));
        zos.write(data);
        zos.closeEntry();
    }
}
