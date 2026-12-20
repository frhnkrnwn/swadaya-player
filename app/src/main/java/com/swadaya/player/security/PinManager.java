package com.swadaya.player.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

public final class PinManager {
    private static final Pattern ADULT_WORD_PATTERN = Pattern.compile(
            "(^|[^a-z0-9])(adult|adults|xxx|dewasa)([^a-z0-9]|$)",
            Pattern.CASE_INSENSITIVE);

    private static volatile boolean sessionUnlocked = false;

    private PinManager() {
    }

    public static boolean isValidPinFormat(String pin) {
        if (pin == null || pin.length() != 4) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            char c = pin.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static String generateSaltHex() {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return bytesToHex(salt);
    }

    public static String hashPin(String pin, String saltHex) {
        if (!isValidPinFormat(pin)) {
            throw new IllegalArgumentException("PIN harus terdiri dari 4 angka");
        }
        if (saltHex == null || saltHex.trim().isEmpty()) {
            throw new IllegalArgumentException("Salt tidak boleh kosong");
        }
        byte[] digest = computeDigest(pin, saltHex.trim());
        return bytesToHex(digest);
    }

    public static boolean verifyPin(String candidatePin, String expectedHashHex, String saltHex) {
        if (!isValidPinFormat(candidatePin)
                || expectedHashHex == null
                || expectedHashHex.isEmpty()
                || saltHex == null
                || saltHex.isEmpty()) {
            return false;
        }
        try {
            byte[] actual = computeDigest(candidatePin, saltHex.trim());
            byte[] expected = hexToBytes(expectedHashHex.trim());
            if (expected.length == 0) {
                return false;
            }
            return MessageDigest.isEqual(actual, expected);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isAdultContent(String groupName, String channelName) {
        return matchesAdultKeywords(groupName) || matchesAdultKeywords(channelName);
    }

    public static boolean matchesAdultKeywords(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("18+") || lower.contains("xxx")) {
            return true;
        }
        return ADULT_WORD_PATTERN.matcher(lower).find();
    }

    public static boolean isSessionUnlocked() {
        return sessionUnlocked;
    }

    public static void setSessionUnlocked(boolean unlocked) {
        sessionUnlocked = unlocked;
    }

    public static boolean unlockSessionWithPin(String candidatePin, String storedHashHex, String storedSaltHex) {
        if (verifyPin(candidatePin, storedHashHex, storedSaltHex)) {
            sessionUnlocked = true;
            return true;
        }
        return false;
    }

    private static byte[] computeDigest(String pin, String saltHex) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(hexToBytes(saltHex));
            md.update((byte) ':');
            md.update(pin.getBytes(StandardCharsets.UTF_8));
            return md.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 tidak tersedia", e);
        }
    }

    private static String bytesToHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        final char[] alphabet = "0123456789abcdef".toCharArray();
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hexChars[i * 2] = alphabet[v >>> 4];
            hexChars[i * 2 + 1] = alphabet[v & 0x0F];
        }
        return new String(hexChars);
    }

    private static byte[] hexToBytes(String hex) {
        if (hex == null || (hex.length() % 2) != 0) {
            return new byte[0];
        }
        int len = hex.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                return new byte[0];
            }
            out[i / 2] = (byte) ((hi << 4) + lo);
        }
        return out;
    }
}
