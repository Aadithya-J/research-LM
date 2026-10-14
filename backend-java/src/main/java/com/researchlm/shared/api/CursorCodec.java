package com.researchlm.shared.api;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.UUID;

public final class CursorCodec {

    private CursorCodec() {}

    public static String encode(OffsetDateTime updatedAt) {
        if (updatedAt == null) return null;
        String payload = String.valueOf(updatedAt.toInstant().toEpochMilli());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    public static String encode(OffsetDateTime updatedAt, UUID id) {
        if (updatedAt == null || id == null) return null;
        // Preserve the database timestamp's full precision; milliseconds can
        // skip rows that share a timestamp bucket.
        String payload = updatedAt.toInstant() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    public record Cursor(OffsetDateTime updatedAt, UUID id) {}

    public static Cursor decode(String cursor) {
        if (cursor == null || cursor.isBlank()) return null;
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(cursor);
            String[] parts = new String(decoded, StandardCharsets.UTF_8).split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new Cursor(
                    OffsetDateTime.ofInstant(java.time.Instant.parse(parts[0]), java.time.ZoneOffset.UTC),
                    UUID.fromString(parts[1])
            );
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Invalid cursor", ex);
        }
    }

    public static OffsetDateTime decodeToOffsetDateTime(String cursor) {
        if (cursor == null || cursor.isBlank()) return null;
        byte[] decoded = Base64.getUrlDecoder().decode(cursor);
        long millis = Long.parseLong(new String(decoded, StandardCharsets.UTF_8));
        return OffsetDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), java.time.ZoneOffset.UTC);
    }
}
