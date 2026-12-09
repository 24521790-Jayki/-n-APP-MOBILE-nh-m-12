package com.example.group12.parser;

import org.mozilla.universalchardet.UniversalDetector;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Clean-room, Zip-Slip-safe EPUB archive reader with automatic charset detection
 * (juniversalchardet + XML encoding prolog) and disk-backed image asset extraction.
 */
public class EpubArchiveReader implements Closeable {

    private static final Pattern XML_ENCODING_PATTERN =
            Pattern.compile("encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_CHARSET_PATTERN =
            Pattern.compile("charset\\s*=\\s*[\"']?([A-Za-z0-9._-]+)", Pattern.CASE_INSENSITIVE);

    private static final int IO_BUFFER_SIZE = 65536;

    private final ZipFile zipFile;
    private final Map<String, ZipEntry> exactEntryMap = new HashMap<>();
    private final Map<String, ZipEntry> lowerEntryMap = new HashMap<>();
    private boolean unsafeEntryDetected = false;
    private boolean hasContainerXml = false;

    public EpubArchiveReader(File epubFile) throws IOException {
        this.zipFile = new ZipFile(epubFile);
        indexEntries();
    }

    private void indexEntries() {
        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String rawName = entry.getName();
            if (isUnsafePath(rawName)) {
                unsafeEntryDetected = true;
                continue;
            }
            if (entry.isDirectory()) continue;
            String normalized = normalizeArchivePath(rawName);
            if ("META-INF/container.xml".equalsIgnoreCase(normalized)) {
                hasContainerXml = true;
            }
            exactEntryMap.put(rawName, entry);
            exactEntryMap.put(normalized, entry);
            lowerEntryMap.put(normalized.toLowerCase(Locale.ROOT), entry);
        }
    }

    public boolean hasUnsafeEntry() {
        return unsafeEntryDetected;
    }

    public boolean hasContainerXml() {
        return hasContainerXml;
    }

