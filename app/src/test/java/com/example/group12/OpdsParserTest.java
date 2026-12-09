package com.example.group12;

import com.example.group12.opds.OpdsFeed;
import com.example.group12.opds.OpdsParser;

import org.junit.Test;

import static org.junit.Assert.*;

public class OpdsParserTest {

    @Test
    public void parseOpds1Atom_resolvesRelativeLinksAndEntries() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<feed xmlns=\"http://www.w3.org/2005/Atom\">" +
                "  <title>Standard Ebooks Catalog</title>" +
                "  <link rel=\"next\" href=\"/feeds/opds/all?page=2\" type=\"application/atom+xml\"/>" +
                "  <entry>" +
                "    <id>urn:uuid:1</id>" +
                "    <title>New Releases</title>" +
                "    <summary>Browse newest public domain books.</summary>" +
                "    <link rel=\"subsection\" href=\"/feeds/opds/new-releases\" type=\"application/atom+xml;profile=opds-catalog;kind=acquisition\"/>" +
                "  </entry>" +
                "  <entry>" +
                "    <id>urn:uuid:2</id>" +
                "    <title>Pride and Prejudice</title>" +
                "    <author><name>Jane Austen</name></author>" +
                "    <summary>&lt;p&gt;A classic novel of manners.&lt;/p&gt;</summary>" +
                "    <link rel=\"http://opds-spec.org/image\" href=\"/images/pride-cover.jpg\" type=\"image/jpeg\"/>" +
                "    <link rel=\"http://opds-spec.org/acquisition/open-access\" href=\"/ebooks/pride.epub\" type=\"application/epub+zip\"/>" +
                "  </entry>" +
                "</feed>";

        OpdsFeed feed = OpdsParser.parse(xml, "https://standardebooks.org/feeds/opds");

        assertEquals("Standard Ebooks Catalog", feed.title);
        assertEquals("https://standardebooks.org/feeds/opds/all?page=2", feed.nextPageUrl);
        assertEquals(2, feed.entries.size());

        OpdsFeed.OpdsEntry nav = feed.entries.get(0);
        assertTrue(nav.isNavigation());
        assertFalse(nav.isBook());
        assertEquals("https://standardebooks.org/feeds/opds/new-releases", nav.navigationUrl);

