package com.example.group12;

import com.example.group12.util.TtsPronunciationStore;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class TtsPronunciationStoreTest {

    @Test
    public void applyRules_replacesCaseInsensitivelyAndEscapesSpecialChars() {
        List<TtsPronunciationStore.Rule> rules = Arrays.asList(
                new TtsPronunciationStore.Rule("AI", "trí tuệ nhân tạo", true),
                new TtsPronunciationStore.Rule("C++", "C cộng cộng", true),
                new TtsPronunciationStore.Rule("$100", "một trăm đô la", true)
        );

        String input = "Học ai và C++ với giá $100.";
        String output = TtsPronunciationStore.applyRules(input, rules);

        assertEquals("Học trí tuệ nhân tạo và C cộng cộng với giá một trăm đô la.", output);
    }

    @Test
    public void applyRules_handlesNullOrEmptyGracefully() {
        assertEquals("", TtsPronunciationStore.applyRules(null, Collections.emptyList()));
        assertEquals("Hello", TtsPronunciationStore.applyRules("Hello", null));
    }

    @Test
    public void applyRules_wholeWordRespectsUnicodeAndVietnameseBoundaries() {
        List<TtsPronunciationStore.Rule> rules = Collections.singletonList(
                new TtsPronunciationStore.Rule("ai", "trí tuệ nhân tạo", true, true, 0)
        );

        // "ai" doc lap duoc thay the, nhung "bài" hoac "tài" hoac "hoài" thi KHONG
        String input = "Học AI rất hay, không phải bài nào của tài liệu cũng nói về ai.";
        String output = TtsPronunciationStore.applyRules(input, rules);

        assertEquals(
                "Học trí tuệ nhân tạo rất hay, không phải bài nào của tài liệu cũng nói về trí tuệ nhân tạo.",
                output
        );
    }

    @Test
    public void applyRules_bookSpecificAndGlobalOrder() {
        List<TtsPronunciationStore.Rule> rules = Arrays.asList(
                new TtsPronunciationStore.Rule("Main", "Nhân vật chính", true, true, 42),
                new TtsPronunciationStore.Rule("Main", "Chính", true, true, 0)
        );

        String output = TtsPronunciationStore.applyRules("Main bước vào.", rules);
        assertEquals("Nhân vật chính bước vào.", output);
    }
}
