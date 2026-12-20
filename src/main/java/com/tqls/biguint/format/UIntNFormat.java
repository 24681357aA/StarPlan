package com.tqls.biguint.format;

import com.tqls.biguint.UIntN;
import com.tqls.biguint.UIntWidth;

import java.util.Locale;

/**
 * UIntN 的人类可读格式化（K~Q 单位 / (M.MMx10^e)Q）与十六进制。纯 Java，无 MC 依赖。
 */
public final class UIntNFormat {

    private static final String[] UNITS = {"K", "M", "G", "T", "P", "E", "Z", "Y", "R", "Q"};
    private static final double SCI_THRESHOLD = 1.0e33;

    private UIntNFormat() {
    }

    /** &lt;1000 直显；K~Q；&gt;=1e33 → (M.MMx10^e)Q。 */
    public static String format(UIntN value) {
        double d = value.toDouble();
        if (d < 1000.0) {
            return Long.toString(value.saturatingToLong());
        }
        if (d < SCI_THRESHOLD) {
            int unit = 0;
            double scaled = d / 1000.0;
            while (scaled >= 1000.0 && unit < UNITS.length - 1) {
                scaled /= 1000.0;
                unit++;
            }
            String text = String.format(Locale.ROOT, "%.2f", scaled);
            if ("1000.00".equals(text)) {
                if (unit < UNITS.length - 1) {
                    unit++;
                    scaled /= 1000.0;
                    text = String.format(Locale.ROOT, "%.2f", scaled);
                } else {
                    return scientific(d);
                }
            }
            return text + UNITS[unit];
        }
        return scientific(d);
    }

    private static String scientific(double d) {
        double q = d / 1.0e30;
        int exp = (int) Math.floor(Math.log10(q));
        double mant = q / Math.pow(10.0, exp);
        String text = String.format(Locale.ROOT, "%.2f", mant);
        if ("10.00".equals(text)) {
            mant /= 10.0;
            exp++;
            text = String.format(Locale.ROOT, "%.2f", mant);
        }
        return "(" + text + "x10^" + exp + ")Q";
    }

    /** 可委托 UIntN.toHexString()。 */
    public static String toHexString(UIntN value) {
        return value.toHexString();
    }

    /** 可选：解析十六进制为 UIntN。 */
    public static UIntN parseHex(UIntWidth width, String hex) {
        if (hex == null) {
            throw new IllegalArgumentException("hex 不能为 null");
        }
        String s = hex.trim();
        if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        int lead = 0;
        while (lead < s.length() - 1 && s.charAt(lead) == '0') {
            lead++;
        }
        s = s.substring(lead);
        if (s.isEmpty()) {
            throw new IllegalArgumentException("hex 为空");
        }
        int maxDigits = width.limbs() * 16;
        if (s.length() > maxDigits) {
            throw new IllegalArgumentException("hex 超出位宽: " + s.length() + " 位 > " + maxDigits);
        }
        long[] out = new long[width.limbs()];
        int nib = 0;
        for (int p = s.length() - 1; p >= 0; p--, nib++) {
            int digit = Character.digit(s.charAt(p), 16);
            if (digit < 0) {
                throw new IllegalArgumentException("非法十六进制字符: " + s.charAt(p));
            }
            out[nib >>> 4] |= ((long) digit) << ((nib & 15) * 4);
        }
        return UIntN.of(width, out);
    }
}