    public static boolean isUnsafePath(String path) {
        if (path == null || path.isEmpty()) return true;
        String clean = path.replace('\\', '/');
        if (clean.startsWith("/") || clean.contains(":")) return true;
        for (String segment : clean.split("/")) {
            if ("..".equals(segment)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resolves a relative href against a base directory inside the EPUB archive,
     * stripping fragments and URL-decoding cleanly while preventing traversal outside root.
     */
    public static String resolveRelativePath(String baseDir, String relativeHref) {
        if (relativeHref == null) return "";
        String href = relativeHref.trim();
        int hash = href.indexOf('#');
        if (hash >= 0) {
            href = href.substring(0, hash);
        }
        int query = href.indexOf('?');
        if (query >= 0) {
            href = href.substring(0, query);
        }
        href = decodeUrlSafe(href);
        href = href.replace('\\', '/');

        String combined;
        if (href.startsWith("/")) {
            combined = href.substring(1);
        } else if (baseDir != null && !baseDir.isEmpty()) {
            combined = baseDir + "/" + href;
        } else {
            combined = href;
        }
        return normalizeArchivePath(combined);
    }

    public static String normalizeArchivePath(String path) {
        if (path == null) return "";
        String decoded = decodeUrlSafe(path).replace('\\', '/');
        StringBuilder sb = new StringBuilder();
        for (String part : decoded.split("/")) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                int idx = sb.lastIndexOf("/");
                if (idx >= 0) {
                    sb.setLength(idx);
                } else {
                    sb.setLength(0);
                }
            } else {
                if (sb.length() > 0) sb.append('/');
                sb.append(part);
            }
        }
        return sb.toString();
    }

    public static String getParentDirectory(String archivePath) {
        if (archivePath == null || archivePath.isEmpty()) return "";
        String norm = normalizeArchivePath(archivePath);
        int slash = norm.lastIndexOf('/');
        return slash > 0 ? norm.substring(0, slash) : "";
    }

    public static String decodeUrlSafe(String value) {
        if (value == null) return "";
        try {
            // Preserve literal '+' signs in file names
            return URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    public ZipEntry findEntry(String path) {
        if (path == null || path.isEmpty()) return null;
        ZipEntry entry = exactEntryMap.get(path);
        if (entry != null) return entry;

        String normalized = normalizeArchivePath(path);
        entry = exactEntryMap.get(normalized);
        if (entry != null) return entry;

        return lowerEntryMap.get(normalized.toLowerCase(Locale.ROOT));
    }

    public byte[] readEntryBytes(String path) throws IOException {
        ZipEntry entry = findEntry(path);
        if (entry == null) return null;
        return readEntryBytes(entry);
    }

    public byte[] readEntryBytes(ZipEntry entry) throws IOException {
        if (entry == null) return null;
        InputStream stream;
        synchronized (zipFile) {
            stream = zipFile.getInputStream(entry);
        }
        try (InputStream is = stream;
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[IO_BUFFER_SIZE];
            int read;
            while ((read = is.read(buffer)) != -1) {
                baos.write(buffer, 0, read);
            }
            return baos.toByteArray();
        }
    }

    /**
     * Reads a text/XML/XHTML entry with automatic charset detection.
     */
    public String readEntryText(String path) throws IOException {
        byte[] bytes = readEntryBytes(path);
        if (bytes == null) return null;
        return decodeTextBytes(bytes);
    }

    public static String decodeTextBytes(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        Charset charset = detectCharset(bytes);
        String text = new String(bytes, charset);
        // Strip UTF-8 BOM if present
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        return text;
    }

    public static Charset detectCharset(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return StandardCharsets.UTF_8;

        // 1. Check BOM first
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return StandardCharsets.UTF_8;
        }
        if (bytes.length >= 2) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            if (b0 == 0xFE && b1 == 0xFF) return StandardCharsets.UTF_16BE;
            if (b0 == 0xFF && b1 == 0xFE) return StandardCharsets.UTF_16LE;
        }

        // 2. Inspect XML prolog / HTML meta charset in first 1024 bytes
        int headerLen = Math.min(bytes.length, 1024);
        String asciiHeader = new String(bytes, 0, headerLen, StandardCharsets.ISO_8859_1);
        Charset declared = extractDeclaredCharset(asciiHeader);
        if (declared != null) {
            return declared;
        }

        // 3. Fast UTF-8 validity check before invoking UniversalDetector
        if (isValidUtf8(bytes)) {
            return StandardCharsets.UTF_8;
        }

        // 4. Statistical detection via juniversalchardet for legacy encodings
        try {
            UniversalDetector detector = new UniversalDetector(null);
            detector.handleData(bytes, 0, Math.min(bytes.length, 65536));
            detector.dataEnd();
            String detectedName = detector.getDetectedCharset();
            detector.reset();
            if (detectedName != null && Charset.isSupported(detectedName)) {
                return Charset.forName(detectedName);
            }
        } catch (Throwable ignored) {
        }

        return StandardCharsets.UTF_8;
    }

    private static boolean isValidUtf8(byte[] bytes) {
        int i = 0;
        int len = bytes.length;
        while (i < len) {
            int b0 = bytes[i] & 0xFF;
            if (b0 <= 0x7F) {
                i++;
            } else if ((b0 & 0xE0) == 0xC0) {
                if (i + 1 >= len) return false;
                int b1 = bytes[i + 1] & 0xFF;
                if ((b1 & 0xC0) != 0x80 || b0 < 0xC2) return false;
                i += 2;
            } else if ((b0 & 0xF0) == 0xE0) {
                if (i + 2 >= len) return false;
                int b1 = bytes[i + 1] & 0xFF;
                int b2 = bytes[i + 2] & 0xFF;
                if ((b1 & 0xC0) != 0x80 || (b2 & 0xC0) != 0x80) return false;
                if (b0 == 0xE0 && b1 < 0xA0) return false;
                if (b0 == 0xED && b1 >= 0xA0) return false;
                i += 3;
            } else if ((b0 & 0xF8) == 0xF0) {
                if (i + 3 >= len) return false;
                int b1 = bytes[i + 1] & 0xFF;
                int b2 = bytes[i + 2] & 0xFF;
                int b3 = bytes[i + 3] & 0xFF;
                if ((b1 & 0xC0) != 0x80 || (b2 & 0xC0) != 0x80 || (b3 & 0xC0) != 0x80) return false;
                if (b0 == 0xF0 && b1 < 0x90) return false;
                if (b0 > 0xF4 || (b0 == 0xF4 && b1 > 0x8F)) return false;
                i += 4;
            } else {
                return false;
            }
        }
        return true;
    }

    private static Charset extractDeclaredCharset(String header) {
        Matcher xmlMatcher = XML_ENCODING_PATTERN.matcher(header);
        if (xmlMatcher.find()) {
            String name = xmlMatcher.group(1);
            if (name != null && Charset.isSupported(name)) {
                return Charset.forName(name);
            }
        }
        Matcher htmlMatcher = HTML_CHARSET_PATTERN.matcher(header);
        if (htmlMatcher.find()) {
            String name = htmlMatcher.group(1);
            if (name != null && Charset.isSupported(name)) {
                return Charset.forName(name);
            }
        }
        return null;
    }

    /**
     * Extracts all image assets from the EPUB into targetDir (with Zip-Slip protection)
     * and returns lookup keys (archive path, OPF-relative path, lowercase, basename) -> absolute file path.
     * Skips re-writing files that already exist with matching size.
     */
    public Map<String, String> extractImagesToDisk(String opfDir, File targetDir) {
        Map<String, String> imageMap = new HashMap<>();
        if (targetDir == null) return imageMap;
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }

        Path targetRootPath = targetDir.toPath().toAbsolutePath().normalize();
        Set<File> createdDirs = new HashSet<>();
        byte[] buf = new byte[IO_BUFFER_SIZE];

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) continue;
            String rawName = entry.getName();
            if (isUnsafePath(rawName)) continue;

