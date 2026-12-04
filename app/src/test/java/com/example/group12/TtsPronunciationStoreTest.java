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
}
