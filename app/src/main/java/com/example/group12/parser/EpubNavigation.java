package com.example.group12.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Representation of EPUB Navigation (from EPUB 3 nav.xhtml or nested EPUB 2 NCX),
 * preserving nested hierarchy depth and #fragment anchors.
 */
public class EpubNavigation {

    public static class NavPoint {
        private final String id;
        private final String label;
        private final String contentHref;
        private final int playOrder;
        private final int depth;
        private final List<NavPoint> children = new ArrayList<>();

        public NavPoint(String id, String label, String contentHref, int playOrder) {
            this(id, label, contentHref, playOrder, 0);
        }

        public NavPoint(String id, String label, String contentHref, int playOrder, int depth) {
            this.id = id;
            this.label = label != null ? label.trim() : "";
            this.contentHref = contentHref != null ? contentHref.trim() : "";
            this.playOrder = playOrder;
            this.depth = Math.max(0, depth);
        }

        public String getId() { return id; }
        public String getLabel() { return label; }
        public String getContentHref() { return contentHref; }
        public int getPlayOrder() { return playOrder; }
        public int getDepth() { return depth; }
        public List<NavPoint> getChildren() { return children; }
        public void addChild(NavPoint child) { children.add(child); }

        public String getBaseHref() {
            int hash = contentHref.indexOf('#');
            String base = hash >= 0 ? contentHref.substring(0, hash) : contentHref;
            return EpubArchiveReader.normalizeArchivePath(base);
        }

        public String getFragment() {
            int hash = contentHref.indexOf('#');
            if (hash >= 0 && hash + 1 < contentHref.length()) {
                return EpubArchiveReader.decodeUrlSafe(contentHref.substring(hash + 1)).trim();
            }
            return "";
        }
    }

    private final List<NavPoint> navPoints = new ArrayList<>();
    private Map<String, List<NavPoint>> pathIndex;
    private Map<String, List<NavPoint>> fileNameIndex;
    private int indexedRootSize = -1;

    public List<NavPoint> getNavPoints() { return navPoints; }
    public synchronized void addNavPoint(NavPoint navPoint) {
        navPoints.add(navPoint);
        pathIndex = null;
        fileNameIndex = null;
    }
    public boolean isEmpty() { return navPoints.isEmpty(); }

    /**
     * Returns all NavPoints flattened in reading order (depth-first).
     */
    public List<NavPoint> flatten() {
        List<NavPoint> result = new ArrayList<>();
        flattenRecursive(navPoints, result);
        return result;
    }

    private void flattenRecursive(List<NavPoint> nodes, List<NavPoint> out) {
        for (NavPoint np : nodes) {
            out.add(np);
            if (!np.getChildren().isEmpty()) {
                flattenRecursive(np.getChildren(), out);
            }
        }
    }

    private synchronized void ensureIndex() {
        if (pathIndex != null && fileNameIndex != null && indexedRootSize == navPoints.size()) {
            return;
        }
        Map<String, List<NavPoint>> newPathIndex = new HashMap<>();
        Map<String, List<NavPoint>> newFileIndex = new HashMap<>();
        for (NavPoint np : flatten()) {
            String npBase = normalizeComparablePath(np.getBaseHref());
            if (!npBase.isEmpty()) {
                newPathIndex.computeIfAbsent(npBase, k -> new ArrayList<>()).add(np);
                String fileName = fileNameOf(npBase);
                if (!fileName.isEmpty()) {
                    newFileIndex.computeIfAbsent(fileName, k -> new ArrayList<>()).add(np);
                }
            }
        }
        this.pathIndex = newPathIndex;
        this.fileNameIndex = newFileIndex;
        this.indexedRootSize = navPoints.size();
    }

    /**
     * Finds the first matching NavPoint by archive path or filename (ignoring fragment).
     */
    public NavPoint findByHref(String targetHref) {
        List<NavPoint> matches = findAllByBaseHref(targetHref);
        return matches.isEmpty() ? null : matches.get(0);
    }

    /**
     * Finds all NavPoints targeting the same XHTML document (useful for fragment-based chapter splitting).
     */
    public List<NavPoint> findAllByBaseHref(String targetHref) {
        if (targetHref == null || targetHref.isEmpty()) return Collections.emptyList();

        ensureIndex();
        String normTarget = normalizeComparablePath(targetHref);
        List<NavPoint> exact = pathIndex.get(normTarget);
        if (exact != null && !exact.isEmpty()) {
            return exact;
        }

        String targetFileName = fileNameOf(normTarget);
        if (!targetFileName.isEmpty()) {
            List<NavPoint> byName = fileNameIndex.get(targetFileName);
            if (byName != null && !byName.isEmpty()) {
                return byName;
            }
        }
        return Collections.emptyList();
    }

    private static String normalizeComparablePath(String href) {
        if (href == null) return "";
        int hash = href.indexOf('#');
        String base = hash >= 0 ? href.substring(0, hash) : href;
        return EpubArchiveReader.normalizeArchivePath(base).toLowerCase(Locale.ROOT);
    }

    private static String fileNameOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }
}
