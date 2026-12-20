package com.swadaya.player.parser;

import com.swadaya.player.model.EpgProgram;
import com.swadaya.player.model.EpgSchedule;
import com.swadaya.player.model.NowNextEpg;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.TimeZone;
import java.util.zip.GZIPOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class XmltvParserTest {

    private static final String SAMPLE_XMLTV = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<!DOCTYPE tv SYSTEM \"xmltv.dtd\">\n"
            + "<tv generator-info-name=\"UnitTest\">\n"
            + "  <channel id=\"tv.satu\">\n"
            + "    <display-name>Saluran Satu Nasional</display-name>\n"
            + "  </channel>\n"
            + "  <programme start=\"20261220190000 +0700\" stop=\"20261220200000 +0700\" channel=\"tv.satu\">\n"
            + "    <title>Warta Malam</title>\n"
            + "    <desc>Ringkasan berita utama petang hari.</desc>\n"
            + "  </programme>\n"
            + "  <programme start=\"20261220200000 +0700\" stop=\"20261220213000 +0700\" channel=\"tv.satu\">\n"
            + "    <title>Layar Dokumenter Nusantara</title>\n"
            + "    <desc>Jelajah kepulauan dan budaya lokal.</desc>\n"
            + "  </programme>\n"
            + "</tv>";

    @Test
    public void parseNowNextAndTimezoneOffsets() {
        EpgSchedule schedule = XmltvParser.parse(SAMPLE_XMLTV);
        assertEquals(1, schedule.getChannelCount());
        assertEquals(2, schedule.getTotalProgramCount());

        // 19:30 +0700 == 12:30 UTC on 2026-12-20
        long checkMs = XmltvParser.parseXmltvTimestamp("20261220123000 +0000");
        NowNextEpg nowNext = schedule.getNowNext("tv.satu", "Saluran Satu", checkMs);

        assertNotNull(nowNext.getNow());
        assertEquals("Warta Malam", nowNext.getNow().getTitle());
        assertEquals(50, nowNext.getNow().getProgressPercent(checkMs));

        assertNotNull(nowNext.getNext());
        assertEquals("Layar Dokumenter Nusantara", nowNext.getNext().getTitle());

        // Display-name fallback matching when tvg-id is empty
        NowNextEpg viaAlias = schedule.getNowNext("", "Saluran Satu Nasional", checkMs);
        assertNotNull(viaAlias.getNow());
        assertEquals("Warta Malam", viaAlias.getNow().getTitle());

        // Today schedule query in +07:00 timezone
        List<EpgProgram> today = schedule.getTodaySchedule(
                "tv.satu",
                "",
                checkMs,
                TimeZone.getTimeZone("GMT+07:00"));
        assertEquals(2, today.size());
    }

    @Test
    public void parseGzippedXmltvStreamAutomatically() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
            gzip.write(SAMPLE_XMLTV.getBytes(StandardCharsets.UTF_8));
        }
        byte[] compressed = bos.toByteArray();

        EpgSchedule schedule = XmltvParser.parse(new ByteArrayInputStream(compressed));
        assertEquals(2, schedule.getTotalProgramCount());

        long beforeFirst = XmltvParser.parseXmltvTimestamp("20261220183000 +0700");
        NowNextEpg upcomingOnly = schedule.getNowNext("tv.satu", "", beforeFirst);
        assertNull(upcomingOnly.getNow());
        assertNotNull(upcomingOnly.getNext());
        assertEquals("Warta Malam", upcomingOnly.getNext().getTitle());
    }

    @Test
    public void handlesMalformedXmlWithoutCrashing() {
        EpgSchedule broken = XmltvParser.parse("<tv><programme start=\"invalid\"><title>Unclosed");
        assertNotNull(broken);
        assertTrue(broken.isEmpty());
        assertEquals(-1L, XmltvParser.parseXmltvTimestamp("bukan-tanggal"));
    }
}
