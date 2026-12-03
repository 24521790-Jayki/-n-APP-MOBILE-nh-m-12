
package com.example.group12.api;

import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.model.ReadingHistoryResponse;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;
import retrofit2.http.Header;
import retrofit2.http.Query;

public interface ApiService {

    // Lấy danh sách chương của sách
    @GET("books/{id}/chapters")
    Call<BookChaptersResponse> getBookChapters(
            @Path("id") int bookId
    );

    // Lấy nội dung chương
    @GET("books/{id}/chapters/{chapterNumber}")
    Call<ChapterContentResponse> getChapterContent(
            @Path("id") int bookId,
            @Path("chapterNumber") int chapterNumber
    );

    // Lấy danh sách lịch sử đọc
    @GET("reading-history")
    Call<ReadingHistoryResponse> getReadingHistory(
            @Header("Authorization") String token
    );

    // Lấy danh sách sách, tìm kiếm và lọc
    @GET("books")
    Call<BooksResponse> getBooks(
            @Header("Authorization") String token,
            @Query("keyword") String keyword,
            @Query("author") String author,
            @Query("categoryId") Integer categoryId
    );
}
