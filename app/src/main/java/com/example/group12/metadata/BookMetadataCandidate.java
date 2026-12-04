package com.example.group12.metadata;

import java.util.ArrayList;
import java.util.List;

/**
 * Model representing a candidate metadata result retrieved from external providers
 * (Google Books, AniList, Open Library) with confidence score and match reasons.
 */
public class BookMetadataCandidate {

    private String title;
    private String originalTitle;
    private String author;
    private String translator;
    private String publisher;
    private String publicationYear;
    private String description;
    private String coverImageUrl;
    private String isbn;
    private String language;
    private String providerName;
    private int confidenceScore;
    private final List<String> matchReasons = new ArrayList<>();
    private final List<String> conflictReasons = new ArrayList<>();

    public BookMetadataCandidate(String providerName) {
        this.providerName = providerName;
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getOriginalTitle() { return originalTitle; }
    public void setOriginalTitle(String originalTitle) { this.originalTitle = originalTitle; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public String getTranslator() { return translator; }
    public void setTranslator(String translator) { this.translator = translator; }

    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { this.publisher = publisher; }

    public String getPublicationYear() { return publicationYear; }
    public void setPublicationYear(String publicationYear) { this.publicationYear = publicationYear; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }

    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { this.isbn = isbn; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }

    public int getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(int confidenceScore) { this.confidenceScore = confidenceScore; }

    public List<String> getMatchReasons() { return matchReasons; }
    public void addMatchReason(String reason) { matchReasons.add(reason); }

    public List<String> getConflictReasons() { return conflictReasons; }
    public void addConflictReason(String reason) { conflictReasons.add(reason); }
}
