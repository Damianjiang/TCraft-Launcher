package tcraft;

public final class Base64Safe {

    private Base64Safe() {
    }

    // Standard alphabet; trailing padding may be omitted.
    public static byte[] decode(String text) {
        return decode(text, '+', '/');
    }

    // OAuth state uses the URL-safe alphabet.
    public static byte[] decodeUrl(String text) {
        return decode(text, '-', '_');
    }

    // Own decoder avoids the JDK Base64 issue on AVX-512 platforms.
    private static byte[] decode(String text, char c62, char c63) {
        if (text == null) throw new IllegalArgumentException("输入为空");
        int length = text.length();
        int padding = 0;
        while (padding < length && text.charAt(length - 1 - padding) == '=') padding++;
        if (padding > 2 || (padding > 0 && (length & 3) != 0)) {
            throw new IllegalArgumentException("填充不合法");
        }
        int digits = length - padding;
        int tail = digits % 4;
        if (tail == 1) throw new IllegalArgumentException("长度不合法");
        byte[] out = new byte[digits / 4 * 3 + (tail == 0 ? 0 : tail - 1)];
        int bits = 0;
        int buffer = 0;
        int offset = 0;
        for (int i = 0; i < digits; i++) {
            buffer = (buffer << 6) | digit(text.charAt(i), c62, c63);
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out[offset++] = (byte) ((buffer >> bits) & 0xFF);
            }
        }
        return out;
    }

    private static int digit(char c, char c62, char c63) {
        if (c >= 'A' && c <= 'Z') return c - 'A';
        if (c >= 'a' && c <= 'z') return c - 'a' + 26;
        if (c >= '0' && c <= '9') return c - '0' + 52;
        if (c == c62) return 62;
        if (c == c63) return 63;
        throw new IllegalArgumentException("字符不合法");
    }
}
