package tcraft;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class LevelDat {

    private LevelDat() {
    }

    // For world details: read only the root compound tag.
    public static Map<String, Object> read(Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file)) throw new IOException(Lang.t("找不到 level.dat"));
        if (Files.size(file) > 64L * 1024 * 1024) throw new IOException(Lang.t("level.dat 过大"));
        try (InputStream raw = Files.newInputStream(file);
             InputStream gz = new GZIPInputStream(new BufferedInputStream(raw));
             DataInputStream in = new DataInputStream(gz)) {
            byte type = in.readByte();
            if (type != 10) throw new IOException(Lang.t("不是 NBT 复合标签"));
            // text/data budgets bound the decompressed size, not just the file size
            readName(in, new long[]{16L * 1024 * 1024});
            Object root = readPayload(in, type, 0, new int[]{0}, new long[]{16L * 1024 * 1024},
                    new long[]{64L * 1024 * 1024});
            if (root instanceof Map<?, ?> map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> value = (Map<String, Object>) map;
                return value;
            }
            throw new IOException(Lang.t("level.dat 结构无效"));
        } catch (EOFException e) {
            // a truncated gzip stream must not be reported as a valid world
            throw new IOException(Lang.t("level.dat 结构无效"));
        }
    }

    public static String text(Map<String, Object> data, String key, String def) {
        Object value = data.get(key);
        return value == null ? def : String.valueOf(value);
    }

    // level.dat has a Data compound under its root.
    @SuppressWarnings("unchecked")
    public static Map<String, Object> data(Map<String, Object> root) {
        Object value = root.get("Data");
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : root;
    }

    public static long number(Map<String, Object> data, String key, long def) {
        Object value = data.get(key);
        if (value instanceof Number n) return n.longValue();
        return def;
    }

    private static String readName(DataInputStream in, long[] textBudget) throws IOException {
        int length = in.readShort() & 0xFFFF;
        if (length > 1024) throw new IOException(Lang.t("标签名过长"));
        textBudget[0] -= length;
        if (textBudget[0] < 0) throw new IOException(Lang.t("NBT 文本过多"));
        return decodeModifiedUtf8(readBytes(in, length), 0, length);
    }

    // readNBytes returns fewer bytes on EOF, which would silently accept a truncated file
    private static byte[] readBytes(DataInputStream in, int length) throws IOException {
        byte[] bytes = in.readNBytes(length);
        if (bytes.length != length) throw new IOException(Lang.t("level.dat 结构无效"));
        return bytes;
    }

    private static void charge(long[] budget, long amount, String message) throws IOException {
        budget[0] -= amount;
        if (budget[0] < 0) throw new IOException(message);
    }

    private static Object readPayload(DataInputStream in, byte type, int depth, int[] nodes,
                                      long[] textBudget, long[] dataBudget) throws IOException {
        if (++nodes[0] > 1_000_000) throw new IOException(Lang.t("NBT 节点过多"));
        if (depth > 256) throw new IOException(Lang.t("NBT 嵌套过深"));
        switch (type) {
            case 1:
                return in.readByte();
            case 2:
                return in.readShort();
            case 3:
                return in.readInt();
            case 4:
                return in.readLong();
            case 5:
                return in.readFloat();
            case 6:
                return in.readDouble();
            case 7: {
                int n = in.readInt();
                if (n < 0 || n > 8 * 1024 * 1024) throw new IOException(Lang.t("字节数组过大"));
                charge(dataBudget, n, Lang.t("NBT 数据过多"));
                return readBytes(in, n);
            }
            case 8: {
                int n = in.readShort() & 0xFFFF;
                textBudget[0] -= n;
                if (textBudget[0] < 0) throw new IOException(Lang.t("NBT 文本过多"));
                return decodeModifiedUtf8(readBytes(in, n), 0, n);
            }
            case 9: {
                byte elem = in.readByte();
                int n = in.readInt();
                if (n < 0 || n > 1_000_000) throw new IOException(Lang.t("列表过大"));
                List<Object> list = new ArrayList<>(Math.min(n, 1024));
                for (int i = 0; i < n; i++) list.add(readPayload(in, elem, depth + 1, nodes, textBudget, dataBudget));
                return list;
            }
            case 10: {
                Map<String, Object> map = new LinkedHashMap<>();
                while (true) {
                    byte child = in.readByte();
                    if (child == 0) break;
                    if (map.size() >= 65536) throw new IOException(Lang.t("复合标签字段过多"));
                    String name = readName(in, textBudget);
                    map.put(name, readPayload(in, child, depth + 1, nodes, textBudget, dataBudget));
                }
                return map;
            }
            case 11: {
                int n = in.readInt();
                if (n < 0 || n > 4 * 1024 * 1024) throw new IOException(Lang.t("整型数组过大"));
                charge(dataBudget, 4L * n, Lang.t("NBT 数据过多"));
                int[] arr = new int[n];
                for (int i = 0; i < n; i++) arr[i] = in.readInt();
                return arr;
            }
            case 12: {
                int n = in.readInt();
                if (n < 0 || n > 4 * 1024 * 1024) throw new IOException(Lang.t("长整型数组过大"));
                charge(dataBudget, 8L * n, Lang.t("NBT 数据过多"));
                long[] arr = new long[n];
                for (int i = 0; i < n; i++) arr[i] = in.readLong();
                return arr;
            }
            default:
                throw new IOException(Lang.t("未知标签类型 ") + type);
        }
    }

    public static final class SaveSettings {
        public Integer difficulty;
        public Integer allowCommands;
        public Integer difficultyLocked;
        public Integer hardcore;
        public Integer gameType;
        public Integer generateFeatures;
        public Integer playerGameType;
        public String levelName;
    }

    private static final int F_DIFFICULTY = 1;
    private static final int F_ALLOW = 2;
    private static final int F_LOCK = 4;
    private static final int F_HARDCORE = 8;
    private static final int F_GAME_TYPE = 16;
    private static final int F_GENERATE = 32;
    private static final int F_PLAYER_GAME_TYPE = 64;
    private static final int F_LEVEL_NAME = 128;

    // Patch world settings in place; supports classic Data fields and the difficulty_settings compound.
    public static synchronized void patchSaveSettings(Path file, SaveSettings s) throws IOException {
        if (file == null || !Files.isRegularFile(file)) throw new IOException(Lang.t("找不到 level.dat"));
        if (s == null) return;
        checkRange(s.difficulty, 0, 3);
        checkRange(s.allowCommands, 0, 1);
        checkRange(s.difficultyLocked, 0, 1);
        checkRange(s.hardcore, 0, 1);
        checkRange(s.gameType, 0, 3);
        checkRange(s.generateFeatures, 0, 1);
        checkRange(s.playerGameType, 0, 3);
        int required = 0;
        if (s.difficulty != null) required |= F_DIFFICULTY;
        if (s.allowCommands != null) required |= F_ALLOW;
        if (s.difficultyLocked != null) required |= F_LOCK;
        if (s.hardcore != null) required |= F_HARDCORE;
        if (s.gameType != null) required |= F_GAME_TYPE;
        if (s.generateFeatures != null) required |= F_GENERATE;
        if (s.levelName != null) required |= F_LEVEL_NAME;
        if (required == 0 && s.playerGameType == null) return;
        if (s.levelName != null) {
            if (s.levelName.trim().isEmpty()) throw new IOException(Lang.t("名称不能为空。"));
            int chars = s.levelName.codePointCount(0, s.levelName.length());
            if (chars > 64 || s.levelName.getBytes(StandardCharsets.UTF_8).length > 4096) {
                throw new IOException(Lang.t("名称不能超过 64 个字符。"));
            }
        }
        long limit = 64L * 1024 * 1024;
        byte[] nbt = readNbt(file, limit);
        int[] pos = {0};
        if (nbt.length == 0 || (nbt[pos[0]++] & 0xFF) != 10) throw new IOException(Lang.t("不是 NBT 复合标签"));
        readNameRaw(nbt, pos);
        int[] found = {0};
        List<Edit> edits = new ArrayList<>();
        scanRoot(nbt, pos, s, found, edits);
        if ((found[0] & required) != required) throw new IOException(Lang.t("该存档不支持修改此设置。"));
        if (edits.isEmpty()) return;
        byte[] patched = applyEdits(nbt, edits);
        Path backup = file.resolveSibling("level.dat.bak");
        Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
        writeGz(file, patched);
    }

    private static final class Edit {
        final int start;
        final int end;
        final byte[] data;

        Edit(int start, int end, byte[] data) {
            this.start = start;
            this.end = end;
            this.data = data;
        }
    }

    private static byte[] readNbt(Path file, long limit) throws IOException {
        byte[] gz;
        try (InputStream in = Files.newInputStream(file)) {
            gz = Io.read(in, limit);
        }
        try (GZIPInputStream gin = new GZIPInputStream(new ByteArrayInputStream(gz))) {
            return Io.read(gin, limit);
        }
    }

    private static void writeGz(Path file, byte[] nbt) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(nbt.length + 64);
        try (GZIPOutputStream gout = new GZIPOutputStream(buf)) {
            gout.write(nbt);
        }
        Path tmp = file.resolveSibling(file.getFileName() + ".tcltmp");
        Files.write(tmp, buf.toByteArray());
        try {
            Io.moveAtomic(tmp, file);
        } catch (IOException ex) {
            Files.deleteIfExists(tmp);
            throw ex;
        }
    }

    private static void scanRoot(byte[] b, int[] pos, SaveSettings s, int[] found, List<Edit> edits) throws IOException {
        while (true) {
            if (pos[0] >= b.length) throw new IOException(Lang.t("level.dat 结构无效"));
            int type = b[pos[0]++] & 0xFF;
            if (type == 0) return;
            String name = readNameRaw(b, pos);
            if (type == 10 && "Data".equals(name)) {
                scanDataFields(b, pos, s, found, edits);
                return;
            }
            skipPayload(b, pos, type, 0);
        }
    }

    private static void checkRange(Integer value, int min, int max) throws IOException {
        if (value != null && (value < min || value > max)) throw new IOException(Lang.t("参数超出范围。"));
    }

    private static boolean putInteger(byte[] b, int[] pos, int type, Integer value, List<Edit> edits) throws IOException {
        if (value == null) return false;
        if (type == 1) {
            addByteEdit(b, pos, value, edits);
            return true;
        }
        if (type == 3) {
            addIntEdit(b, pos, value, edits);
            return true;
        }
        return false;
    }

    private static void scanDataFields(byte[] b, int[] pos, SaveSettings s, int[] found, List<Edit> edits) throws IOException {
        while (true) {
            if (pos[0] >= b.length) throw new IOException(Lang.t("level.dat 结构无效"));
            int type = b[pos[0]++] & 0xFF;
            if (type == 0) return;
            String name = readNameRaw(b, pos);
            if ("allowCommands".equals(name) && putInteger(b, pos, type, s.allowCommands, edits)) {
                found[0] |= F_ALLOW;
            } else if ("Difficulty".equals(name) && putInteger(b, pos, type, s.difficulty, edits)) {
                found[0] |= F_DIFFICULTY;
            } else if ("DifficultyLocked".equals(name) && putInteger(b, pos, type, s.difficultyLocked, edits)) {
                found[0] |= F_LOCK;
            } else if ("hardcore".equals(name) && putInteger(b, pos, type, s.hardcore, edits)) {
                found[0] |= F_HARDCORE;
            } else if ("GameType".equals(name) && putInteger(b, pos, type, s.gameType, edits)) {
                found[0] |= F_GAME_TYPE;
            } else if ("MapFeatures".equals(name) && putInteger(b, pos, type, s.generateFeatures, edits)) {
                found[0] |= F_GENERATE;
            } else if (type == 8 && "LevelName".equals(name) && s.levelName != null) {
                addStringEdit(b, pos, s.levelName, edits);
                found[0] |= F_LEVEL_NAME;
            } else if (type == 10 && "difficulty_settings".equals(name)) {
                scanDifficultySettings(b, pos, s, found, edits);
            } else if (type == 10 && "WorldGenSettings".equals(name)) {
                scanWorldGenSettings(b, pos, s, found, edits);
            } else if (type == 10 && "Player".equals(name)) {
                scanPlayerFields(b, pos, s, found, edits);
            } else {
                skipPayload(b, pos, type, 0);
            }
        }
    }

    private static void scanDifficultySettings(byte[] b, int[] pos, SaveSettings s, int[] found, List<Edit> edits)
            throws IOException {
        while (true) {
            if (pos[0] >= b.length) throw new IOException(Lang.t("level.dat 结构无效"));
            int type = b[pos[0]++] & 0xFF;
            if (type == 0) return;
            String name = readNameRaw(b, pos);
            if (type == 8 && "difficulty".equals(name) && s.difficulty != null) {
                need(b, pos, 2);
                int length = ((b[pos[0]] & 0xFF) << 8) | (b[pos[0] + 1] & 0xFF);
                int start = pos[0];
                need(b, pos, 2L + length);
                edits.add(new Edit(start, start + 2 + length, difficultyText(s.difficulty)));
                pos[0] = start + 2 + length;
                found[0] |= F_DIFFICULTY;
            } else if (type == 1 && "locked".equals(name) && s.difficultyLocked != null) {
                addByteEdit(b, pos, s.difficultyLocked, edits);
                found[0] |= F_LOCK;
            } else if ("hardcore".equals(name) && putInteger(b, pos, type, s.hardcore, edits)) {
                found[0] |= F_HARDCORE;
            } else {
                skipPayload(b, pos, type, 0);
            }
        }
    }

    private static void scanWorldGenSettings(byte[] b, int[] pos, SaveSettings s, int[] found, List<Edit> edits)
            throws IOException {
        while (true) {
            if (pos[0] >= b.length) throw new IOException(Lang.t("level.dat 结构无效"));
            int type = b[pos[0]++] & 0xFF;
            if (type == 0) return;
            String name = readNameRaw(b, pos);
            if ("generate_features".equals(name) && putInteger(b, pos, type, s.generateFeatures, edits)) {
                found[0] |= F_GENERATE;
            } else {
                skipPayload(b, pos, type, 0);
            }
        }
    }

    private static void scanPlayerFields(byte[] b, int[] pos, SaveSettings s, int[] found, List<Edit> edits)
            throws IOException {
        while (true) {
            if (pos[0] >= b.length) throw new IOException(Lang.t("level.dat 结构无效"));
            int type = b[pos[0]++] & 0xFF;
            if (type == 0) return;
            String name = readNameRaw(b, pos);
            if ("playerGameType".equals(name) && putInteger(b, pos, type, s.playerGameType, edits)) {
                found[0] |= F_PLAYER_GAME_TYPE;
            } else {
                skipPayload(b, pos, type, 0);
            }
        }
    }

    // Separate player files hold the active game mode on 26.1 and later
    public static int patchPlayerGameTypes(Path saveDir, int gameType) throws IOException {
        if (saveDir == null) return 0;
        Path root = saveDir.toAbsolutePath().normalize();
        int patched = 0;
        for (String rel : new String[]{"players/data", "playerdata"}) {
            Path dir = root.resolve(rel).normalize();
            if (!dir.startsWith(root) || !Files.isDirectory(dir)) continue;
            List<Path> files = new ArrayList<>();
            try (Stream<Path> st = Files.list(dir)) {
                st.filter(Files::isRegularFile)
                        .filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".dat"))
                        .limit(256).forEach(files::add);
            } catch (Exception e) {
                Data.get().log("读取玩家数据目录失败：" + Log.describe(e));
            }
            for (Path f : files) {
                try {
                    if (patchPlayerFile(f, gameType)) patched++;
                } catch (Exception e) {
                    Data.get().log("修改玩家数据失败：" + Log.describe(e));
                }
            }
        }
        return patched;
    }

    private static boolean patchPlayerFile(Path file, int gameType) throws IOException {
        if (Files.size(file) <= 0 || Files.size(file) > 16L * 1024 * 1024) return false;
        byte[] nbt = readNbt(file, 16L * 1024 * 1024);
        int[] pos = {0};
        if (nbt.length == 0 || (nbt[pos[0]++] & 0xFF) != 10) return false;
        readNameRaw(nbt, pos);
        List<Edit> edits = new ArrayList<>();
        SaveSettings s = new SaveSettings();
        s.playerGameType = gameType;
        int[] found = {0};
        while (true) {
            if (pos[0] >= nbt.length) throw new IOException(Lang.t("level.dat 结构无效"));
            int type = nbt[pos[0]++] & 0xFF;
            if (type == 0) break;
            String name = readNameRaw(nbt, pos);
            if ("playerGameType".equals(name) && putInteger(nbt, pos, type, gameType, edits)) {
                found[0] |= F_PLAYER_GAME_TYPE;
            } else if ("Data".equals(name) && type == 10) {
                scanPlayerFields(nbt, pos, s, found, edits);
            } else {
                skipPayload(nbt, pos, type, 0);
            }
        }
        if (edits.isEmpty()) return false;
        writeGz(file, applyEdits(nbt, edits));
        return true;
    }

    private static void addStringEdit(byte[] b, int[] pos, String value, List<Edit> edits) throws IOException {
        need(b, pos, 2);
        int length = ((b[pos[0]] & 0xFF) << 8) | (b[pos[0] + 1] & 0xFF);
        int start = pos[0];
        need(b, pos, 2L + length);
        int end = start + 2 + length;
        byte[] utf = encodeModifiedUtf8(value);
        if (utf.length > 0xFFFF) throw new IOException(Lang.t("名称不能超过 64 个字符。"));
        byte[] data = new byte[2 + utf.length];
        data[0] = (byte) (utf.length >>> 8);
        data[1] = (byte) utf.length;
        System.arraycopy(utf, 0, data, 2, utf.length);
        edits.add(new Edit(start, end, data));
        pos[0] = end;
    }

    private static void addByteEdit(byte[] b, int[] pos, int value, List<Edit> edits) throws IOException {
        need(b, pos, 1);
        edits.add(new Edit(pos[0], pos[0] + 1, new byte[]{(byte) value}));
        pos[0]++;
    }

    private static void addIntEdit(byte[] b, int[] pos, int value, List<Edit> edits) throws IOException {
        need(b, pos, 4);
        edits.add(new Edit(pos[0], pos[0] + 4, new byte[]{
                (byte) (value >>> 24), (byte) (value >>> 16), (byte) (value >>> 8), (byte) value}));
        pos[0] += 4;
    }

    private static byte[] difficultyText(int difficulty) {
        String text = switch (difficulty) {
            case 0 -> "peaceful";
            case 1 -> "easy";
            case 3 -> "hard";
            default -> "normal";
        };
        byte[] utf = encodeModifiedUtf8(text);
        byte[] out = new byte[2 + utf.length];
        out[0] = (byte) (utf.length >>> 8);
        out[1] = (byte) utf.length;
        System.arraycopy(utf, 0, out, 2, utf.length);
        return out;
    }

    private static byte[] applyEdits(byte[] src, List<Edit> edits) {
        edits.sort((a, b) -> Integer.compare(a.start, b.start));
        int grown = 0;
        for (Edit e : edits) grown += e.data.length - (e.end - e.start);
        byte[] out = new byte[src.length + grown];
        int srcPos = 0;
        int outPos = 0;
        for (Edit e : edits) {
            int copy = e.start - srcPos;
            System.arraycopy(src, srcPos, out, outPos, copy);
            outPos += copy;
            System.arraycopy(e.data, 0, out, outPos, e.data.length);
            outPos += e.data.length;
            srcPos = e.end;
        }
        System.arraycopy(src, srcPos, out, outPos, src.length - srcPos);
        return out;
    }

    private static String readNameRaw(byte[] b, int[] pos) throws IOException {
        need(b, pos, 2);
        int length = ((b[pos[0]] & 0xFF) << 8) | (b[pos[0] + 1] & 0xFF);
        pos[0] += 2;
        need(b, pos, length);
        String name = decodeModifiedUtf8(b, pos[0], length);
        pos[0] += length;
        return name;
    }

    // NBT strings use modified UTF-8, matching DataInput.readUTF
    private static String decodeModifiedUtf8(byte[] b, int off, int length) throws IOException {
        StringBuilder sb = new StringBuilder(length);
        int i = off;
        int end = off + length;
        while (i < end) {
            int c = b[i++] & 0xFF;
            if (c < 0x80) {
                sb.append((char) c);
            } else if ((c & 0xE0) == 0xC0) {
                if (i >= end) throw new IOException(Lang.t("level.dat 结构无效"));
                int c2 = b[i++] & 0xFF;
                if ((c2 & 0xC0) != 0x80) throw new IOException(Lang.t("level.dat 结构无效"));
                sb.append((char) (((c & 0x1F) << 6) | (c2 & 0x3F)));
            } else if ((c & 0xF0) == 0xE0) {
                if (i + 1 >= end) throw new IOException(Lang.t("level.dat 结构无效"));
                int c2 = b[i++] & 0xFF;
                int c3 = b[i++] & 0xFF;
                if ((c2 & 0xC0) != 0x80 || (c3 & 0xC0) != 0x80) {
                    throw new IOException(Lang.t("level.dat 结构无效"));
                }
                sb.append((char) (((c & 0x0F) << 12) | ((c2 & 0x3F) << 6) | (c3 & 0x3F)));
            } else {
                throw new IOException(Lang.t("level.dat 结构无效"));
            }
        }
        return sb.toString();
    }

    private static byte[] encodeModifiedUtf8(String value) {
        int size = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 0x0001 && c <= 0x007F) size += 1;
            else if (c <= 0x07FF) size += 2;
            else size += 3;
        }
        byte[] out = new byte[size];
        int p = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 0x0001 && c <= 0x007F) {
                out[p++] = (byte) c;
            } else if (c <= 0x07FF) {
                out[p++] = (byte) (0xC0 | ((c >> 6) & 0x1F));
                out[p++] = (byte) (0x80 | (c & 0x3F));
            } else {
                out[p++] = (byte) (0xE0 | ((c >> 12) & 0x0F));
                out[p++] = (byte) (0x80 | ((c >> 6) & 0x3F));
                out[p++] = (byte) (0x80 | (c & 0x3F));
            }
        }
        return out;
    }

    private static void need(byte[] b, int[] pos, long count) throws IOException {
        if (count < 0 || pos[0] + count > b.length) throw new IOException(Lang.t("level.dat 结构无效"));
    }

    private static int readInt(byte[] b, int[] pos) throws IOException {
        need(b, pos, 4);
        int v = ((b[pos[0]] & 0xFF) << 24) | ((b[pos[0] + 1] & 0xFF) << 16)
                | ((b[pos[0] + 2] & 0xFF) << 8) | (b[pos[0] + 3] & 0xFF);
        pos[0] += 4;
        return v;
    }

    private static void skipPayload(byte[] b, int[] pos, int type, int depth) throws IOException {
        if (depth > 512) throw new IOException(Lang.t("NBT 嵌套过深"));
        switch (type) {
            case 1 -> {
                need(b, pos, 1);
                pos[0] += 1;
            }
            case 2 -> {
                need(b, pos, 2);
                pos[0] += 2;
            }
            case 3, 5 -> {
                need(b, pos, 4);
                pos[0] += 4;
            }
            case 4, 6 -> {
                need(b, pos, 8);
                pos[0] += 8;
            }
            case 7 -> {
                int n = readInt(b, pos);
                need(b, pos, n);
                pos[0] += n;
            }
            case 8 -> {
                need(b, pos, 2);
                int n = ((b[pos[0]] & 0xFF) << 8) | (b[pos[0] + 1] & 0xFF);
                pos[0] += 2;
                need(b, pos, n);
                pos[0] += n;
            }
            case 9 -> {
                need(b, pos, 1);
                int elem = b[pos[0]++] & 0xFF;
                int n = readInt(b, pos);
                if (n < 0 || n > 8_000_000) throw new IOException(Lang.t("列表过大"));
                for (int i = 0; i < n; i++) skipPayload(b, pos, elem, depth + 1);
            }
            case 10 -> {
                while (true) {
                    need(b, pos, 1);
                    int child = b[pos[0]++] & 0xFF;
                    if (child == 0) return;
                    readNameRaw(b, pos);
                    skipPayload(b, pos, child, depth + 1);
                }
            }
            case 11 -> {
                int n = readInt(b, pos);
                if (n < 0) throw new IOException(Lang.t("level.dat 结构无效"));
                long len = 4L * n;
                need(b, pos, len);
                pos[0] += (int) len;
            }
            case 12 -> {
                int n = readInt(b, pos);
                if (n < 0) throw new IOException(Lang.t("level.dat 结构无效"));
                long len = 8L * n;
                need(b, pos, len);
                pos[0] += (int) len;
            }
            default -> throw new IOException(Lang.t("未知标签类型 ") + type);
        }
    }
}
