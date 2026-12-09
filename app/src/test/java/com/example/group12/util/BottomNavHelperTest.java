package com.example.group12.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BottomNavHelperTest {

    @Test
    public void computeSlideDirectionForIndices_returnsRightDirection() {
        // Home (0) -> Library (1) or Profile (2): move toward right (+1)
        assertEquals(1, BottomNavHelper.computeSlideDirectionForIndices(0, 1));
        assertEquals(1, BottomNavHelper.computeSlideDirectionForIndices(0, 2));
        assertEquals(1, BottomNavHelper.computeSlideDirectionForIndices(1, 2));

        // Profile (2) -> Library (1) or Home (0): move toward left (-1)
        assertEquals(-1, BottomNavHelper.computeSlideDirectionForIndices(2, 1));
        assertEquals(-1, BottomNavHelper.computeSlideDirectionForIndices(2, 0));
        assertEquals(-1, BottomNavHelper.computeSlideDirectionForIndices(1, 0));

        // Same or invalid indices: no slide (0)
        assertEquals(0, BottomNavHelper.computeSlideDirectionForIndices(0, 0));
        assertEquals(0, BottomNavHelper.computeSlideDirectionForIndices(1, 1));
        assertEquals(0, BottomNavHelper.computeSlideDirectionForIndices(-1, 1));
        assertEquals(0, BottomNavHelper.computeSlideDirectionForIndices(0, -1));
    }
}
