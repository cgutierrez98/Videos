package com.carlos.videos.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java RFC 8259 JSON serializer and parser for backup data.
 * Avoids Android's org.json dependency so it runs identically on Android and JVM unit tests.
 */
public final class JsonBackupCodec {
    private JsonBackupCodec() {
    }

    public static String serialize(BookmarkAndStreamStore.BackupData data) {
        StringBuilder sb = new StringBuilder(512);
        sb.append("{\n");
        sb.append("  \"version\": 1,\n");
        sb.append("  \"themeMode\": ").append(data.themeMode).append(",\n");
        sb.append("  \"seekStepSeconds\": ").append(data.seekStepSeconds).append(",\n");
        sb.append("  \"swapGestures\": ").append(data.swapGestures).append(",\n");
        sb.append("  \"autoPip\": ").append(data.autoPip).append(",\n");
        sb.append("  \"volumeBoostPercent\": ").append(data.volumeBoostPercent).append(",\n");
        sb.append("  \"eqEnabled\": ").append(data.eqEnabled).append(",\n");
        sb.append("  \"eqPreset\": ").append(data.eqPreset).append(",\n");
        sb.append("  \"eqBands\": [");
        float[] bands = data.eqBands != null && data.eqBands.length == 5 ? data.eqBands : new float[5];
        for (int i = 0; i < 5; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(String.format(Locale.US, "%.2f", bands[i]));
        }
        sb.append("],\n");

        sb.append("  \"favorites\": [");
        List<String> sortedFavs = new ArrayList<>(data.favorites != null ? data.favorites : Collections.emptySet());
        Collections.sort(sortedFavs);
        for (int i = 0; i < sortedFavs.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            appendJsonString(sb, sortedFavs.get(i));
        }
        sb.append("],\n");

        sb.append("  \"playlistsRaw\": ");
        appendJsonString(sb, data.playlistsRaw);
        sb.append(",\n");

        sb.append("  \"recentStreamsRaw\": ");
        appendJsonString(sb, data.recentStreamsRaw);
        sb.append(",\n");

        sb.append("  \"bookmarks\": {");
        if (data.bookmarksRawByUri != null && !data.bookmarksRawByUri.isEmpty()) {
            int idx = 0;
            for (Map.Entry<String, String> entry : data.bookmarksRawByUri.entrySet()) {
                if (idx++ > 0) {
                    sb.append(",");
                }
                sb.append("\n    ");
                appendJsonString(sb, entry.getKey());
                sb.append(": ");
                appendJsonString(sb, entry.getValue());
            }
            sb.append("\n  ");
        }
        sb.append("}\n");
        sb.append("}");
        return sb.toString();
    }

