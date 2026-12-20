package com.swadaya.player.security;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class PinManagerTest {

    @Test
    public void pinValidationHashingAndVerification() {
        assertTrue(PinManager.isValidPinFormat("0482"));
        assertFalse(PinManager.isValidPinFormat("123"));
        assertFalse(PinManager.isValidPinFormat("12345"));
        assertFalse(PinManager.isValidPinFormat("12a4"));
        assertFalse(PinManager.isValidPinFormat(null));

        String salt1 = PinManager.generateSaltHex();
        String salt2 = PinManager.generateSaltHex();
        assertEquals(32, salt1.length());
        assertNotEquals(salt1, salt2);

        String hash1 = PinManager.hashPin("2580", salt1);
        String hash2 = PinManager.hashPin("2580", salt2);
        assertEquals(64, hash1.length());
        assertFalse(hash1.contains("2580"));
        assertNotEquals(hash1, hash2);

        assertTrue(PinManager.verifyPin("2580", hash1, salt1));
        assertFalse(PinManager.verifyPin("2581", hash1, salt1));
        assertFalse(PinManager.verifyPin("2580", hash1, salt2));
        assertFalse(PinManager.verifyPin("abcd", hash1, salt1));
    }

    @Test
    public void adultKeywordsDetectedAccurately() {
        assertTrue(PinManager.isAdultContent("Kategori Dewasa", "Saluran Malam"));
        assertTrue(PinManager.isAdultContent("Film", "Bioskop 18+ VIP"));
        assertTrue(PinManager.isAdultContent("Adult Channels", "Movie 1"));
        assertTrue(PinManager.isAdultContent("Hiburan", "XXX Cinema"));

        assertFalse(PinManager.isAdultContent("Berita Nasional", "Warta Pagi HD"));
        assertFalse(PinManager.isAdultContent("Anak & Keluarga", "Kartun Ceria"));
    }
}