            String lower = rawName.toLowerCase(Locale.ROOT);
            if (!isImageFile(lower)) continue;

            String normalized = normalizeArchivePath(rawName);
            Path outPath = targetRootPath.resolve(normalized).normalize();
            if (!outPath.startsWith(targetRootPath)) {
                continue; // Zip-Slip defense
            }
            File outFile = outPath.toFile();
            try {
                File parent = outFile.getParentFile();
                if (parent != null && createdDirs.add(parent) && !parent.exists()) {
                    parent.mkdirs();
                }

                long expectedSize = entry.getSize();
                if (!outFile.exists() || (expectedSize >= 0 && outFile.length() != expectedSize)) {
                    try (InputStream is = zipFile.getInputStream(entry);
                         FileOutputStream fos = new FileOutputStream(outFile)) {
                        int len;
                        while ((len = is.read(buf)) != -1) {
                            fos.write(buf, 0, len);
                        }
                    }
                }

                String absPath = outFile.getAbsolutePath();
                imageMap.put(normalized, absPath);
                imageMap.put(normalized.toLowerCase(Locale.ROOT), absPath);
                if (opfDir != null && !opfDir.isEmpty() && normalized.startsWith(opfDir + "/")) {
                    String rel = normalized.substring(opfDir.length() + 1);
                    imageMap.put(rel, absPath);
                    imageMap.put(rel.toLowerCase(Locale.ROOT), absPath);
                }
                String fileName = normalized.substring(normalized.lastIndexOf('/') + 1);
                imageMap.putIfAbsent(fileName, absPath);
                imageMap.putIfAbsent(fileName.toLowerCase(Locale.ROOT), absPath);
            } catch (IOException ignored) {
            }
        }
        return imageMap;
    }

    /**
     * Extracts a single specific entry (such as the cover image) directly to destFile atomically.
     */
    public boolean extractEntryToFile(String archivePath, File destFile) {
        if (archivePath == null || destFile == null) return false;
        ZipEntry entry = findEntry(archivePath);
        if (entry == null) return false;
        File tempFile = null;
        try {
            File parent = destFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            tempFile = File.createTempFile(".tmp_extract_", ".part", parent);
            InputStream stream;
            synchronized (zipFile) {
                stream = zipFile.getInputStream(entry);
            }
            try (InputStream is = stream;
                 FileOutputStream fos = new FileOutputStream(tempFile)) {
                byte[] buf = new byte[IO_BUFFER_SIZE];
                int len;
                while ((len = is.read(buf)) != -1) {
                    fos.write(buf, 0, len);
                }
                fos.flush();
            }
            if (!tempFile.exists() || tempFile.length() <= 0) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
                return false;
            }
            if (destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
            if (!tempFile.renameTo(destFile)) {
                java.nio.file.Files.copy(
                        tempFile.toPath(),
                        destFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING
                );
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
            }
            return destFile.exists() && destFile.length() > 0;
        } catch (IOException e) {
            if (tempFile != null && tempFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
            }
            return false;
        }
    }

    public static boolean isImageFile(String lowerName) {
        return lowerName.endsWith(".jpg")
                || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png")
                || lowerName.endsWith(".gif")
                || lowerName.endsWith(".webp")
                || lowerName.endsWith(".bmp")
                || lowerName.endsWith(".svg");
    }

    @Override
    public void close() throws IOException {
        zipFile.close();
    }
}
