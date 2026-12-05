package com.example.group12.util;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BookCoverHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void resolveGlideModel_handlesHttpAndHttpsUrls() {
        assertEquals("http://example.com/a.jpg", BookCoverHelper.resolveGlideModel("http://example.com/a.jpg"));
        assertEquals("https://cdn.example.com/b.png", BookCoverHelper.resolveGlideModel("  https://cdn.example.com/b.png  "));
    }

    @Test
    public void resolveGlideModel_prependsServerOriginForRelativeServerPaths() {
        assertEquals(
                BookCoverHelper.SERVER_ORIGIN + "uploads/covers/book1.jpg",
                BookCoverHelper.resolveGlideModel("uploads/covers/book1.jpg")
        );
        assertEquals(
                BookCoverHelper.SERVER_ORIGIN + "uploads/covers/book1.jpg",
                BookCoverHelper.resolveGlideModel("/uploads/covers/book1.jpg")
        );
    }

    @Test
    public void resolveGlideModel_returnsExistingLocalFile() throws Exception {
        File f = tempFolder.newFile("cover.jpg");
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(new byte[]{1, 2, 3, 4});
        }
        Object resolved = BookCoverHelper.resolveGlideModel(f.getAbsolutePath());
        assertTrue(resolved instanceof File);
        assertEquals(f.getAbsolutePath(), ((File) resolved).getAbsolutePath());
    }

    @Test
    public void resolveGlideModel_rejectsMissingLocalAndEmptyPaths() {
        assertNull(BookCoverHelper.resolveGlideModel(null));
        assertNull(BookCoverHelper.resolveGlideModel(""));
        assertNull(BookCoverHelper.resolveGlideModel("   "));
        assertNull(BookCoverHelper.resolveGlideModel("null"));
        assertNull(BookCoverHelper.resolveGlideModel("/data/user/0/com.example.group12/files/missing.jpg"));
        assertNull(BookCoverHelper.resolveGlideModel("/storage/emulated/0/missing.png"));
        assertNull(BookCoverHelper.resolveGlideModel("ftp://invalid.host/cover.png"));
    }
}
