
package com.example.group12.api;

import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.model.ReadingHistoryResponse;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Header;
import retrofit2.http.Query;

public interface ApiService {

    // Lay danh sach chuong cua sach
    @GET("books/{id}/chapters")
    Call<BookChaptersResponse> getBookChapters(
            @Path("id") int bookId
    );

    // Lay noi dung chuong
    @GET("books/{id}/chapters/{chapterNumber}")
    Call<ChapterContentResponse> getChapterContent(
            @Path("id") int bookId,
            @Path("chapterNumber") int chapterNumber
    );

    // Lay danh sach lich su doc
    @GET("reading-history")
    Call<ReadingHistoryResponse> getReadingHistory(
            @Header("Authorization") String token
    );

    // Tao lich su doc moi
    @POST("reading-history")
    Call<Void> createReadingHistory(
            @Header("Authorization") String token,
            @Body ReadingHistoryRequest request
    );

    // Cap nhat lich su doc
    @PUT("reading-history/{id}")
    Call<Void> updateReadingHistory(
            @Header("Authorization") String token,
            @Path("id") int historyId,
            @Body ReadingHistoryRequest request
    );

    // Lay danh sach sach, tim kiem va loc
    @GET("books")
    Call<BooksResponse> getBooks(
            @Header("Authorization") String token,
            @Query("keyword") String keyword,
            @Query("author") String author,
            @Query("categoryId") Integer categoryId
    );
}
