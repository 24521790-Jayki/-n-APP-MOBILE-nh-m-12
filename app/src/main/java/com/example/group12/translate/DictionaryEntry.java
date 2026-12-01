package com.example.group12.translate;

// Mot muc tu vung do AI trich xuat
public class DictionaryEntry {
    public String word = "";
    public String phonetic = "";
    public String type = "";
    public String meaning = "";

    public DictionaryEntry() {}

    public DictionaryEntry(String word, String phonetic, String type, String meaning) {
        this.word = word;
        this.phonetic = phonetic;
        this.type = type;
        this.meaning = meaning;
    }
}