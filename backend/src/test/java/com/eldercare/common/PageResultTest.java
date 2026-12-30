package com.eldercare.common;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PageResultTest {
    @Test
    void handlesPartialEmptyAndOverflowPages() {
        var rows = List.of(1, 2, 3);
        assertEquals(List.of(1, 2), PageResult.slice(rows, 1, 2));
        assertEquals(List.of(3), PageResult.slice(rows, 2, 2));
        assertTrue(PageResult.slice(rows, 3, 2).isEmpty());
        assertTrue(PageResult.slice(rows, Integer.MAX_VALUE, 100).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> PageResult.slice(rows, 0, 2));
    }
}
