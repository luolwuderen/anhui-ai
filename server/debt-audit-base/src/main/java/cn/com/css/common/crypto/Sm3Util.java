package cn.com.css.common.crypto;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * SM3 国密摘要算法（GB/T 32905-2016），用于插件校验、票据签名等场景。
 */
public final class Sm3Util {

    private static final int[] IV = {
            0x7380166f, 0x4914b2b9, 0x172442d7, 0xda8a0600,
            0xa96f30bc, 0x163138aa, 0xe38dee4d, 0xb0fb0e4e
    };

    private static final int BLOCK_SIZE = 64;
    private static final int HMAC_BLOCK_SIZE = 64;

    private Sm3Util() {
    }

    public static byte[] digest(byte[] data) {
        byte[] padded = padding(data);
        int[] v = IV.clone();
        int[] w = new int[68];
        int[] w1 = new int[64];
        for (int offset = 0; offset < padded.length; offset += BLOCK_SIZE) {
            for (int i = 0; i < 16; i++) {
                w[i] = readInt(padded, offset + i * 4);
            }
            for (int i = 16; i < 68; i++) {
                int x = w[i - 16] ^ w[i - 9] ^ rotl(w[i - 3], 15);
                w[i] = p1(x) ^ rotl(w[i - 13], 7) ^ w[i - 6];
            }
            for (int i = 0; i < 64; i++) {
                w1[i] = w[i] ^ w[i + 4];
            }
            int a = v[0];
            int b = v[1];
            int c = v[2];
            int d = v[3];
            int e = v[4];
            int f = v[5];
            int g = v[6];
            int h = v[7];
            for (int j = 0; j < 64; j++) {
                int t = j < 16 ? 0x79cc4519 : 0x7a879d8a;
                int ss1 = rotl(rotl(a, 12) + e + rotl(t, j), 7);
                int ss2 = ss1 ^ rotl(a, 12);
                int tt1 = ff(a, b, c, j) + d + ss2 + w1[j];
                int tt2 = gg(e, f, g, j) + h + ss1 + w[j];
                d = c;
                c = rotl(b, 9);
                b = a;
                a = tt1;
                h = g;
                g = rotl(f, 19);
                f = e;
                e = p0(tt2);
            }
            v[0] ^= a;
            v[1] ^= b;
            v[2] ^= c;
            v[3] ^= d;
            v[4] ^= e;
            v[5] ^= f;
            v[6] ^= g;
            v[7] ^= h;
        }
        byte[] out = new byte[32];
        for (int i = 0; i < 8; i++) {
            writeInt(out, i * 4, v[i]);
        }
        return out;
    }

    public static String hex(String text) {
        return HexFormat.of().formatHex(digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    public static String hex(byte[] data) {
        return HexFormat.of().formatHex(digest(data));
    }

    /**
     * HMAC-SM3，输出小写十六进制串。
     */
    public static String hmacHex(String key, String message) {
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length > HMAC_BLOCK_SIZE) {
            keyBytes = digest(keyBytes);
        }
        byte[] paddedKey = Arrays.copyOf(keyBytes, HMAC_BLOCK_SIZE);
        byte[] inner = new byte[HMAC_BLOCK_SIZE + message.getBytes(StandardCharsets.UTF_8).length];
        byte[] outer = new byte[HMAC_BLOCK_SIZE + 32];
        for (int i = 0; i < HMAC_BLOCK_SIZE; i++) {
            inner[i] = (byte) (paddedKey[i] ^ 0x36);
            outer[i] = (byte) (paddedKey[i] ^ 0x5c);
        }
        byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(messageBytes, 0, inner, HMAC_BLOCK_SIZE, messageBytes.length);
        byte[] innerDigest = digest(inner);
        System.arraycopy(innerDigest, 0, outer, HMAC_BLOCK_SIZE, innerDigest.length);
        return HexFormat.of().formatHex(digest(outer));
    }

    private static byte[] padding(byte[] data) {
        int length = data.length;
        int total = ((length + 8) / BLOCK_SIZE + 1) * BLOCK_SIZE;
        byte[] padded = Arrays.copyOf(data, total);
        padded[length] = (byte) 0x80;
        long bitLength = (long) length * 8;
        for (int i = 0; i < 8; i++) {
            padded[total - 1 - i] = (byte) (bitLength >>> (8 * i));
        }
        return padded;
    }

    private static int ff(int x, int y, int z, int j) {
        return j < 16 ? (x ^ y ^ z) : ((x & y) | (x & z) | (y & z));
    }

    private static int gg(int x, int y, int z, int j) {
        return j < 16 ? (x ^ y ^ z) : ((x & y) | (~x & z));
    }

    private static int p0(int x) {
        return x ^ rotl(x, 9) ^ rotl(x, 17);
    }

    private static int p1(int x) {
        return x ^ rotl(x, 15) ^ rotl(x, 23);
    }

    private static int rotl(int value, int n) {
        int shift = n & 31;
        return shift == 0 ? value : (value << shift) | (value >>> (32 - shift));
    }

    private static int readInt(byte[] data, int offset) {
        return ((data[offset] & 0xff) << 24)
                | ((data[offset + 1] & 0xff) << 16)
                | ((data[offset + 2] & 0xff) << 8)
                | (data[offset + 3] & 0xff);
    }

    private static void writeInt(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >>> 24);
        data[offset + 1] = (byte) (value >>> 16);
        data[offset + 2] = (byte) (value >>> 8);
        data[offset + 3] = (byte) value;
    }
}
