package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookCabinRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

final class RequestFingerprint {

    private RequestFingerprint() {
    }

    static String of(Long cabinId, BookCabinRequest r) {
        String canonical = String.join("|",
                String.valueOf(cabinId),
                r.checkIn().toString(),
                r.checkOut().toString(),
                String.valueOf(r.guests()),
                r.guestName(),
                r.phone());
        return HexFormat.of().formatHex(sha256(canonical.getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every JVM must support SHA-256", e);
        }
    }
}
