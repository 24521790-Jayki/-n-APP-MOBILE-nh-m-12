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

    private void writeEntry(ZipOutputStream zos, String path, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(path));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
