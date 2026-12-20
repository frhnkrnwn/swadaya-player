package com.swadaya.player.data;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Strictly legal built-in sample playlist and synthetic guide using ONLY official public test streams
 * (Apple Developer HLS Bipbop, Mux public test HLS, and Google GTV public open-movie MP4 samples).
 */
public final class SampleContent {
    public static final String SAMPLE_PLAYLIST_ID = "builtin-public-sample";
    public static final String SAMPLE_PLAYLIST_NAME = "Contoh (stream tes publik)";

    private SampleContent() {
    }

    public static String buildSampleM3u() {
        return "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"apple.bipbop.16x9\" tvg-name=\"Apple Bipbop 16:9 HLS\" group-title=\"Uji Siaran HLS\",Apple Bipbop 16:9 HD (Tes Publik)\n"
                + "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_ts/master.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"mux.test.hls\" tvg-name=\"Mux Test Stream HLS\" group-title=\"Uji Siaran HLS\",Mux Big Buck Bunny FHD (Tes Publik)\n"
                + "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"apple.bipbop.4x3\" tvg-name=\"Apple Bipbop 4:3 HLS\" group-title=\"Uji Siaran HLS\",Apple Bipbop Klasik SD (Tes Publik)\n"
                + "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_4x3/bipbop_4x3_variant.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"google.bbb.mp4\" tvg-name=\"Big Buck Bunny MP4\" group-title=\"Film Terbuka Publik\",Big Buck Bunny HD (Sampel Publik)\n"
                + "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4\n"
                + "#EXTINF:-1 tvg-id=\"google.sintel.mp4\" tvg-name=\"Sintel Open Movie\" group-title=\"Film Terbuka Publik\",Sintel Film Terbuka HD (Sampel Publik)\n"
                + "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4\n"
                + "#EXTINF:-1 tvg-id=\"google.elephants.mp4\" tvg-name=\"Elephants Dream\" group-title=\"Film Terbuka Publik\",Elephants Dream (Sampel Publik)\n"
                + "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4\n"
                + "#EXTINF:-1 tvg-id=\"google.blazes.mp4\" tvg-name=\"For Bigger Blazes\" group-title=\"Klip Demo Pendek\",For Bigger Blazes HD (Sampel Google)\n"
                + "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4\n";
    }

    public static String buildSampleXmltv(long referenceEpochMs) {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        Calendar cal = Calendar.getInstance(utc);
        cal.setTimeInMillis(referenceEpochMs);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long dayStart = cal.getTimeInMillis();

        SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US);
        fmt.setTimeZone(utc);

        String[][] channels = new String[][]{
                {"apple.bipbop.16x9", "Apple Bipbop 16:9 HD", "Uji Bitrate Adaptif HLS 16:9", "Kalibrasi Audio & Sinkronisasi Frame Apple"},
                {"mux.test.hls", "Mux Big Buck Bunny FHD", "Animasi Terbuka Big Buck Bunny (HLS)", "Pengujian Streaming Adaptif Mux Public"},
                {"apple.bipbop.4x3", "Apple Bipbop Klasik SD", "Sinyal Uji Rasio 4:3 Klasik", "Tes Ketahanan Buffer & Transisi Segmen"},
                {"google.bbb.mp4", "Big Buck Bunny HD", "Film Pendek Blender Foundation: Big Buck Bunny", "Tayangan Ulang Sampel MP4 Publik"},
                {"google.sintel.mp4", "Sintel Film Terbuka HD", "Film Animasi Terbuka: Sintel", "Dokumenter Proyek Terbuka Durian Blender"},
                {"google.elephants.mp4", "Elephants Dream", "Film Terbuka Pertama: Elephants Dream", "Arsip Animasi Proyek Orange"},
                {"google.blazes.mp4", "For Bigger Blazes HD", "Klip Demo Pengujian Layar Lebar TV", "Putaran Uji Warna & Kontras Layar"}
        };

        StringBuilder sb = new StringBuilder(8192);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<tv generator-info-name=\"SwadayaPublicSampleGuide\">\n");
        for (String[] ch : channels) {
            sb.append("  <channel id=\"").append(ch[0]).append("\">\n");
            sb.append("    <display-name>").append(ch[1]).append("</display-name>\n");
            sb.append("  </channel>\n");
        }

        long twoHoursMs = 2L * 3600_000L;
        for (String[] ch : channels) {
            for (int slot = -2; slot < 14; slot++) {
                long start = dayStart + (slot * twoHoursMs);
                long end = start + twoHoursMs;
                String title = ((slot & 1) == 0) ? ch[2] : ch[3];
                String startStr = fmt.format(new Date(start)) + " +0000";
                String endStr = fmt.format(new Date(end)) + " +0000";
                sb.append("  <programme start=\"").append(startStr)
                        .append("\" stop=\"").append(endStr)
                        .append("\" channel=\"").append(ch[0]).append("\">\n");
                sb.append("    <title>").append(title).append("</title>\n");
                sb.append("    <desc>Jadwal contoh untuk stream tes publik resmi. Gunakan playlist M3U &amp; XMLTV milik Anda sendiri untuk jadwal siaran nyata.</desc>\n");
                sb.append("  </programme>\n");
            }
        }
        sb.append("</tv>\n");
        return sb.toString();
    }
}
