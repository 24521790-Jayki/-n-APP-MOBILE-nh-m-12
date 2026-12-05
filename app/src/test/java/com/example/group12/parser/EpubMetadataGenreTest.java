package com.example.group12.parser;

import com.example.group12.AdvancedSearchResultsActivity;
import com.example.group12.model.BookContent;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class EpubMetadataGenreTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void parseAndExtractMetadataOnly_extractsIntroGenresAndOpfSubjects() throws Exception {
        File epub = tempFolder.newFile("intro_genres.epub");
        File assetsDir = tempFolder.newFolder("assets_intro");

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"EPUB/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");

            writeEntry(zos, "EPUB/content.opf",
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>Assassins Pride</dc:title>" +
                    "    <dc:creator>Amagi Kei</dc:creator>" +
                    "    <dc:subject>Light Novel</dc:subject>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"intro\" href=\"intro.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "    <item id=\"ch1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine>" +
                    "    <itemref idref=\"intro\"/>" +
                    "    <itemref idref=\"ch1\"/>" +
                    "  </spine>" +
                    "</package>");

            writeEntry(zos, "EPUB/intro.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <p><b>Tác giả:</b> Amagi Kei</p>" +
                    "  <p><b>Thể loại:</b> Action, Adapted to Anime, Fantasy, School Life, </p>" +
                    "  <p><b>Tóm tắt:</b> Câu chuyện về Kufa và Melida.</p>" +
                    "</body></html>");

            writeEntry(zos, "EPUB/ch1.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <h1>Chương 1</h1>" +
                    "  <p>Nội dung chương một của truyện.</p>" +
                    "</body></html>");
        }

        EpubMetadata meta = EpubContentParser.extractMetadataOnly(epub, assetsDir);
        assertNotNull(meta);
        assertEquals("Assassins Pride", meta.getTitle());
        assertEquals("Amagi Kei", meta.getAuthor());
        assertEquals(
                Arrays.asList("Light Novel", "Action", "Adapted to Anime", "Fantasy", "School Life"),
                meta.getSubjects()
        );

        BookContent parsed = EpubContentParser.parse(epub, 8, assetsDir);
        assertEquals(
                Arrays.asList("Light Novel", "Action", "Adapted to Anime", "Fantasy", "School Life"),
                parsed.getGenres()
        );
        assertFalse(parsed.getJoinedGenres().contains("Tóm tắt"));
    }

    @Test
    public void extractGenres_handlesBrSeparatedLinesAndUnknownTitleFallback() throws Exception {
        File epub = tempFolder.newFile("br_unknown.epub");
        File assetsDir = tempFolder.newFolder("assets_br");

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");

            writeEntry(zos, "OEBPS/content.opf",
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>Unknown</dc:title>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"info\" href=\"info.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine><itemref idref=\"info\"/></spine>" +
                    "</package>");

            writeEntry(zos, "OEBPS/info.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <p>Tác giả: Ayasato Keishi<br/>Thể loại: Horror, Mystery; Psychological, horror<br/>Tóm tắt: Bí ẩn.</p>" +
                    "</body></html>");
        }

        EpubMetadata meta = EpubContentParser.extractMetadataOnly(epub, assetsDir);
        assertNotNull(meta);
        assertEquals("Ayasato Keishi", meta.getAuthor());
        assertEquals("Chưa có tiêu đề", meta.getTitle());
        assertFalse(EpubContentParser.isUsableTitle(meta.getTitle()));
        assertEquals(Arrays.asList("Horror", "Mystery", "Psychological"), meta.getSubjects());
    }

    @Test
    public void isUsableTitle_rejectsPlaceholders() {
        assertFalse(EpubContentParser.isUsableTitle(null));
        assertFalse(EpubContentParser.isUsableTitle(""));
        assertFalse(EpubContentParser.isUsableTitle("Unknown"));
        assertFalse(EpubContentParser.isUsableTitle("null"));
        assertFalse(EpubContentParser.isUsableTitle("Chưa có tiêu đề"));
        assertFalse(EpubContentParser.isUsableTitle("Không tiêu đề"));
        assertFalse(EpubContentParser.isUsableTitle("Sách #15"));
        assertTrue(EpubContentParser.isUsableTitle("Arifureta"));
        assertTrue(EpubContentParser.isUsableTitle("Cô Nàng Nghiện Game Sống Cùng Và Tình Yêu Thuần Khiết Thì Sao?"));
    }

    @Test
    public void matchesAllGenres_matchesSingleAndMultipleTokensAcrossCategoryAndServerCategory() {
        String genres = "Action, Fantasy, Mystery, Romance";
        String serverCat = "Kỹ năng sống";

        assertTrue(AdvancedSearchResultsActivity.matchesAllGenres(
                genres, serverCat, Collections.singletonList("Romance")));
        assertTrue(AdvancedSearchResultsActivity.matchesAllGenres(
                genres, serverCat, Arrays.asList("Action", "Mystery")));
        assertTrue(AdvancedSearchResultsActivity.matchesAllGenres(
                genres, serverCat, Collections.singletonList("Kỹ năng sống")));
        assertFalse(AdvancedSearchResultsActivity.matchesAllGenres(
                genres, serverCat, Arrays.asList("Action", "Horror")));
        assertTrue(AdvancedSearchResultsActivity.matchesAllGenres(
                genres, serverCat, Collections.emptyList()));
    }

    @Test
    public void archiveReader_detectsContainerAndUnsafeEntries_andLargeFrontMatterPreservesMetadata() throws Exception {
        File safeEpub = tempFolder.newFile("large_front.epub");
        File assetsDir = tempFolder.newFolder("assets_large_front");
        StringBuilder hugeParagraphs = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            hugeParagraphs.append("<p>Đoạn văn dài để mô phỏng chương gộp dung lượng lớn trong EPUB số ").append(i).append(".</p>");
        }

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(safeEpub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");

            writeEntry(zos, "OEBPS/content.opf",
                    "<package xmlns=\"http://www.idpf.org/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>Truyện Lớn</dc:title>" +
                    "    <dc:subject>Light Novel</dc:subject>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"intro\" href=\"intro.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine><itemref idref=\"intro\"/></spine>" +
                    "</package>");

            writeEntry(zos, "OEBPS/intro.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <p><b>Tác giả:</b> Nguyễn Văn A<br/><b>Thể loại:</b> Action, Fantasy &amp; Adventure</p>" +
                    hugeParagraphs +
                    "</body></html>");
        }

        try (EpubArchiveReader reader = new EpubArchiveReader(safeEpub)) {
            assertFalse(reader.hasUnsafeEntry());
            assertTrue(reader.hasContainerXml());
            EpubMetadata meta = EpubContentParser.extractMetadataOnly(reader, assetsDir);
            assertNotNull(meta);
            assertEquals("Truyện Lớn", meta.getTitle());
            assertEquals("Nguyễn Văn A", meta.getAuthor());
            assertEquals(Arrays.asList("Light Novel", "Action", "Fantasy & Adventure"), meta.getSubjects());
        }

        File unsafeEpub = tempFolder.newFile("unsafe.epub");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(unsafeEpub))) {
            writeEntry(zos, "../evil.txt", "bad");
        }
        try (EpubArchiveReader unsafeReader = new EpubArchiveReader(unsafeEpub)) {
            assertTrue(unsafeReader.hasUnsafeEntry());
            assertFalse(unsafeReader.hasContainerXml());
        }
    }

    @Test
    public void extractDescription_prefersOpfHtmlAndFallsBackToIntroSummaryWithoutChapterLeak() throws Exception {
        // 1. Escaped HTML in dc:description
        File opfDescEpub = tempFolder.newFile("opf_desc.epub");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(opfDescEpub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"EPUB/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");
            writeEntry(zos, "EPUB/content.opf",
                    "<package xmlns=\"http://www.idpf.org/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>Book OPF Desc</dc:title>" +
                    "    <dc:description>&lt;p&gt;Đoạn giới thiệu thứ nhất.&lt;/p&gt;&lt;p&gt;Đoạn giới thiệu thứ hai.&lt;/p&gt;</dc:description>" +
                    "  </metadata>" +
                    "  <manifest><item id=\"ch1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/></manifest>" +
                    "  <spine><itemref idref=\"ch1\"/></spine>" +
                    "</package>");
            writeEntry(zos, "EPUB/ch1.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><h1>Chương 1</h1><p>Nội dung chương 1.</p></body></html>");
        }
        EpubMetadata opfMeta = EpubContentParser.extractMetadataOnly(opfDescEpub, tempFolder.newFolder("assets_opf_desc"));
        assertNotNull(opfMeta);
        assertEquals("Đoạn giới thiệu thứ nhất.\n\nĐoạn giới thiệu thứ hai.", opfMeta.getDescription());

        // 2. Empty dc:description -> extract from intro.xhtml .summary-content (like real LN EPUBs)
        File introSummaryEpub = tempFolder.newFile("intro_summary.epub");
        File introAssets = tempFolder.newFolder("assets_intro_summary");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(introSummaryEpub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"EPUB/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");
            writeEntry(zos, "EPUB/content.opf",
                    "<package xmlns=\"http://www.idpf.org/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
                    "    <dc:title>1LDK, Soshite 2 JK. - Tập 01</dc:title>" +
                    "  </metadata>" +
                    "  <manifest>" +
                    "    <item id=\"intro\" href=\"intro.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "    <item id=\"ch1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine><itemref idref=\"intro\"/><itemref idref=\"ch1\"/></spine>" +
                    "</package>");
            writeEntry(zos, "EPUB/intro.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <div class=\"intro-box\">" +
                    "    <h1>1LDK, Soshite 2 JK.</h1>" +
                    "    <p><b>Tác giả:</b> Fukuyama Yoji</p>" +
                    "    <div class=\"summary-box\"><h4>Tóm tắt</h4><div class=\"summary-content\">" +
                    "      <p>Khoảng cách tình cảm trong căn hộ 1LDK.</p>" +
                    "      <p>---</p>" +
                    "      <p>Chàng nhân viên văn phòng sống chung với hai nữ sinh.</p>" +
                    "    </div></div>" +
                    "  </div>" +
                    "</body></html>");
            writeEntry(zos, "EPUB/ch1.xhtml",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><h1>Chương 1</h1><p>Mở đầu chương một.</p></body></html>");
        }
        BookContent parsedIntro = EpubContentParser.parse(introSummaryEpub, 4, introAssets);
        assertEquals(
                "Khoảng cách tình cảm trong căn hộ 1LDK.\n\nChàng nhân viên văn phòng sống chung với hai nữ sinh.",
                parsedIntro.getDescription()
        );

        // 3. No dc:description and no summary section -> must NOT leak Chapter 1 text
        File noSummaryEpub = tempFolder.newFile("no_summary.epub");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(noSummaryEpub))) {
            writeEntry(zos, "META-INF/container.xml",
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
                    "  <rootfiles><rootfile full-path=\"content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>" +
                    "</container>");
            writeEntry(zos, "content.opf",
                    "<package xmlns=\"http://www.idpf.org/opf\" version=\"2.0\">" +
                    "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>Unknown</dc:title></metadata>" +
                    "  <manifest>" +
                    "    <item id=\"p0\" href=\"index_0.html\" media-type=\"application/xhtml+xml\"/>" +
                    "    <item id=\"p1\" href=\"index_1.html\" media-type=\"application/xhtml+xml\"/>" +
                    "  </manifest>" +
                    "  <spine><itemref idref=\"p0\"/><itemref idref=\"p1\"/></spine>" +
                    "</package>");
            writeEntry(zos, "index_0.html",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <p>Arifureta After</p><p>Tác giả : Shirakome Ryou</p>" +
                    "</body></html>");
            writeEntry(zos, "index_1.html",
                    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" +
                    "  <p>Chương 1 : Khởi đầu</p><p>Đây là nội dung chương một không phải tóm tắt.</p>" +
                    "</body></html>");
        }
        EpubMetadata noDescMeta = EpubContentParser.extractMetadataOnly(noSummaryEpub, tempFolder.newFolder("assets_no_desc"));
        assertNotNull(noDescMeta);
        assertFalse(EpubContentParser.isUsableDescription(noDescMeta.getDescription()));
    }

    @Test
    public void metadataRelatedness_distinguishesExtendedTitleFromMismatchedBook() {
        assertTrue(com.example.group12.repository.BookRepository.areMetadataTextsRoughlyRelated(
                "1LDK, Soshite 2 JK. - Tập 01",
                "1LDK, Soshite 2 JK. - Tập 01 Chàng nhân viên văn phòng 26 tuổi"
        ));
        assertFalse(com.example.group12.repository.BookRepository.areMetadataTextsRoughlyRelated(
                "Lập trình SQL Server",
                "1LDK, Soshite 2 JK. - Tập 01"
        ));
        assertFalse(EpubContentParser.isUsableDescription("Mô tả nội dung cuốn sách..."));
        assertFalse(EpubContentParser.isUsableDescription("Đang cập nhật..."));
    }

    private void writeEntry(ZipOutputStream zos, String path, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(path));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
