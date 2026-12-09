package com.example.group12.opds;

import android.content.Context;

import androidx.annotation.Nullable;

import com.example.group12.R;
import com.example.group12.util.LanguageManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Clean-room pure-Java parser for OPDS 1.x (Atom XML via Jsoup) and OPDS 2.0 (JSON via Gson).
 */
public final class OpdsParser {

    private OpdsParser() {
    }

    public static OpdsFeed parse(String payload, String baseUrl) {
        return parse(null, payload, baseUrl);
    }

    public static OpdsFeed parse(@Nullable Context context, String payload, String baseUrl) {
        if (payload == null) {
            OpdsFeed empty = new OpdsFeed();
            empty.baseUrl = baseUrl;
            return empty;
        }
        String trimmed = payload.trim();
        if (trimmed.startsWith("{")) {
            return parseOpds2Json(context, trimmed, baseUrl);
        }
        return parseOpds1Atom(context, trimmed, baseUrl);
    }

    public static OpdsFeed parseOpds1Atom(@Nullable Context context, String xml, String baseUrl) {
        Context loc = context != null ? LanguageManager.getLocalizedContext(context) : null;
        OpdsFeed feed = new OpdsFeed();
        feed.baseUrl = baseUrl;

        Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
        Element feedEl = doc.selectFirst("feed");
        if (feedEl == null) {
            feedEl = doc;
        }

        Element titleEl = firstDirectChild(feedEl, "title");
        if (titleEl != null) {
            feed.title = cleanText(titleEl.text());
        }

        for (Element link : directChildren(feedEl, "link")) {
            String rel = link.attr("rel").toLowerCase(Locale.ROOT);
            String href = resolveUrl(baseUrl, link.attr("href"));
            if (href == null || href.isEmpty()) continue;

            if ("next".equals(rel)) {
                feed.nextPageUrl = href;
            } else if ("search".equals(rel)) {
                feed.searchUrl = href;
            }
        }

        Elements entries = feedEl.select("entry");
        for (Element entryEl : entries) {
            OpdsFeed.OpdsEntry entry = new OpdsFeed.OpdsEntry();
            Element idEl = firstDirectChild(entryEl, "id");
            if (idEl != null) entry.id = idEl.text().trim();

            Element eTitle = firstDirectChild(entryEl, "title");
            entry.title = eTitle != null ? cleanText(eTitle.text())
                    : (loc != null ? loc.getString(R.string.opds_untitled) : "Không có tiêu đề");

            List<String> authors = new ArrayList<>();
            for (Element authorEl : entryEl.select("author > name")) {
                String name = cleanText(authorEl.text());
                if (!name.isEmpty()) authors.add(name);
            }
            if (!authors.isEmpty()) {
                entry.author = String.join(", ", authors);
            }

            Element summaryEl = firstDirectChild(entryEl, "summary");
            if (summaryEl == null) summaryEl = firstDirectChild(entryEl, "content");
            if (summaryEl != null) {
                String raw = summaryEl.text();
                // Strip any embedded HTML tags inside summary/content
                entry.summary = cleanText(Jsoup.parse(raw).text());
            }

            String thumbnailFallback = null;
            for (Element link : entryEl.select("link")) {
                String href = resolveUrl(baseUrl, link.attr("href"));
                if (href == null || href.isEmpty()) continue;
                String rel = link.attr("rel").toLowerCase(Locale.ROOT);
                String type = link.attr("type").toLowerCase(Locale.ROOT);
                String lTitle = link.attr("title");

                entry.links.add(new OpdsFeed.OpdsLink(href, rel, type, lTitle));

                // Cover / thumbnail
                if (rel.contains("opds-spec.org/image/thumbnail") || rel.contains("thumbnail")) {
                    if (thumbnailFallback == null) thumbnailFallback = href;
                } else if (rel.contains("opds-spec.org/image") || type.startsWith("image/")) {
                    if (entry.coverUrl == null) entry.coverUrl = href;
                }

                // EPUB download acquisition link (prefer open-access / non-buy acquisition epub)
                boolean isBuy = rel.contains("acquisition/buy") || rel.endsWith("/buy") || "buy".equals(rel);
                boolean isAcquisition = (rel.contains("acquisition") && !isBuy) || rel.isEmpty();
                String cleanPath = stripQueryAndFragment(href).toLowerCase(Locale.ROOT);
                if (!isBuy && OpdsFeed.isEpubType(type) && (isAcquisition || entry.epubDownloadUrl == null)) {
                    if (entry.epubDownloadUrl == null || rel.contains("open-access")) {
                        entry.epubDownloadUrl = href;
                    }
                } else if (!isBuy && cleanPath.endsWith(".epub")) {
                    if (entry.epubDownloadUrl == null || rel.contains("open-access")) {
                        entry.epubDownloadUrl = href;
                    }
                }

                // Navigation / subsection feed link
                if (OpdsFeed.isFeedType(type)
                        || rel.contains("subsection")
                        || rel.contains("opds-spec.org/sort")
                        || rel.contains("opds-spec.org/featured")
                        || rel.contains("opds-spec.org/crawlable")) {
                    if (entry.navigationUrl == null) {
                        entry.navigationUrl = href;
                    }
                }
            }

            if (entry.coverUrl == null) {
                entry.coverUrl = thumbnailFallback;
            }

            if (entry.isBook() || entry.isNavigation()) {
                feed.entries.add(entry);
            }
        }

        return feed;
    }

