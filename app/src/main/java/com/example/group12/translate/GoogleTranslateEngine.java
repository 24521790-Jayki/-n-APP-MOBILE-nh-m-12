package com.example.group12.translate;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

// Engine dich cuoi: Google Translate (online, khong can API key)
public class GoogleTranslateEngine implements TranslatorEngine {

    @Override
    public String name() {
        return "Google Translate";
    }

    @Override
    public String translate(String text, String from, String to, String apiKey) throws Exception {
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                + enc(from) + "&tl=" + enc(to) + "&dt=t&q=" + enc(text);

        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        int code = conn.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);

        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }

        // Response dang [[["ban dich","nguyen ban",...], ...], ...]
        JSONArray root = new JSONArray(sb.toString());
        JSONArray first = root.getJSONArray(0);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < first.length(); i++) {
            JSONArray seg = first.getJSONArray(i);
            out.append(seg.getString(0));
        }
        return out.toString().trim();
    }

    private String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }
}