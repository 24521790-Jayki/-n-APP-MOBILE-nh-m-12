package com.example.group12.metadata;

import android.util.Log;

import com.example.group12.parser.EpubMetadata;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Metadata provider adapter for AniList GraphQL API (Light Novels / Novels).
 */
public class AniListProvider implements BookMetadataProvider {

    private static final String TAG = "AniListProvider";

    @Override
    public String getProviderName() {
        return "AniList";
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

            String graphqlQuery = "{" +
                    "\"query\": \"query ($search: String) { Page(perPage: 5) { media(search: $search, type: MANGA, format: NOVEL) { title { romaji english native } description coverImage { large } } } }\"," +
                    "\"variables\": {\"search\": \"" + title.replace("\"", "\\\"") + "\"}" +
                    "}";

            URL url = new URL("https://graphql.anilist.co");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);

            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = graphqlQuery.getBytes("UTF-8");
                os.write(input, 0, input.length);
            }

            if (conn.getResponseCode() == 200) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();

                JSONObject json = new JSONObject(response.toString());
                JSONObject data = json.optJSONObject("data");
                if (data != null) {
                    JSONObject page = data.optJSONObject("Page");
                    if (page != null && page.has("media")) {
                        JSONArray mediaList = page.getJSONArray("media");
                        for (int i = 0; i < mediaList.length(); i++) {
                            JSONObject media = mediaList.getJSONObject(i);
                            JSONObject titleObj = media.optJSONObject("title");

                            BookMetadataCandidate candidate = new BookMetadataCandidate(getProviderName());
                            if (titleObj != null) {
                                String displayTitle = titleObj.optString("english", titleObj.optString("romaji", titleObj.optString("native", "")));
                                candidate.setTitle(displayTitle);
                                candidate.setOriginalTitle(titleObj.optString("native", ""));
                            }

                            candidate.setDescription(media.optString("description", "").replaceAll("<[^>]*>", ""));

                            JSONObject coverObj = media.optJSONObject("coverImage");
                            if (coverObj != null) {
                                candidate.setCoverImageUrl(coverObj.optString("large", ""));
                            }

                            candidates.add(candidate);
                        }
                    }
                }
            }
            conn.disconnect();
        } catch (Exception e) {
            Log.w(TAG, "AniList GraphQL search failed: " + e.getMessage());
        }

        return candidates;
    }
}