    public static Object parseGenericJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty JSON");
        }
        JsonReader reader = new JsonReader(json);
        Object rootObj = reader.parseValue();
        reader.skipWhitespace();
        if (!reader.isAtEnd()) {
            throw new IllegalArgumentException("Trailing characters after JSON value");
        }
        return rootObj;
    }

    public static BookmarkAndStreamStore.BackupData deserialize(String json) {
        Object rootObj = parseGenericJson(json);
        if (!(rootObj instanceof Map)) {
            throw new IllegalArgumentException("Invalid JSON root object");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) rootObj;
        if (!map.containsKey("version") && !map.containsKey("playlistsRaw") && !map.containsKey("favorites")) {
            throw new IllegalArgumentException("Unrecognized backup schema");
        }

        BookmarkAndStreamStore.BackupData data = new BookmarkAndStreamStore.BackupData();
        data.themeMode = asInt(map.get("themeMode"), LibraryPreferences.THEME_DARK);
        int step = asInt(map.get("seekStepSeconds"), 10);
        data.seekStepSeconds = (step == 5 || step == 10 || step == 15 || step == 30) ? step : 10;
        data.swapGestures = asBoolean(map.get("swapGestures"), false);
        data.autoPip = asBoolean(map.get("autoPip"), false);
        int boost = asInt(map.get("volumeBoostPercent"), 100);
        data.volumeBoostPercent = Math.max(100, Math.min(200, boost));
        data.eqEnabled = asBoolean(map.get("eqEnabled"), false);
        data.eqPreset = asInt(map.get("eqPreset"), 0);

        Object bandsObj = map.get("eqBands");
        if (bandsObj instanceof List) {
            List<?> list = (List<?>) bandsObj;
            for (int i = 0; i < Math.min(5, list.size()); i++) {
                Object item = list.get(i);
                if (item instanceof Number) {
                    data.eqBands[i] = ((Number) item).floatValue();
                }
            }
        }

        Object favsObj = map.get("favorites");
        if (favsObj instanceof List) {
            for (Object item : (List<?>) favsObj) {
                if (item instanceof String && !((String) item).isEmpty()) {
                    data.favorites.add((String) item);
                }
            }
        }

        data.playlistsRaw = asString(map.get("playlistsRaw"), "");
        data.recentStreamsRaw = asString(map.get("recentStreamsRaw"), "");

        Object bookmarksObj = map.get("bookmarks");
        if (bookmarksObj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> bmMap = (Map<String, Object>) bookmarksObj;
            for (Map.Entry<String, Object> entry : bmMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() instanceof String) {
                    data.bookmarksRawByUri.put(entry.getKey(), (String) entry.getValue());
                }
            }
        }
        return data;
    }

    private static int asInt(Object value, int fallback) {
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    private static boolean asBoolean(Object value, boolean fallback) {
        return value instanceof Boolean ? (Boolean) value : fallback;
    }

    private static String asString(Object value, String fallback) {
        return value instanceof String ? (String) value : fallback;
    }

    private static void appendJsonString(StringBuilder sb, String value) {
        sb.append('"');
        if (value != null) {
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\b':
                        sb.append("\\b");
                        break;
                    case '\f':
                        sb.append("\\f");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        if (c < 0x20) {
                            sb.append(String.format(Locale.US, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                        break;
                }
            }
        }
        sb.append('"');
    }

    private static final class JsonReader {
        private final String src;
        private int pos;

        public JsonReader(String src) {
            this.src = src;
        }

        public boolean isAtEnd() {
            return pos >= src.length();
        }

        public void skipWhitespace() {
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\uFEFF') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        public Object parseValue() {
            skipWhitespace();
            if (pos >= src.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            char c = src.charAt(pos);
            switch (c) {
                case '{':
                    return parseObject();
                case '[':
                    return parseArray();
                case '"':
                    return parseString();
                case 't':
                case 'f':
                    return parseBoolean();
                case 'n':
                    return parseNull();
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        return parseNumber();
                    }
                    throw new IllegalArgumentException("Unexpected token at " + pos);
            }
        }

        private Map<String, Object> parseObject() {
            pos++; // '{'
            Map<String, Object> obj = new LinkedHashMap<>();
            skipWhitespace();
            if (pos < src.length() && src.charAt(pos) == '}') {
                pos++;
                return obj;
            }
            while (true) {
                skipWhitespace();
                if (pos >= src.length() || src.charAt(pos) != '"') {
                    throw new IllegalArgumentException("Expected object key at " + pos);
                }
                String key = parseString();
                skipWhitespace();
                if (pos >= src.length() || src.charAt(pos) != ':') {
                    throw new IllegalArgumentException("Expected ':' at " + pos);
                }
                pos++;
                Object val = parseValue();
                obj.put(key, val);
                skipWhitespace();
                if (pos >= src.length()) {
                    throw new IllegalArgumentException("Unterminated object");
                }
                char sep = src.charAt(pos++);
                if (sep == '}') {
                    return obj;
                }
                if (sep != ',') {
                    throw new IllegalArgumentException("Expected ',' or '}' at " + (pos - 1));
                }
            }
        }

        private List<Object> parseArray() {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (pos < src.length() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWhitespace();
                if (pos >= src.length()) {
                    throw new IllegalArgumentException("Unterminated array");
                }
                char sep = src.charAt(pos++);
                if (sep == ']') {
                    return list;
                }
                if (sep != ',') {
                    throw new IllegalArgumentException("Expected ',' or ']' at " + (pos - 1));
                }
            }
        }

        private String parseString() {
            pos++; // '"'
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= src.length()) {
                        throw new IllegalArgumentException("Unterminated escape");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"':
                        case '\\':
                        case '/':
                            sb.append(esc);
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'n':
                            sb.append('\n');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'u':
                            if (pos + 4 > src.length()) {
                                throw new IllegalArgumentException("Invalid unicode escape");
                            }
                            int code = Integer.parseInt(src.substring(pos, pos + 4), 16);
                            sb.append((char) code);
                            pos += 4;
                            break;
                        default:
                            throw new IllegalArgumentException("Invalid escape \\" + esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        private Boolean parseBoolean() {
            if (src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("Invalid boolean at " + pos);
        }

        private Object parseNull() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new IllegalArgumentException("Invalid null at " + pos);
        }

        private Number parseNumber() {
            int start = pos;
            if (src.charAt(pos) == '-') {
                pos++;
            }
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    pos++;
                } else {
                    break;
                }
            }
            String token = src.substring(start, pos);
            try {
                if (token.contains(".") || token.contains("e") || token.contains("E")) {
                    return Double.parseDouble(token);
                }
                return Long.parseLong(token);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Invalid number: " + token, exception);
            }
        }
    }
}
