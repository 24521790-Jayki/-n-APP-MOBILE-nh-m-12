package com.example.group12.api;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.DELETE;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface BooksApi {

    // READ: Lay danh sach sach
    @GET("books")
    Call<BooksResponse> getBooks(
            @Header("Authorization") String token
    );

    // GET: Lay danh sach sach moi nhat
    @GET("books/recent")
    Call<BooksResponse> getRecentBooks(
            @Header("Authorization") String token
    );

    // CREATE: Them sach moi (Admin)
    @POST("books")
    Call<CreateBookResponse> createBook(
            @Header("Authorization") String token,
            @Body CreateBookRequest request
    );

    // UPDATE: Cap nhat sach (Admin)
    @PUT("books/{id}")
    Call<CreateBookResponse> updateBook(
            @Header("Authorization") String token,
            @Path("id") int bookId,
            @Body CreateBookRequest request
    );

    @DELETE("books/{id}")
    Call<Void> deleteBook(
            @Header("Authorization") String token,
            @Path("id") int bookId
    );

    // SEARCH: Tim kiem sach theo ten hoac tac gia
    @GET("books")
    Call<BooksResponse> searchBooks(
            @Header("Authorization") String token,
            @Query("keyword") String keyword,
            @Query("author") String author
    );

    // GET: Lay danh sach sach duoc doc nhieu nhat
    @GET("books/most-read")
    Call<BooksResponse> getMostReadBooks(
            @Header("Authorization") String token
    );
}
