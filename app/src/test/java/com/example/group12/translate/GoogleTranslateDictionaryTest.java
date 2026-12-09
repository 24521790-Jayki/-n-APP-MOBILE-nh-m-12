package com.example.group12.translate;

import org.junit.Test;

import static org.junit.Assert.*;

public class GoogleTranslateDictionaryTest {

    @Test
    public void parseGoogleDictionaryJson_extractsTranslationDetectedLangDictAndDefinitions() throws Exception {
        String sampleJson = "[" +
                "[[\"hơi thở\",\"breath\",null,null,10],[null,null,null,\"breθ\"]], " +
                "[" +
                "  [\"noun\",[\"hơi thở\",\"nhịp thở\",\"sức sống\"],null,\"noun\"]," +
                "  [\"verb\",[\"thở\"],null,\"verb\"]" +
                "]," +
                "\"en\"," +
                "null,null,null,1.0,[]," +
                "[[\"en\"],null,[1.0],[\"en\"]]," +
                "null,null,null," +
                "[" +
                "  [\"noun\",[[\"the air taken into or expelled from the lungs.\",\"m_en_gbus0120540.006\",\"I was gasping for breath\"]]]" +
                "]" +
                "]";

        AiAnalysis analysis = GoogleTranslateEngine.parseGoogleDictionaryJson(sampleJson, "breath");

        assertEquals("Google Translate", analysis.engine);
        assertEquals("hơi thở", analysis.translation);
        assertEquals("en", analysis.detectedSourceLang);
        assertEquals(2, analysis.dictionary.size());

        DictionaryEntry noun = analysis.dictionary.get(0);
        assertEquals("breath", noun.word);
        assertEquals("noun", noun.type);
        assertEquals("hơi thở, nhịp thở, sức sống", noun.meaning);
        assertEquals("breθ", noun.phonetic);

        DictionaryEntry verb = analysis.dictionary.get(1);
        assertEquals("verb", verb.type);
        assertEquals("thở", verb.meaning);

        assertTrue(analysis.explanation.contains("(noun) the air taken into or expelled from the lungs."));
    }

    @Test
    public void enrichFromFreeDictionaryJson_addsIpaAndDetailedMeanings() throws Exception {
        String gtJson = "[[[\"hơi thở\",\"breath\",null,null,10]],[[\"noun\",[\"hơi thở\"]]],\"en\"]";
        AiAnalysis analysis = GoogleTranslateEngine.parseGoogleDictionaryJson(gtJson, "breath");

        String freeDictJson = "[{" +
                "  \"word\": \"breath\"," +
                "  \"phonetic\": \"/bɹɛθ/\"," +
                "  \"meanings\": [" +
                "    {" +
                "      \"partOfSpeech\": \"noun\"," +
                "      \"definitions\": [" +
                "        {\"definition\": \"Air expelled from the lungs.\", \"example\": \"Take a deep breath.\"}" +
                "      ]" +
                "    }" +
                "  ]" +
                "}]";

        GoogleTranslateEngine.enrichFromFreeDictionaryJson(analysis, freeDictJson);

        assertEquals(1, analysis.dictionary.size());
        assertEquals("/bɹɛθ/", analysis.dictionary.get(0).phonetic);
        assertTrue(analysis.explanation.contains("(noun) Air expelled from the lungs."));
        assertTrue(analysis.explanation.contains("Take a deep breath."));
    }

    @Test
    public void isSingleEnglishLookupWord_validatesSingleWordOnly() {
        assertTrue(GoogleTranslateEngine.isSingleEnglishLookupWord("breath"));
        assertTrue(GoogleTranslateEngine.isSingleEnglishLookupWord("well-being"));
        assertTrue(GoogleTranslateEngine.isSingleEnglishLookupWord("don't"));
        assertFalse(GoogleTranslateEngine.isSingleEnglishLookupWord("an open door"));
        assertFalse(GoogleTranslateEngine.isSingleEnglishLookupWord(""));
        assertFalse(GoogleTranslateEngine.isSingleEnglishLookupWord(null));
    }
}
