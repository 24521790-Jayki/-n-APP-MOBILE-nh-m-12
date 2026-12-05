package com.example.group12.parser;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.InlineSpan;
import com.example.group12.model.Paragraph;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EpubLinkResolverTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void isExternalUrl_detectsHttpHttpsMailtoTel() {
        assertTrue(EpubLinkResolver.isExternalUrl("https://example.com"));
        assertTrue(EpubLinkResolver.isExternalUrl("HTTP://example.com/a"));
        assertTrue(EpubLinkResolver.isExternalUrl("mailto:test@example.com"));
        assertTrue(EpubLinkResolver.isExternalUrl("tel:+84123456"));
        assertFalse(EpubLinkResolver.isExternalUrl("../Text/ch02.xhtml#sec2"));
        assertFalse(EpubLinkResolver.isExternalUrl("#footnote1"));
        assertFalse(EpubLinkResolver.isExternalUrl(null));
    }

    @Test
    public void resolveInternalLink_fragmentOnly_resolvesWithinCurrentChapter() {
        BookContent content = new BookContent();
        Chapter ch0 = makeChapter(0, "OEBPS/Text/ch01.xhtml",
                makePara(0, "Mở đầu", Collections.emptyList()),
                makePara(1, "Chú thích 1", Collections.singletonList("fn1"))
        );
        content.setChapters(Collections.singletonList(ch0));

        EpubLinkResolver.LinkDestination dest =
                EpubLinkResolver.resolveInternalLink(content, 0, "#fn1");
        assertNotNull(dest);
        assertEquals(0, dest.chapterIndex);
        assertEquals(1, dest.paragraphIndex);
    }

    @Test
    public void resolveInternalLink_relativeCrossChapterWithAnchor_resolvesTargetChapterAndParagraph() {
        BookContent content = new BookContent();
        Chapter ch0 = makeChapter(0, "OEBPS/Text/ch01.xhtml",
                makePara(0, "Xem chương 2", Collections.emptyList())
        );
        Chapter ch1 = makeChapter(1, "OEBPS/Text/ch02.xhtml",
                makePara(0, "Đoạn đầu chương 2", Collections.emptyList()),
                makePara(1, "Mục đích đến", Arrays.asList("sec2", "alias2"))
        );
        content.setChapters(Arrays.asList(ch0, ch1));

        EpubLinkResolver.LinkDestination dest =
                EpubLinkResolver.resolveInternalLink(content, 0, "../Text/ch02.xhtml#sec2");
        assertNotNull(dest);
        assertEquals(1, dest.chapterIndex);
        assertEquals(1, dest.paragraphIndex);

        EpubLinkResolver.LinkDestination chapterStart =
                EpubLinkResolver.resolveInternalLink(content, 0, "ch02.xhtml");
        assertNotNull(chapterStart);
        assertEquals(1, chapterStart.chapterIndex);
        assertEquals(0, chapterStart.paragraphIndex);
    }

    @Test
    public void resolveInternalLink_splitFragmentChapters_selectsMatchingSplitChapter() {
        BookContent content = new BookContent();
        Chapter part1 = makeChapter(0, "OEBPS/book.xhtml",
                makePara(0, "Phần 1", Collections.singletonList("p1"))
        );
        Chapter part2 = makeChapter(1, "OEBPS/book.xhtml",
                makePara(0, "Phần 2", Collections.singletonList("p2")),
                makePara(1, "Đoạn đích phần 2", Collections.singletonList("target_in_p2"))
        );
        content.setChapters(Arrays.asList(part1, part2));

        EpubLinkResolver.LinkDestination dest =
                EpubLinkResolver.resolveInternalLink(content, 0, "OEBPS/book.xhtml#target_in_p2");
        assertNotNull(dest);
        assertEquals(1, dest.chapterIndex);
        assertEquals(1, dest.paragraphIndex);
    }

    @Test
    public void resolveInternalLink_externalOrUnknown_returnsNull() {
        BookContent content = new BookContent();
        Chapter ch0 = makeChapter(0, "OEBPS/ch01.xhtml",
                makePara(0, "Hello", Collections.emptyList())
        );
        content.setChapters(Collections.singletonList(ch0));

        assertNull(EpubLinkResolver.resolveInternalLink(content, 0, "https://google.com"));
        assertNull(EpubLinkResolver.resolveInternalLink(content, 0, "missing.xhtml#none"));
    }

    @Test
    public void parseEpubAndResolveParsedHyperlink_endToEnd() throws Exception {
        File epub = tempFolder.newFile("hyperlinks.epub");
        File assets = tempFolder.newFolder("assets_links");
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
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>Test Hyperlink Book</dc:title>" +
                    "    <dc:creator>Tester</dc:creator>" +
                    "    <meta name=\"cover\" content=\"cover-img\"/>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>" +
                    "    <item id=\"cover-img\" href=\"Images/cover.png\" media-type=\"image/png\"/>" +
                    "    <item id=\"ch1\" href=\"Text/ch1.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "    <item id=\"ch2\" href=\"Text/ch2.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine toc=\"ncx\">" +
                    "    <itemref idref=\"ch1\"/>" +
                    "    <itemref idref=\"ch2\"/>" +
                    "  </spine>" +
                    "</package>");
            writeEntry(zos, "OEBPS/toc.ncx",
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
                    "<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">" +
                    "  <navMap>" +
                    "    <navPoint id=\"n1\" playOrder=\"1\"><navLabel><text>Chương 1</text></navLabel><content src=\"Text/ch1.xhtml\"/></navPoint>" +
                    "    <navPoint id=\"n2\" playOrder=\"2\"><navLabel><text>Chương 2</text></navLabel><content src=\"Text/ch2.xhtml\"/></navPoint>" +
                    "  </navMap>" +
                    "</ncx>");
            writeBytes(zos, "OEBPS/Images/cover.png", fakePng);
            writeEntry(zos, "OEBPS/Text/ch1.xhtml",
                    "<html><body><h1>Chương 1</h1>" +
                    "<p>Nhấn vào <a href=\"ch2.xhtml#note1\">đây để tới ghi chú</a>.</p>" +
                    "</body></html>");
            writeEntry(zos, "OEBPS/Text/ch2.xhtml",
                    "<html><body><h1>Chương 2</h1>" +
                    "<p>Đoạn mở đầu chương hai.</p>" +
                    "<p id=\"note1\">Đây là nội dung ghi chú ở chương hai.</p>" +
                    "</body></html>");
        }

        String coverOnly = EpubContentParser.extractCoverOnly(epub, assets);
        assertNotNull(coverOnly);
        assertTrue(new File(coverOnly).exists());

        BookContent parsed = EpubContentParser.parse(epub, 99, assets);
        assertEquals(2, parsed.getChapters().size());
        List<Paragraph> ch1Paras = parsed.getChapters().get(0).getParagraphs();
        String linkTarget = null;
        for (Paragraph p : ch1Paras) {
            for (InlineSpan s : p.getInlineSpans()) {
                if (InlineSpan.TYPE_LINK.equals(s.getType())) {
                    linkTarget = s.getTarget();
                }
            }
        }
        assertNotNull("Parsed chapter should preserve link target", linkTarget);
        EpubLinkResolver.LinkDestination dest = EpubLinkResolver.resolveInternalLink(parsed, 0, linkTarget);
        assertNotNull(dest);
        assertEquals(1, dest.chapterIndex);
        assertTrue(parsed.getChapters().get(1).getParagraphs().get(dest.paragraphIndex).getFullText().contains("ghi chú"));
    }

    private static Chapter makeChapter(int index, String archivePath, Paragraph... paragraphs) {
        Chapter ch = new Chapter();
        ch.setChapterIndex(index);
        ch.setTitle("Chương " + (index + 1));
        ch.setSourceArchivePath(archivePath);
        ch.setParagraphs(Arrays.asList(paragraphs));
        return ch;
    }

    private static Paragraph makePara(int index, String text, List<String> anchors) {
        Paragraph p = new Paragraph();
        p.setParagraphIndex(index);
        p.setFullText(text);
        p.setAnchorIds(anchors);
        return p;
    }

    private static void writeEntry(ZipOutputStream zos, String name, String content) throws IOException {
        writeBytes(zos, name, content.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeBytes(ZipOutputStream zos, String name, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }
}
