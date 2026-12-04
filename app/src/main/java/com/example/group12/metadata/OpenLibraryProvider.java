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
 * Metadata provider adapter for Open Library API.
 */
public class OpenLibraryProvider implements BookMetadataProvider {

    private static final String TAG = "OpenLibraryProvider";

    @Override
    public String getProviderName() {
        return "Open Library";
    }

    @Override
    public List<BookMetadataCandidate> search(EpubMetadata queryMetadata) {
        List<BookMetadataCandidate> candidates = new ArrayList<>();
        if (queryMetadata == null) return candidates;

        try {
            String title = queryMetadata.getTitle();
            if (title == null || title.isEmpty() || title.equalsIgnoreCase("Chưa có tiêu đề")) {
                return candidates;
            }

            String urlStr = "https://openlibrary.org/search.json?title=" + URLEncoder.encode(title, "UTF-8") + "&limit=5";
            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "TramDocReader/1.0");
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
                if (json.has("docs")) {
                    JSONArray docs = json.getJSONArray("docs");
                    for (int i = 0; i < docs.length(); i++) {
                        JSONObject doc = docs.getJSONObject(i);

                        BookMetadataCandidate candidate = new BookMetadataCandidate(getProviderName());
                        candidate.setTitle(doc.optString("title", ""));

                        if (doc.has("author_name")) {
                            JSONArray authors = doc.getJSONArray("author_name");
                            if (authors.length() > 0) {
                                candidate.setAuthor(authors.getString(0));
                            }
                        }

                        if (doc.has("first_publish_year")) {
                            candidate.setPublicationYear(String.valueOf(doc.optInt("first_publish_year")));
                        }

                        if (doc.has("cover_i")) {
                            int coverId = doc.optInt("cover_i");
                            if (coverId > 0) {
                                candidate.setCoverImageUrl("https://covers.openlibrary.org/b/id/" + coverId + "-L.jpg");
                            }
                        }

                        candidates.add(candidate);
                    }
                }
            }
            conn.disconnect();
        } catch (Exception e) {
            Log.w(TAG, "Open Library API search failed: " + e.getMessage());
        }

        return candidates;
    }
}
