package com.dutragusta.photohublogin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON mínimo (parse + serialização) para a API admin, sem depender de
 * org.json: assim o núcleo da API (AdminCore) compila e testa em JVM
 * comum, fora do Android. Suporta objeto, array, string, número
 * (inteiro/decimal), boolean e null — tudo que o protocolo usa.
 * Valores Java: Map<String,Object>, List<Object>, String, Long, Double,
 * Boolean, null.
 */
final class AdminJson {

    private AdminJson() {
    }

    static final class JsonException extends Exception {
        JsonException(String message) {
            super(message);
        }
    }

    // ---------- parse ----------

    static Object parse(String text) throws JsonException {
        Parser parser = new Parser(text == null ? "" : text);
        parser.skipSpaces();
        Object value = parser.value();
        parser.skipSpaces();
        if (!parser.atEnd()) throw new JsonException("conteúdo extra");
        return value;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> parseObject(String text) throws JsonException {
        if (text == null || text.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        Object value = parse(text);
        if (!(value instanceof Map)) throw new JsonException("esperava objeto");
        return (Map<String, Object>) value;
    }

    private static final class Parser {
        private final String text;
        private int pos;

        Parser(String text) {
            this.text = text;
        }

        boolean atEnd() {
            return pos >= text.length();
        }

        void skipSpaces() {
            while (pos < text.length()) {
                char c = text.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }

        private char peek() throws JsonException {
            if (atEnd()) throw new JsonException("fim inesperado");
            return text.charAt(pos);
        }

        Object value() throws JsonException {
            skipSpaces();
            char c = peek();
            switch (c) {
                case '{':
                    return object();
                case '[':
                    return array();
                case '"':
                    return string();
                case 't':
                    expect("true");
                    return Boolean.TRUE;
                case 'f':
                    expect("false");
                    return Boolean.FALSE;
                case 'n':
                    expect("null");
                    return null;
                default:
                    return number();
            }
        }

        private void expect(String literal) throws JsonException {
            if (!text.startsWith(literal, pos)) {
                throw new JsonException("literal inválido");
            }
            pos += literal.length();
        }

        private Map<String, Object> object() throws JsonException {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // {
            skipSpaces();
            if (peek() == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipSpaces();
                String key = string();
                skipSpaces();
                if (peek() != ':') throw new JsonException("esperava :");
                pos++;
                map.put(key, value());
                skipSpaces();
                char c = peek();
                pos++;
                if (c == '}') return map;
                if (c != ',') throw new JsonException("esperava , ou }");
            }
        }

        private List<Object> array() throws JsonException {
            List<Object> list = new ArrayList<>();
            pos++; // [
            skipSpaces();
            if (peek() == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(value());
                skipSpaces();
                char c = peek();
                pos++;
                if (c == ']') return list;
                if (c != ',') throw new JsonException("esperava , ou ]");
            }
        }

        private String string() throws JsonException {
            if (peek() != '"') throw new JsonException("esperava string");
            pos++;
            StringBuilder out = new StringBuilder();
            while (true) {
                if (atEnd()) throw new JsonException("string aberta");
                char c = text.charAt(pos++);
                if (c == '"') return out.toString();
                if (c < 0x20) throw new JsonException("controle em string");
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                if (atEnd()) throw new JsonException("escape aberto");
                char e = text.charAt(pos++);
                switch (e) {
                    case '"': out.append('"'); break;
                    case '\\': out.append('\\'); break;
                    case '/': out.append('/'); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case 'u': {
                        if (pos + 4 > text.length()) {
                            throw new JsonException("escape unicode curto");
                        }
                        try {
                            out.append((char) Integer.parseInt(
                                    text.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw new JsonException("escape unicode inválido");
                        }
                        pos += 4;
                        break;
                    }
                    default:
                        throw new JsonException("escape inválido");
                }
            }
        }

        private Object number() throws JsonException {
            int start = pos;
            if (pos < text.length() && text.charAt(pos) == '-') pos++;
            boolean dot = false;
            boolean exp = false;
            while (pos < text.length()) {
                char c = text.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' && !dot && !exp) {
                    dot = true;
                    pos++;
                } else if ((c == 'e' || c == 'E') && !exp) {
                    exp = true;
                    pos++;
                    if (pos < text.length()
                            && (text.charAt(pos) == '+' || text.charAt(pos) == '-')) {
                        pos++;
                    }
                } else {
                    break;
                }
            }
            if (start == pos) throw new JsonException("valor inválido");
            String raw = text.substring(start, pos);
            try {
                if (!dot && !exp) return Long.parseLong(raw);
                return Double.parseDouble(raw);
            } catch (NumberFormatException e) {
                throw new JsonException("número inválido");
            }
        }
    }

    // ---------- serialização ----------

    static String stringify(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    private static void write(Object value, StringBuilder out) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String) {
            writeString((String) value, out);
        } else if (value instanceof Boolean || value instanceof Number) {
            out.append(value.toString());
        } else if (value instanceof Map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!first) out.append(',');
                first = false;
                writeString(String.valueOf(entry.getKey()), out);
                out.append(':');
                write(entry.getValue(), out);
            }
            out.append('}');
        } else if (value instanceof List) {
            out.append('[');
            boolean first = true;
            for (Object item : (List<?>) value) {
                if (!first) out.append(',');
                first = false;
                write(item, out);
            }
            out.append(']');
        } else {
            writeString(String.valueOf(value), out);
        }
    }

    private static void writeString(String value, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        out.append('"');
    }

    // ---------- acesso tipado a campos ----------

    static String str(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof String ? (String) value : null;
    }

    static Long num(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Number) return ((Number) value).longValue();
        return null;
    }

    static Boolean bool(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof Boolean ? (Boolean) value : null;
    }

    /** Mapa ordenado a partir de pares chave/valor (chaves String). */
    static Map<String, Object> obj(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return map;
    }
}
