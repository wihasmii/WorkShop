package com.workshop.sync;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal JSON codec for {@link SnapshotPayload} (avoids an extra library on the module path). */
final class SnapshotJson {

    private SnapshotJson() {}

    static String toJson(SnapshotPayload payload) {
        StringBuilder sb = new StringBuilder(8 * 1024);
        sb.append('{');
        field(sb, "formatVersion", payload.formatVersion(), true);
        field(sb, "schemaVersion", payload.schemaVersion(), false);
        field(sb, "snapshotId", payload.snapshotId(), false);
        field(sb, "exportedAt", payload.exportedAt().toString(), false);
        array(sb, "slots", payload.slots(), false);
        array(sb, "events", payload.events(), false);
        array(sb, "projects", payload.projects(), false);
        array(sb, "tasks", payload.tasks(), false);
        sb.append('}');
        return sb.toString();
    }

    static SnapshotPayload fromJson(String json) throws SyncException {
        JsonObject root = JsonObject.parse(json);
        try {
            return new SnapshotPayload(
                    root.reqInt("formatVersion"),
                    root.reqInt("schemaVersion"),
                    root.reqString("snapshotId"),
                    Instant.parse(root.reqString("exportedAt")),
                    root.reqObjectArray("slots"),
                    root.reqObjectArray("events"),
                    root.reqObjectArray("projects"),
                    root.reqObjectArray("tasks"));
        } catch (RuntimeException e) {
            throw new SyncException("Corrupt snapshot JSON", e);
        }
    }

    private static void field(StringBuilder sb, String name, int value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        quote(sb, name);
        sb.append(':').append(value);
    }

    private static void field(StringBuilder sb, String name, String value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        quote(sb, name);
        sb.append(':');
        quote(sb, value);
    }

    private static void array(
            StringBuilder sb, String name, List<Map<String, String>> rows, boolean first) {
        if (!first) {
            sb.append(',');
        }
        quote(sb, name);
        sb.append(':').append('[');
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            object(sb, rows.get(i));
        }
        sb.append(']');
    }

    private static void object(StringBuilder sb, Map<String, String> row) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<String, String> e : row.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            quote(sb, e.getKey());
            sb.append(':');
            if (e.getValue() == null) {
                sb.append("null");
            } else {
                quote(sb, e.getValue());
            }
        }
        sb.append('}');
    }

    private static void quote(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }

    /** Tiny JSON object/array reader sufficient for our snapshot shape. */
    private static final class JsonObject {
        private final Map<String, Object> map;

        private JsonObject(Map<String, Object> map) {
            this.map = map;
        }

        static JsonObject parse(String json) throws SyncException {
            Parser p = new Parser(json);
            Object value = p.parseValue();
            p.skipWs();
            if (!p.done()) {
                throw new SyncException("Trailing data in snapshot JSON");
            }
            if (!(value instanceof Map<?, ?> m)) {
                throw new SyncException("Snapshot JSON root must be an object");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> cast = (Map<String, Object>) m;
            return new JsonObject(cast);
        }

        int reqInt(String key) {
            Object v = map.get(key);
            if (v instanceof Number n) {
                return n.intValue();
            }
            if (v instanceof String s) {
                return Integer.parseInt(s);
            }
            throw new IllegalArgumentException("Missing int " + key);
        }

        String reqString(String key) {
            Object v = map.get(key);
            if (v instanceof String s) {
                return s;
            }
            throw new IllegalArgumentException("Missing string " + key);
        }

        @SuppressWarnings("unchecked")
        List<Map<String, String>> reqObjectArray(String key) {
            Object v = map.get(key);
            if (!(v instanceof List<?> list)) {
                throw new IllegalArgumentException("Missing array " + key);
            }
            List<Map<String, String>> out = new ArrayList<>();
            for (Object item : list) {
                if (!(item instanceof Map<?, ?> m)) {
                    throw new IllegalArgumentException("Array " + key + " must contain objects");
                }
                Map<String, String> row = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    String k = String.valueOf(e.getKey());
                    Object val = e.getValue();
                    row.put(k, val == null ? null : String.valueOf(val));
                }
                out.add(row);
            }
            return out;
        }
    }

    private static final class Parser {
        private final String s;
        private int i;

        Parser(String s) {
            this.s = s;
        }

        boolean done() {
            return i >= s.length();
        }

        void skipWs() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
                i++;
            }
        }

        Object parseValue() throws SyncException {
            skipWs();
            if (done()) {
                throw new SyncException("Unexpected end of JSON");
            }
            char c = s.charAt(i);
            if (c == '{') {
                return parseObject();
            }
            if (c == '[') {
                return parseArray();
            }
            if (c == '"') {
                return parseString();
            }
            if (c == 'n') {
                expect("null");
                return null;
            }
            if (c == 't') {
                expect("true");
                return Boolean.TRUE;
            }
            if (c == 'f') {
                expect("false");
                return Boolean.FALSE;
            }
            return parseNumber();
        }

        private Map<String, Object> parseObject() throws SyncException {
            expect("{");
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek('}')) {
                i++;
                return map;
            }
            while (true) {
                skipWs();
                String key = parseString();
                skipWs();
                expect(":");
                Object value = parseValue();
                map.put(key, value);
                skipWs();
                if (peek('}')) {
                    i++;
                    return map;
                }
                expect(",");
            }
        }

        private List<Object> parseArray() throws SyncException {
            expect("[");
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek(']')) {
                i++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (peek(']')) {
                    i++;
                    return list;
                }
                expect(",");
            }
        }

        private String parseString() throws SyncException {
            expect("\"");
            StringBuilder sb = new StringBuilder();
            while (!done()) {
                char c = s.charAt(i++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (done()) {
                        throw new SyncException("Bad escape");
                    }
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"', '\\', '/' -> sb.append(e);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (i + 4 > s.length()) {
                                throw new SyncException("Bad unicode escape");
                            }
                            sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                        }
                        default -> throw new SyncException("Bad escape \\" + e);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new SyncException("Unterminated string");
        }

        private Number parseNumber() throws SyncException {
            int start = i;
            if (peek('-')) {
                i++;
            }
            while (!done() && Character.isDigit(s.charAt(i))) {
                i++;
            }
            if (!done() && s.charAt(i) == '.') {
                i++;
                while (!done() && Character.isDigit(s.charAt(i))) {
                    i++;
                }
            }
            String raw = s.substring(start, i);
            try {
                if (raw.contains(".")) {
                    return Double.parseDouble(raw);
                }
                return Long.parseLong(raw);
            } catch (NumberFormatException e) {
                throw new SyncException("Bad number: " + raw, e);
            }
        }

        private void expect(String token) throws SyncException {
            skipWs();
            if (!s.startsWith(token, i)) {
                throw new SyncException("Expected " + token + " at " + i);
            }
            i += token.length();
        }

        private boolean peek(char c) {
            return !done() && s.charAt(i) == c;
        }
    }
}
