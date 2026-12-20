package com.swadaya.player.parser;

import com.swadaya.player.data.SampleContent;
import com.swadaya.player.model.Channel;
import com.swadaya.player.model.M3uParseResult;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class M3uParserTest {

    @Test
    public void parseAttributesHeadersAndHeaderEpgUrl() {
        String m3u = "\uFEFF#EXTM3U url-tvg=\"https://contoh.id/epg.xml.gz, https://cadangan.id/epg.xml\"\n"
                + "#EXTINF:-1 tvg-id=\"nusantara.1\" tvg-name=\"Nusantara Satu\" tvg-logo=\"https://contoh.id/logo1.png\" group-title=\"Berita, Nasional\",Nusantara 1 FHD\n"
                + "#EXTVLCOPT:http-user-agent=Mozilla/5.0 (SmartTV)\n"
                + "#EXTVLCOPT:http-referrer=https://portal.contoh.id/\n"
                + "https://cdn.contoh.id/live/nusantara1.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"dokumenter.4k\",Dokumenter Alam 4K\n"
                + "#EXTGRP:Ilmu Pengetahuan\n"
                + "#KODIPROP:inputstream.adaptive.stream_headers=User-Agent=KodiTV%2F21&Referer=https%3A%2F%2Fkodi.contoh.id&Cookie=sesi%3Dabc123\n"
                + "https://cdn.contoh.id/dash/alam.mpd\n";

        M3uParseResult result = M3uParser.parse(m3u);
        assertEquals("https://contoh.id/epg.xml.gz", result.getDetectedEpgUrl());
        assertEquals(2, result.getChannels().size());

        Channel ch1 = result.getChannels().get(0);
        assertEquals(1, ch1.getNumber());
        assertEquals("nusantara.1", ch1.getTvgId());
        assertEquals("Nusantara Satu", ch1.getTvgName());
        assertEquals("Nusantara 1 FHD", ch1.getName());
        assertEquals("https://contoh.id/logo1.png", ch1.getLogoUrl());
        assertEquals("Berita, Nasional", ch1.getGroup());
        assertEquals("FHD", ch1.getQualityBadge());
        assertEquals("Mozilla/5.0 (SmartTV)", ch1.getHeaders().get("User-Agent"));
        assertEquals("https://portal.contoh.id/", ch1.getHeaders().get("Referer"));

        Channel ch2 = result.getChannels().get(1);
        assertEquals(2, ch2.getNumber());
        assertEquals("dokumenter.4k", ch2.getTvgId());
        assertEquals("Dokumenter Alam 4K", ch2.getName());
        assertEquals("Ilmu Pengetahuan", ch2.getGroup());
        assertEquals("4K", ch2.getQualityBadge());
        Map<String, String> h2 = ch2.getHeaders();
        assertEquals("KodiTV/21", h2.get("User-Agent"));
        assertEquals("https://kodi.contoh.id", h2.get("Referer"));
        assertEquals("sesi=abc123", h2.get("Cookie"));
    }

    @Test
    public void parsePipeHeadersAndXTvgUrl() {
        String m3u = "#EXTM3U x-tvg-url='http://epg.lokal.test/guide.xml'\n"
                + "#EXTINF:0,Saluran Musik HD\n"
                + "http://stream.lokal.test/musik.m3u8|User-Agent=SwadayaCustom&Origin=http://stream.lokal.test\n";

        M3uParseResult result = M3uParser.parse(m3u);
        assertEquals("http://epg.lokal.test/guide.xml", result.getDetectedEpgUrl());
        assertEquals(1, result.getChannels().size());

        Channel ch = result.getChannels().get(0);
        assertEquals("Saluran Musik HD", ch.getName());
        assertEquals("Lainnya", ch.getGroup());
        assertEquals("HD", ch.getQualityBadge());
        assertEquals("http://stream.lokal.test/musik.m3u8", ch.getStreamUrl());
        assertEquals("SwadayaCustom", ch.getHeaders().get("User-Agent"));
        assertEquals("http://stream.lokal.test", ch.getHeaders().get("Origin"));
    }

    @Test
    public void resilientToMalformedLinesDanglingExtInfAndEmptyInputs() {
        assertTrue(M3uParser.parse((String) null).getChannels().isEmpty());
        assertTrue(M3uParser.parse("   \n  ").getChannels().isEmpty());

        String malformed = "BARIS RUSAK TANPA HEADER\n"
                + "#EXTINF:-1 tvg-id=\"unclosed_quote,Saluran Tanpa URL\n"
                + "#EXTVLCOPT:http-user-agent=HarusDiresetKarenaDangling\n"
                + "#EXTINF:-1 group-title=\"Olahraga\",Gelanggang SD\n"
                + "teks_sampah_bukan_url\n"
                + "#KODIPROP:baris_tanpa_sama_dengan\n"
                + "https://valid.contoh.id/olahraga.m3u8\n"
                + "https://valid.contoh.id/tanpa_extinf_stream.mp4\n";

        M3uParseResult res = M3uParser.parse(malformed);
        List<Channel> list = res.getChannels();
        assertEquals(2, list.size());

        Channel first = list.get(0);
        assertEquals("Gelanggang SD", first.getName());
        assertEquals("Olahraga", first.getGroup());
        assertEquals("SD", first.getQualityBadge());
        assertFalse(first.getHeaders().containsKey("User-Agent"));

        Channel second = list.get(1);
        assertEquals("tanpa_extinf_stream.mp4", second.getName());
        assertEquals("Lainnya", second.getGroup());
    }

    @Test
    public void handlesTenThousandPlusChannelsQuickly() {
        StringBuilder sb = new StringBuilder(1_200_000);
        sb.append("#EXTM3U\n");
        for (int i = 1; i <= 10_500; i++) {
            sb.append("#EXTINF:-1 tvg-id=\"ch.").append(i)
                    .append("\" group-title=\"Grup ").append(i % 25)
                    .append("\",Saluran Uji ").append(i).append(" HD\n")
                    .append("https://stream.contoh.id/live/").append(i).append(".m3u8\n");
        }
        M3uParseResult parsed = M3uParser.parse(sb.toString());
        assertEquals(10_500, parsed.getChannels().size());
        assertEquals(25, parsed.getGroupCounts().size());
        assertEquals("Saluran Uji 10500 HD", parsed.getChannels().get(10_499).getName());
    }

    @Test
    public void builtinSamplePlaylistUsesOnlyPublicTestStreams() {
        M3uParseResult sample = M3uParser.parse(SampleContent.buildSampleM3u());
        assertFalse(sample.getChannels().isEmpty());
        for (Channel ch : sample.getChannels()) {
            String url = ch.getStreamUrl();
            boolean allowedPublicHost = url.startsWith("https://devstreaming-cdn.apple.com/")
                    || url.startsWith("https://test-streams.mux.dev/")
                    || url.startsWith("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/");
            assertNotNull(ch.getName());
            assertTrue("Stream contoh harus dari host tes publik resmi: " + url, allowedPublicHost);
        }
    }
}
