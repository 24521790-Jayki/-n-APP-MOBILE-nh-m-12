package com.example.group12.adapter;

import com.example.group12.api.Book;

import java.util.ArrayList;
import java.util.List;

// Nhom mot bo truyen (series) hoac mot sach don
public class BookGroup {
    public String seriesName;          // null neu la sach don le
    public Book representative;        // bia dai dien (tap dau tien)
    public final List<Book> volumes = new ArrayList<>();
    public boolean isSeries;

    public BookGroup(Book book) {
        this.representative = book;
        this.isSeries = false;
    }

    public BookGroup(String seriesName, Book representative, List<Book> volumes) {
        this.seriesName = seriesName;
        this.representative = representative;
        this.isSeries = true;
        if (volumes != null) this.volumes.addAll(volumes);
    }
}