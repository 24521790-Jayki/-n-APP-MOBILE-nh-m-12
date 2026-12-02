package com.example.group12.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// Mo hinh du lieu cho mot doan van trong chuong sach
public class Paragraph implements Serializable {
    private String paragraphId; // VD: "chap_1_para_3"
    private int paragraphIndex;
    private String fullText;
    private String paragraphType = "body"; // "heading", "center", "body", "blockquote", "image"
    private List<Sentence> sentences;
    private String imageUrl; // For image paragraphs (base64 or file path)
    private String imageAltText; // Alt text for accessibility

    public Paragraph() {
        this.sentences = new ArrayList<>();
    }

    public Paragraph(String paragraphId, int paragraphIndex, String fullText, List<Sentence> sentences) {
        this.paragraphId = paragraphId;
        this.paragraphIndex = paragraphIndex;
        this.fullText = fullText;
        this.sentences = sentences != null ? sentences : new ArrayList<>();
    }

    public Paragraph(String paragraphId, int paragraphIndex, String fullText, String paragraphType, List<Sentence> sentences) {
        this.paragraphId = paragraphId;
        this.paragraphIndex = paragraphIndex;
        this.fullText = fullText;
        this.paragraphType = paragraphType != null ? paragraphType : "body";
        this.sentences = sentences != null ? sentences : new ArrayList<>();
    }

    // Constructor for image paragraphs
    public Paragraph(String paragraphId, int paragraphIndex, String imageUrl, String imageAltText) {
        this.paragraphId = paragraphId;
        this.paragraphIndex = paragraphIndex;
        this.fullText = "";
        this.paragraphType = "image";
        this.sentences = new ArrayList<>();
        this.imageUrl = imageUrl;
        this.imageAltText = imageAltText;
    }

    public String getParagraphId() { return paragraphId; }
    public void setParagraphId(String paragraphId) { this.paragraphId = paragraphId; }

    public int getParagraphIndex() { return paragraphIndex; }
    public void setParagraphIndex(int paragraphIndex) { this.paragraphIndex = paragraphIndex; }

    public String getFullText() { return fullText; }
    public void setFullText(String fullText) { this.fullText = fullText; }

    public String getParagraphType() { return paragraphType; }
    public void setParagraphType(String paragraphType) { this.paragraphType = paragraphType; }

    public List<Sentence> getSentences() { return sentences; }
    public void setSentences(List<Sentence> sentences) { this.sentences = sentences; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public String getImageAltText() { return imageAltText; }
    public void setImageAltText(String imageAltText) { this.imageAltText = imageAltText; }
}
