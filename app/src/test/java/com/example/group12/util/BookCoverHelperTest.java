package com.example.group12.util;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BookCoverHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void resolveGlideModel_handlesHttpHttpsAndContentUrls() {
        assertEquals("http://example.com/a.jpg", BookCoverHelper.resolveGlideModel("http://example.com/a.jpg"));
        assertEquals("https://cdn.example.com/b.png", BookCoverHelper.resolveGlideModel("  https://cdn.example.com/b.png  "));
        assertEquals("content://media/external/images/media/42",
                BookCoverHelper.resolveGlideModel("content://media/external/images/media/42"));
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
    public void resolveGlideModel_returnsExistingLocalFileAndFileUri() throws Exception {
        File f = tempFolder.newFile("cover.jpg");
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(new byte[]{1, 2, 3, 4});
        }
        Object resolved = BookCoverHelper.resolveGlideModel(f.getAbsolutePath());
        assertTrue(resolved instanceof File);
        assertEquals(f.getAbsolutePath(), ((File) resolved).getAbsolutePath());

        String fileUri = "file://" + f.getAbsolutePath();
        if (fileUri.startsWith("file:///")) {
            Object resolvedUri = BookCoverHelper.resolveGlideModel(fileUri);
            assertTrue(resolvedUri instanceof File);
            assertEquals(f.getAbsolutePath(), ((File) resolvedUri).getAbsolutePath());
        }
    }

    @Test
    public void resolveGlideModel_rejectsMissingLocalAndEmptyPaths() {
        assertNull(BookCoverHelper.resolveGlideModel(null));
        assertNull(BookCoverHelper.resolveGlideModel(""));
        assertNull(BookCoverHelper.resolveGlideModel("   "));
        assertNull(BookCoverHelper.resolveGlideModel("null"));
        assertNull(BookCoverHelper.resolveGlideModel("/data/user/0/com.example.group12/files/missing.jpg"));
        assertNull(BookCoverHelper.resolveGlideModel("/storage/emulated/0/missing.png"));
        assertNull(BookCoverHelper.resolveGlideModel("file:///data/user/0/com.example.group12/files/missing.jpg"));
        assertNull(BookCoverHelper.resolveGlideModel("ftp://invalid.host/cover.png"));
    }

    @Test
    public void resolveGlideSignatureKey_changesWhenLocalFileIsOverwritten() throws Exception {
        File f = tempFolder.newFile("cover_sig.jpg");
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(new byte[]{1, 2, 3, 4});
        }
        String sig1 = BookCoverHelper.resolveGlideSignatureKey(f);
        assertNotNull(sig1);

        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
        }
        String sig2 = BookCoverHelper.resolveGlideSignatureKey(f);
        assertNotNull(sig2);
        assertNotEquals("Glide signature must change when overwritten cover size changes", sig1, sig2);

        assertNull(BookCoverHelper.resolveGlideSignatureKey("http://example.com/a.jpg"));
    }

    @Test
    public void isRemoteHttpUrl_detectsOnlyHttpAndHttps() {
        assertTrue(BookCoverHelper.isRemoteHttpUrl("http://example.com/cover.jpg"));
        assertTrue(BookCoverHelper.isRemoteHttpUrl("  https://cdn.example.com/cover.png  "));
        assertFalse(BookCoverHelper.isRemoteHttpUrl("/data/user/0/app/cover.jpg"));
        assertFalse(BookCoverHelper.isRemoteHttpUrl(null));
    }
}
