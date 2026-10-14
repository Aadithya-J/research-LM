package com.researchlm.shared.api;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class CursorCodecTest {

    @Test
    void shouldEncodeAndDecodeCursor() {
        OffsetDateTime now = OffsetDateTime.of(2026, 1, 10, 12, 30, 5, 0, ZoneOffset.UTC);

        String cursor = CursorCodec.encode(now);
        OffsetDateTime decoded = CursorCodec.decodeToOffsetDateTime(cursor);

        assertNotNull(cursor);
        assertNotNull(decoded);
        assertEquals(now.toInstant().toEpochMilli(), decoded.toInstant().toEpochMilli());
    }

    @Test
    void shouldReturnNullWhenCursorBlank() {
        assertNull(CursorCodec.decodeToOffsetDateTime(null));
        assertNull(CursorCodec.decodeToOffsetDateTime(""));
        assertNull(CursorCodec.decodeToOffsetDateTime("   "));
    }
}