    public static OpdsFeed parseOpds2Json(@Nullable Context context, String json, String baseUrl) {
        Context loc = context != null ? LanguageManager.getLocalizedContext(context) : null;
        OpdsFeed feed = new OpdsFeed();
        feed.baseUrl = baseUrl;

        JsonElement rootEl = JsonParser.parseString(json);
        if (!rootEl.isJsonObject()) return feed;
        JsonObject root = rootEl.getAsJsonObject();

        if (root.has("metadata") && root.get("metadata").isJsonObject()) {
            JsonObject meta = root.getAsJsonObject("metadata");
            feed.title = getJsonString(meta, "title");
        }

        // Feed-level links (next, search)
        if (root.has("links") && root.get("links").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("links")) {
                if (!el.isJsonObject()) continue;
                JsonObject link = el.getAsJsonObject();
                String rel = getRelString(link);
                String href = resolveUrl(baseUrl, getJsonString(link, "href"));
                if (href == null || href.isEmpty()) continue;
                if ("next".equals(rel)) {
                    feed.nextPageUrl = href;
                } else if ("search".equals(rel)) {
                    feed.searchUrl = href;
                }
            }
        }

        // Navigation items (sub-catalogs)
        if (root.has("navigation") && root.get("navigation").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("navigation")) {
                if (!el.isJsonObject()) continue;
                JsonObject nav = el.getAsJsonObject();
                String href = resolveUrl(baseUrl, getJsonString(nav, "href"));
                if (href == null || href.isEmpty()) continue;
                OpdsFeed.OpdsEntry entry = new OpdsFeed.OpdsEntry();
                entry.title = getJsonString(nav, "title");
                if (entry.title == null || entry.title.isEmpty()) {
                    entry.title = loc != null ? loc.getString(R.string.opds_category_default) : "Danh mục";
                }
                entry.navigationUrl = href;
                feed.entries.add(entry);
            }
        }

        // Publications (books)
        if (root.has("publications") && root.get("publications").isJsonArray()) {
            parseOpds2Publications(root.getAsJsonArray("publications"), baseUrl, feed.entries, loc);
        }

        // Groups (OPDS 2.0 grouped collections)
        if (root.has("groups") && root.get("groups").isJsonArray()) {
            for (JsonElement gEl : root.getAsJsonArray("groups")) {
                if (!gEl.isJsonObject()) continue;
                JsonObject group = gEl.getAsJsonObject();
                if (group.has("publications") && group.get("publications").isJsonArray()) {
                    parseOpds2Publications(group.getAsJsonArray("publications"), baseUrl, feed.entries, loc);
                }
                if (group.has("navigation") && group.get("navigation").isJsonArray()) {
                    for (JsonElement nEl : group.getAsJsonArray("navigation")) {
                        if (!nEl.isJsonObject()) continue;
                        JsonObject nav = nEl.getAsJsonObject();
                        String href = resolveUrl(baseUrl, getJsonString(nav, "href"));
                        if (href == null || href.isEmpty()) continue;
                        OpdsFeed.OpdsEntry entry = new OpdsFeed.OpdsEntry();
                        entry.title = getJsonString(nav, "title");
                        if (entry.title == null || entry.title.isEmpty()) {
                            entry.title = loc != null ? loc.getString(R.string.opds_category_default) : "Danh mục";
                        }
                        entry.navigationUrl = href;
                        feed.entries.add(entry);
                    }
                }
            }
        }

        return feed;
    }

    private static void parseOpds2Publications(JsonArray publications, String baseUrl, List<OpdsFeed.OpdsEntry> out, @Nullable Context loc) {
        for (JsonElement pEl : publications) {
            if (!pEl.isJsonObject()) continue;
            JsonObject pub = pEl.getAsJsonObject();
            OpdsFeed.OpdsEntry entry = new OpdsFeed.OpdsEntry();

            if (pub.has("metadata") && pub.get("metadata").isJsonObject()) {
                JsonObject meta = pub.getAsJsonObject("metadata");
                entry.id = getJsonString(meta, "identifier");
                entry.title = getJsonString(meta, "title");
                String rawDesc = getJsonString(meta, "description");
                if (rawDesc != null && !rawDesc.isEmpty()) {
                    entry.summary = cleanText(Jsoup.parse(rawDesc).text());
                }
                entry.author = extractOpds2Author(meta);
            }
            if (entry.title == null || entry.title.isEmpty()) {
                entry.title = loc != null ? loc.getString(R.string.opds_untitled) : "Không có tiêu đề";
            }

            if (pub.has("images") && pub.get("images").isJsonArray()) {
                for (JsonElement imgEl : pub.getAsJsonArray("images")) {
                    if (!imgEl.isJsonObject()) continue;
                    String href = resolveUrl(baseUrl, getJsonString(imgEl.getAsJsonObject(), "href"));
                    if (href != null && !href.isEmpty()) {
                        entry.coverUrl = href;
                        break;
                    }
                }
            }

            if (pub.has("links") && pub.get("links").isJsonArray()) {
                for (JsonElement lEl : pub.getAsJsonArray("links")) {
                    if (!lEl.isJsonObject()) continue;
                    JsonObject link = lEl.getAsJsonObject();
                    String href = resolveUrl(baseUrl, getJsonString(link, "href"));
                    if (href == null || href.isEmpty()) continue;
                    String type = getJsonString(link, "type");
                    String rel = getRelString(link);
                    entry.links.add(new OpdsFeed.OpdsLink(href, rel, type, getJsonString(link, "title")));

                    boolean isBuy = rel.contains("acquisition/buy") || rel.endsWith("/buy") || "buy".equals(rel);
                    String cleanPath = stripQueryAndFragment(href).toLowerCase(Locale.ROOT);
                    if (!isBuy && (OpdsFeed.isEpubType(type) || cleanPath.endsWith(".epub"))) {
                        if (entry.epubDownloadUrl == null || rel.contains("open-access")) {
                            entry.epubDownloadUrl = href;
                        }
                    } else if (entry.coverUrl == null
                            && ((type != null && type.toLowerCase(Locale.ROOT).startsWith("image/"))
                            || rel.contains("image")
                            || rel.contains("cover"))) {
                        entry.coverUrl = href;
                    }
                }
            }

            if (entry.isBook()) {
                out.add(entry);
            }
        }
    }

    private static String extractOpds2Author(JsonObject meta) {
        if (!meta.has("author")) return null;
        JsonElement authorEl = meta.get("author");
        if (authorEl.isJsonPrimitive()) {
            return authorEl.getAsString();
        }
        if (authorEl.isJsonObject()) {
            return getJsonString(authorEl.getAsJsonObject(), "name");
        }
        if (authorEl.isJsonArray()) {
            List<String> names = new ArrayList<>();
            for (JsonElement el : authorEl.getAsJsonArray()) {
                if (el.isJsonPrimitive()) {
                    names.add(el.getAsString());
                } else if (el.isJsonObject()) {
                    String n = getJsonString(el.getAsJsonObject(), "name");
                    if (n != null && !n.isEmpty()) names.add(n);
                }
            }
            return names.isEmpty() ? null : String.join(", ", names);
        }
        return null;
    }

    public static String resolveUrl(String baseUrl, String href) {
        if (href == null) return null;
        String trimmed = href.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            return trimmed;
        }
        try {
            return URI.create(baseUrl.trim()).resolve(trimmed).toString();
        } catch (Exception e) {
            return trimmed;
        }
    }

    private static Element firstDirectChild(Element parent, String tagName) {
        for (Element child : parent.children()) {
            if (child.tagName().equalsIgnoreCase(tagName)
                    || child.tagName().toLowerCase(Locale.ROOT).endsWith(":" + tagName.toLowerCase(Locale.ROOT))) {
                return child;
            }
        }
        return null;
    }

    private static List<Element> directChildren(Element parent, String tagName) {
        List<Element> list = new ArrayList<>();
        for (Element child : parent.children()) {
            if (child.tagName().equalsIgnoreCase(tagName)
                    || child.tagName().toLowerCase(Locale.ROOT).endsWith(":" + tagName.toLowerCase(Locale.ROOT))) {
                list.add(child);
            }
        }
        return list;
    }

    private static String getJsonString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return null;
        JsonElement el = obj.get(key);
        if (el.isJsonPrimitive()) return el.getAsString().trim();
        return null;
    }

    private static String getRelString(JsonObject obj) {
        if (obj == null || !obj.has("rel") || obj.get("rel").isJsonNull()) return "";
        JsonElement el = obj.get("rel");
        if (el.isJsonPrimitive()) return el.getAsString().toLowerCase(Locale.ROOT);
        if (el.isJsonArray() && el.getAsJsonArray().size() > 0) {
            return el.getAsJsonArray().get(0).getAsString().toLowerCase(Locale.ROOT);
        }
        return "";
    }

    private static String stripQueryAndFragment(String url) {
        if (url == null) return "";
        int q = url.indexOf('?');
        int h = url.indexOf('#');
        int cut = -1;
        if (q >= 0 && h >= 0) cut = Math.min(q, h);
        else if (q >= 0) cut = q;
        else if (h >= 0) cut = h;
        return cut >= 0 ? url.substring(0, cut) : url;
    }

    private static String cleanText(String text) {
        if (text == null) return "";
        return text.replaceAll("\\s+", " ").trim();
    }
}
