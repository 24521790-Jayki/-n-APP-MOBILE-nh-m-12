package com.example.group12.api;

import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;

public interface BooksApi {

    // READ: Lay danh sach sach
    @GET("books")
    Call<BooksResponse> getBooks(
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

    // UPLOAD EPUB: Tai len hoac thay the file EPUB cua sach (Admin)
    @Multipart
    @POST("books/{id}/epub")
    Call<CreateBookResponse> uploadBookEpub(
            @Header("Authorization") String token,
            @Path("id") int bookId,
            @Part MultipartBody.Part epub
    );

    @DELETE("books/{id}")
    Call<Void> deleteBook(
            @Header("Authorization") String token,
            @Path("id") int bookId
    );

    // Stream download file epub tu server
    @retrofit2.http.Streaming
    @GET("books/{id}/download")
    Call<okhttp3.ResponseBody> downloadEpubFile(
            @Path("id") int bookId
    );
}
