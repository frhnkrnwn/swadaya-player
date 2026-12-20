package com.swadaya.player.parser;

import com.swadaya.player.model.EpgProgram;
import com.swadaya.player.model.EpgSchedule;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.zip.GZIPInputStream;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

public final class XmltvParser {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final int MAX_PROGRAMS_TOTAL = 250_000;

    private XmltvParser() {
    }

    public static EpgSchedule parse(String xmlContent) {
        if (xmlContent == null || xmlContent.trim().isEmpty()) {
            return EpgSchedule.EMPTY;
        }
        return parse(new ByteArrayInputStream(xmlContent.getBytes(StandardCharsets.UTF_8)));
    }

    public static EpgSchedule parse(InputStream rawStream) {
        if (rawStream == null) {
            return EpgSchedule.EMPTY;
        }
        try {
            InputStream unwrapped = unwrapGzipIfNeeded(rawStream);
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setValidating(false);
            trySetFeature(factory, "http://xml.org/sax/features/validation", false);
            trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            trySetFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);

            SAXParser saxParser = factory.newSAXParser();
            XMLReader xmlReader = saxParser.getXMLReader();
            XmltvSaxHandler handler = new XmltvSaxHandler();
            xmlReader.setContentHandler(handler);
            xmlReader.setEntityResolver(handler);
            xmlReader.setErrorHandler(handler);

            InputSource source = new InputSource(new InputStreamReader(
                    new BufferedInputStream(unwrapped, 16384),
                    StandardCharsets.UTF_8));
            xmlReader.parse(source);
            return handler.buildSchedule();
        } catch (Exception e) {
            return EpgSchedule.EMPTY;
        }
    }

    private static InputStream unwrapGzipIfNeeded(InputStream in) throws IOException {
        PushbackInputStream pb = new PushbackInputStream(in, 2);
        byte[] magic = new byte[2];
        int read = pb.read(magic);
        if (read > 0) {
            pb.unread(magic, 0, read);
        }
        if (read == 2) {
            int b0 = magic[0] & 0xFF;
            int b1 = magic[1] & 0xFF;
            if (b0 == 0x1F && b1 == 0x8B) {
                return new GZIPInputStream(pb, 16384);
            }
        }
        return pb;
    }

    private static void trySetFeature(SAXParserFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (Exception ignored) {
        }
    }

    /**
     * Parses XMLTV timestamp strings such as "20261220180000 +0700", "20261220180000 +0000",
     * or "20261220180000" into UTC epoch milliseconds. Returns -1L if malformed.
     */
    public static long parseXmltvTimestamp(String raw) {
        if (raw == null) {
            return -1L;
        }
        String s = raw.trim();
        if (s.length() < 12) {
            return -1L;
        }
        try {
            int spaceIdx = -1;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (Character.isWhitespace(c) || ((c == '+' || c == '-' || c == 'Z' || c == 'z') && i >= 12)) {
                    spaceIdx = i;
                    break;
                }
            }

            String datePart = spaceIdx > 0 ? s.substring(0, spaceIdx).trim() : s;
            String tzPart = spaceIdx > 0 ? s.substring(spaceIdx).trim() : "";

            if (datePart.length() < 12) {
                return -1L;
            }
            int year = parseDigits(datePart, 0, 4);
            int month = parseDigits(datePart, 4, 6);
            int day = parseDigits(datePart, 6, 8);
            int hour = parseDigits(datePart, 8, 10);
            int minute = parseDigits(datePart, 10, 12);
            int second = datePart.length() >= 14 ? parseDigits(datePart, 12, 14) : 0;

            if (month < 1 || month > 12 || day < 1 || day > 31 || hour > 23 || minute > 59 || second > 59) {
                return -1L;
            }

            GregorianCalendar cal = new GregorianCalendar(UTC);
            cal.setLenient(false);
            cal.clear();
            cal.set(year, month - 1, day, hour, minute, second);
            cal.set(Calendar.MILLISECOND, 0);
            long utcMillis = cal.getTimeInMillis();

            int offsetMinutes = parseTimezoneOffsetMinutes(tzPart);
            return utcMillis - (offsetMinutes * 60_000L);
        } catch (Exception e) {
            return -1L;
        }
    }

    private static int parseTimezoneOffsetMinutes(String tzPart) {
        if (tzPart == null || tzPart.isEmpty() || "Z".equalsIgnoreCase(tzPart) || "UTC".equalsIgnoreCase(tzPart) || "GMT".equalsIgnoreCase(tzPart)) {
            return 0;
        }
        char signChar = tzPart.charAt(0);
        if (signChar != '+' && signChar != '-') {
            return 0;
        }
        int sign = signChar == '-' ? -1 : 1;
        String digits = tzPart.substring(1).replace(":", "").trim();
        if (digits.length() < 2) {
            return 0;
        }
        int hours = parseDigits(digits, 0, 2);
        int mins = digits.length() >= 4 ? parseDigits(digits, 2, 4) : 0;
        return sign * (hours * 60 + mins);
    }

    private static int parseDigits(String s, int start, int end) {
        int result = 0;
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                throw new NumberFormatException("Non-digit in timestamp");
            }
            result = result * 10 + (c - '0');
        }
        return result;
    }

    private static final class XmltvSaxHandler extends DefaultHandler {
        private final Map<String, List<EpgProgram>> programsByChannel = new HashMap<>();
        private final Map<String, String> displayNameAliases = new HashMap<>();
        private final StringBuilder textBuffer = new StringBuilder();

        private int totalPrograms = 0;
        private String currentChannelTagId = null;

        private boolean inProgramme = false;
        private String progChannel = "";
        private long progStartMs = -1L;
        private long progEndMs = -1L;
        private String progTitle = "";
        private String progDesc = "";
        private boolean capturingText = false;

        @Override
        public InputSource resolveEntity(String publicId, String systemId) {
            // Prevent external DTD lookups (e.g., xmltv.dtd) and XXE attacks
            return new InputSource(new StringReader(""));
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) {
            String tag = (qName != null && !qName.isEmpty() ? qName : localName).toLowerCase(Locale.ROOT);
            switch (tag) {
                case "channel":
                    currentChannelTagId = attributes.getValue("id");
                    break;
                case "display-name":
                    if (currentChannelTagId != null) {
                        textBuffer.setLength(0);
                        capturingText = true;
                    }
                    break;
                case "programme":
                    if (totalPrograms >= MAX_PROGRAMS_TOTAL) {
                        inProgramme = false;
                        break;
                    }
                    String ch = attributes.getValue("channel");
                    long start = parseXmltvTimestamp(attributes.getValue("start"));
                    long stop = parseXmltvTimestamp(attributes.getValue("stop"));
                    if (stop < 0 && start > 0) {
                        stop = start + 30 * 60_000L;
                    }
                    if (ch != null && !ch.trim().isEmpty() && start > 0 && stop >= start) {
                        inProgramme = true;
                        progChannel = ch.trim();
                        progStartMs = start;
                        progEndMs = stop;
                        progTitle = "";
                        progDesc = "";
                    } else {
                        inProgramme = false;
                    }
                    break;
                case "title":
                case "desc":
                    if (inProgramme) {
                        textBuffer.setLength(0);
                        capturingText = true;
                    }
                    break;
                default:
                    break;
            }
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (capturingText && textBuffer.length() < 4096) {
                textBuffer.append(ch, start, length);
            }
        }

        @Override
        public void endElement(String uri, String localName, String qName) throws SAXException {
            String tag = (qName != null && !qName.isEmpty() ? qName : localName).toLowerCase(Locale.ROOT);
            switch (tag) {
                case "channel":
                    currentChannelTagId = null;
                    break;
                case "display-name":
                    if (currentChannelTagId != null && capturingText) {
                        String disp = textBuffer.toString().trim();
                        if (!disp.isEmpty()) {
                            displayNameAliases.put(disp.toLowerCase(Locale.ROOT), currentChannelTagId.trim().toLowerCase(Locale.ROOT));
                        }
                    }
                    capturingText = false;
                    textBuffer.setLength(0);
                    break;
                case "title":
                    if (inProgramme && capturingText && progTitle.isEmpty()) {
                        progTitle = textBuffer.toString().trim();
                    }
                    capturingText = false;
                    textBuffer.setLength(0);
                    break;
                case "desc":
                    if (inProgramme && capturingText && progDesc.isEmpty()) {
                        progDesc = textBuffer.toString().trim();
                    }
                    capturingText = false;
                    textBuffer.setLength(0);
                    break;
                case "programme":
                    if (inProgramme && !progChannel.isEmpty() && progStartMs > 0) {
                        String key = progChannel.toLowerCase(Locale.ROOT);
                        List<EpgProgram> list = programsByChannel.get(key);
                        if (list == null) {
                            list = new ArrayList<>();
                            programsByChannel.put(key, list);
                        }
                        list.add(new EpgProgram(
                                progChannel,
                                progTitle.isEmpty() ? "Siaran Terjadwal" : progTitle,
                                progDesc,
                                progStartMs,
                                progEndMs));
                        totalPrograms++;
                    }
                    inProgramme = false;
                    break;
                default:
                    break;
            }
        }

        EpgSchedule buildSchedule() {
            return new EpgSchedule(programsByChannel, displayNameAliases);
        }
    }
}
