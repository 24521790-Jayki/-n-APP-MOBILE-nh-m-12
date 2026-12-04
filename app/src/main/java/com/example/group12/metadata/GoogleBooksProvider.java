package com.example.group12.metadata;

import android.util.Log;

import com.example.group12.parser.EpubMetadata;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Metadata provider adapter for Google Books REST API.
 */
public class GoogleBooksProvider implements BookMetadataProvider {

    private static final String TAG = "GoogleBooksProvider";

    @Override
    public String getProviderName() {
        return "Google Books";
    }

    @Override
    public List<BookMetadataCandidate> search(EpubMetadata queryMetadata) {
        List<BookMetadataCandidate> candidates = new ArrayList<>();
        if (queryMetadata == null) return candidates;

        try {
            String title = queryMetadata.getTitle();
            String author = queryMetadata.getAuthor();
            if (title == null || title.isEmpty() || title.equalsIgnoreCase("Chưa có tiêu đề")) {
                return candidates;
            }

            StringBuilder query = new StringBuilder("intitle:").append(title);
            if (author != null && !author.isEmpty() && !author.equalsIgnoreCase("Tác giả chưa xác định")) {
                query.append(" inauthor:").append(author);
            }

            String urlStr = "https://www.googleapis.com/books/v1/volumes?q=" + URLEncoder.encode(query.toString(), "UTF-8") + "&maxResults=5";
            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);

            if (conn.getResponseCode() == 200) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();

                JSONObject json = new JSONObject(response.toString());
                if (json.has("items")) {
                    JSONArray items = json.getJSONArray("items");
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        JSONObject volumeInfo = item.optJSONObject("volumeInfo");
                        if (volumeInfo == null) continue;

                        BookMetadataCandidate candidate = new BookMetadataCandidate(getProviderName());
                        candidate.setTitle(volumeInfo.optString("title", ""));

                        if (volumeInfo.has("authors")) {
                            JSONArray authors = volumeInfo.getJSONArray("authors");
                            List<String> authorList = new ArrayList<>();
                            for (int a = 0; a < authors.length(); a++) {
                                authorList.add(authors.getString(a));
                            }
                            candidate.setAuthor(String.join(", ", authorList));
                        }

                        candidate.setPublisher(volumeInfo.optString("publisher", ""));
                        candidate.setPublicationYear(volumeInfo.optString("publishedDate", ""));
                        candidate.setDescription(volumeInfo.optString("description", ""));
                        candidate.setLanguage(volumeInfo.optString("language", ""));

                        if (volumeInfo.has("imageLinks")) {
                            JSONObject imageLinks = volumeInfo.getJSONObject("imageLinks");
                            String thumbnail = imageLinks.optString("thumbnail", imageLinks.optString("smallThumbnail", ""));
                            candidate.setCoverImageUrl(thumbnail.replace("http://", "https://"));
                        }

                        candidates.add(candidate);
                    }
                }
            }
            conn.disconnect();
        } catch (Exception e) {
            Log.w(TAG, "Google Books API search failed: " + e.getMessage());
        }

        return candidates;
    }
}
