package com.example.group12.opds;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Clean-room pure-Java data model representing an OPDS 1.x (Atom XML) or OPDS 2.0 (JSON) catalog feed.
 */
public class OpdsFeed {

    public String title;
    public String baseUrl;
    public String nextPageUrl;
    public String searchUrl;
    public List<OpdsEntry> entries = new ArrayList<>();

    public static class OpdsLink {
        public String href;
        public String rel;
        public String type;
        public String title;

        public OpdsLink(String href, String rel, String type, String title) {
            this.href = href;
            this.rel = rel;
            this.type = type;
            this.title = title;
        }
    }

    public static class OpdsEntry {
        public String id;
        public String title;
        public String author;
        public String summary;
        public String coverUrl;
        public String epubDownloadUrl;
        public String navigationUrl;
        public List<OpdsLink> links = new ArrayList<>();

        public boolean isBook() {
            return epubDownloadUrl != null && !epubDownloadUrl.isEmpty();
        }

        public boolean isNavigation() {
            return !isBook() && navigationUrl != null && !navigationUrl.isEmpty();
        }
    }

    public static boolean isEpubType(String type) {
        if (type == null) return false;
        String lower = type.toLowerCase(Locale.ROOT);
        return lower.contains("application/epub+zip") || lower.contains("application/epub");
    }

    public static boolean isFeedType(String type) {
        if (type == null) return false;
        String lower = type.toLowerCase(Locale.ROOT);
        return lower.contains("application/atom+xml")
                || lower.contains("application/opds+json")
                || lower.contains("profile=opds-catalog");
    }
}
