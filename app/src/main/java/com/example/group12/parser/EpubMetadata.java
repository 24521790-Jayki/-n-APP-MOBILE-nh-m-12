package com.example.group12.parser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Represent metadata extracted from an EPUB document with multi-source fallback
 * and provenance tracking (OPF, Title Page, External Search, User Corrected).
 */
public class EpubMetadata {

    public enum Provenance {
        EPUB_OPF,
        EPUB_TITLE_PAGE,
        EPUB_CONTENT_STRUCTURE,
        GOOGLE_BOOKS,
        ANILIST,
        OPEN_LIBRARY,
        WIKIDATA,
        USER_EDITED,
        INFERRED
    }

    private String title;
    private String originalTitle;
    private String author;
    private String translator;
    private String publisher;
    private String publicationDate;
    private String description;
    private String language;
    private String identifier; // ISBN or UUID
    private String isbn;
    private String seriesName;
    private Integer seriesIndex;

    private String coverPath;
    private String coverBase64;
    private String coverType; // "EPUB3_PROPERTY", "EPUB2_META", "TITLE_PAGE", "PLACEHOLDER"
    private final List<String> subjects = new ArrayList<>();

    private final Map<String, Provenance> fieldProvenance = new HashMap<>();

    public EpubMetadata() {
        this.title = "";
        this.author = "";
        this.language = "vi";
        this.coverType = "NONE";
    }

    public List<String> getSubjects() { return subjects; }

    public void addSubject(String subject) {
        if (subject == null) return;
        String clean = subject.trim();
        if (clean.isEmpty()) return;
        for (String existing : subjects) {
            if (existing.equalsIgnoreCase(clean)) {
                return;
            }
        }
        subjects.add(clean);
    }

    public void addSubjects(List<String> list) {
        if (list == null) return;
        for (String s : list) {
            addSubject(s);
        }
    }

    public String getJoinedSubjects() {
        return subjects.isEmpty() ? "" : String.join(", ", subjects);
    }

    // Getters and Setters
    public String getTitle() { return title; }
    public void setTitle(String title, Provenance source) {
        this.title = title != null ? title.trim() : "";
        this.fieldProvenance.put("title", source);
    }

    public String getOriginalTitle() { return originalTitle; }
    public void setOriginalTitle(String originalTitle) { this.originalTitle = originalTitle; }

    public String getAuthor() { return author; }
    public void setAuthor(String author, Provenance source) {
        this.author = author != null ? author.trim() : "";
        this.fieldProvenance.put("author", source);
    }

    public String getTranslator() { return translator; }
    public void setTranslator(String translator) { this.translator = translator; }

    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { this.publisher = publisher; }

    public String getPublicationDate() { return publicationDate; }
    public void setPublicationDate(String publicationDate) { this.publicationDate = publicationDate; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getLanguage() { return language; }
    public void setLanguage(String language, Provenance source) {
        this.language = language != null ? language.trim() : "vi";
        this.fieldProvenance.put("language", source);
    }

    public String getIdentifier() { return identifier; }
    public void setIdentifier(String identifier) { this.identifier = identifier; }

    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { this.isbn = isbn; }

    public String getSeriesName() { return seriesName; }
    public void setSeriesName(String seriesName) { this.seriesName = seriesName; }

    public Integer getSeriesIndex() { return seriesIndex; }
    public void setSeriesIndex(Integer seriesIndex) { this.seriesIndex = seriesIndex; }

    public String getCoverPath() { return coverPath; }
    public void setCoverPath(String coverPath) { this.coverPath = coverPath; }

    public String getCoverBase64() { return coverBase64; }
    public void setCoverBase64(String coverBase64) { this.coverBase64 = coverBase64; }

    public String getCoverType() { return coverType; }
    public void setCoverType(String coverType) { this.coverType = coverType; }

    public Provenance getProvenance(String field) {
        return fieldProvenance.getOrDefault(field, Provenance.EPUB_OPF);
    }
}