        OpdsFeed.OpdsEntry book = feed.entries.get(1);
        assertTrue(book.isBook());
        assertEquals("Pride and Prejudice", book.title);
        assertEquals("Jane Austen", book.author);
        assertEquals("A classic novel of manners.", book.summary);
        assertEquals("https://standardebooks.org/images/pride-cover.jpg", book.coverUrl);
        assertEquals("https://standardebooks.org/ebooks/pride.epub", book.epubDownloadUrl);
    }

    @Test
    public void parseOpds2Json_parsesPublicationsNavigationAndNextPage() {
        String json = "{" +
                "  \"metadata\": { \"title\": \"OPDS 2.0 Feed\" }," +
                "  \"links\": [ { \"rel\": \"next\", \"href\": \"page2.json\" } ]," +
                "  \"navigation\": [ { \"title\": \"Fiction\", \"href\": \"fiction.json\", \"type\": \"application/opds+json\" } ]," +
                "  \"publications\": [" +
                "    {" +
                "      \"metadata\": {" +
                "        \"identifier\": \"isbn:123\"," +
                "        \"title\": \"Frankenstein\"," +
                "        \"author\": [ { \"name\": \"Mary Shelley\" } ]," +
                "        \"description\": \"The Modern Prometheus\"" +
                "      }," +
                "      \"images\": [ { \"href\": \"covers/frankenstein.png\" } ]," +
                "      \"links\": [ { \"rel\": \"http://opds-spec.org/acquisition\", \"href\": \"books/frankenstein.epub\", \"type\": \"application/epub+zip\" } ]" +
                "    }" +
                "  ]" +
                "}";

        OpdsFeed feed = OpdsParser.parse(json, "https://example.org/opds/root.json");

        assertEquals("OPDS 2.0 Feed", feed.title);
        assertEquals("https://example.org/opds/page2.json", feed.nextPageUrl);
        assertEquals(2, feed.entries.size());

        OpdsFeed.OpdsEntry nav = feed.entries.get(0);
        assertTrue(nav.isNavigation());
        assertEquals("Fiction", nav.title);
        assertEquals("https://example.org/opds/fiction.json", nav.navigationUrl);

        OpdsFeed.OpdsEntry book = feed.entries.get(1);
        assertTrue(book.isBook());
        assertEquals("Frankenstein", book.title);
        assertEquals("Mary Shelley", book.author);
        assertEquals("https://example.org/opds/covers/frankenstein.png", book.coverUrl);
        assertEquals("https://example.org/opds/books/frankenstein.epub", book.epubDownloadUrl);
    }

    @Test
    public void parseOpds1Atom_skipsBuyLinkAndHandlesEpubQueryParams() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<feed xmlns=\"http://www.w3.org/2005/Atom\">" +
                "  <title>Test Feed</title>" +
                "  <entry>" +
                "    <id>urn:uuid:3</id>" +
                "    <title>Paid Then Free Book</title>" +
                "    <link rel=\"http://opds-spec.org/acquisition/buy\" href=\"/buy/book.epub?token=abc\" type=\"application/epub+zip\"/>" +
                "    <link rel=\"http://opds-spec.org/acquisition/open-access\" href=\"/free/book.epub?download=1#top\" type=\"application/octet-stream\"/>" +
                "  </entry>" +
                "</feed>";

        OpdsFeed feed = OpdsParser.parse(xml, "https://books.example.org/opds/");
        assertEquals(1, feed.entries.size());
        OpdsFeed.OpdsEntry book = feed.entries.get(0);
        assertTrue(book.isBook());
        assertEquals("https://books.example.org/free/book.epub?download=1#top", book.epubDownloadUrl);
    }

    @Test
    public void parseOpds2Json_stripsHtmlDescriptionFallsBackToLinkCoverAndDefaultNavTitle() {
        String json = "{" +
                "  \"metadata\": { \"title\": \"Grouped Catalog\" }," +
                "  \"groups\": [" +
                "    {" +
                "      \"navigation\": [ { \"href\": \"/opds/sub\" } ]," +
                "      \"publications\": [" +
                "        {" +
                "          \"metadata\": {" +
                "            \"title\": \"Journey to the Center\"," +
                "            \"description\": \"<p>Classic <b>adventure</b> novel.</p>\"" +
                "          }," +
                "          \"links\": [" +
                "            { \"rel\": \"http://opds-spec.org/image\", \"href\": \"/assets/cover.jpg\", \"type\": \"image/jpeg\" }," +
                "            { \"rel\": \"http://opds-spec.org/acquisition/open-access\", \"href\": \"/assets/book.epub?v=2\", \"type\": \"application/epub+zip\" }" +
                "          ]" +
                "        }" +
                "      ]" +
                "    }" +
                "  ]" +
                "}";

        OpdsFeed feed = OpdsParser.parse(json, "https://test.opds.io/2.0/home.json");
        assertEquals(2, feed.entries.size());

        OpdsFeed.OpdsEntry pub = feed.entries.get(0);
        assertTrue(pub.isBook());
        assertEquals("Classic adventure novel.", pub.summary);
        assertEquals("https://test.opds.io/assets/cover.jpg", pub.coverUrl);
        assertEquals("https://test.opds.io/assets/book.epub?v=2", pub.epubDownloadUrl);

        OpdsFeed.OpdsEntry nav = feed.entries.get(1);
        assertTrue(nav.isNavigation());
        assertEquals("Danh mục", nav.title);
        assertEquals("https://test.opds.io/opds/sub", nav.navigationUrl);
    }
}
