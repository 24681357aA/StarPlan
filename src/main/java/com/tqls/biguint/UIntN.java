package com.tqls.biguint;

import java.util.Arrays;

/**
 * 定宽 N-limb 无符号整数（饱和语义，不可变）。
 *
 * <p>小端 limb 表示：value = Σ limb[i]·2^(64i)，limb[0] 最低位。
 * 不变量：limbs.length == width.limbs()。</p>
 */
public final class UIntN implements Comparable<UIntN> {

    private final UIntWidth width;
    private final long[] limbs;

    private UIntN(UIntWidth width, long[] limbs) {
        if (width == null) {
            throw new IllegalArgumentException("width 不能为 null");
        }
        if (limbs == null) {
            throw new IllegalArgumentException("limbs 不能为 null");
        }
        if (limbs.length != width.limbs()) {
            throw new IllegalArgumentException(
                    "limb 数量与位宽不符：width=" + width + " 期望 " + width.limbs()
                            + " 个 limb，实际 " + limbs.length);
        }
        this.width = width;
        this.limbs = limbs;
    }

    // ---- 工厂 ----

    public static UIntN zero(UIntWidth width) {
        return new UIntN(width, new long[width.limbs()]);
    }

    public static UIntN maxValue(UIntWidth width) {
        long[] arr = new long[width.limbs()];
        Arrays.fill(arr, -1L);
        return new UIntN(width, arr);
    }

    /** value <= 0 → ZERO（非负语义）。 */
    public static UIntN fromLong(UIntWidth width, long value) {
        long[] arr = new long[width.limbs()];
        if (value > 0) {
            arr[0] = value;
        }
        return new UIntN(width, arr);
    }

    /** clone + 入口校验：limbs.length != width.limbs() → IllegalArgumentException。 */
    public static UIntN of(UIntWidth width, long[] limbs) {
        if (limbs.length != width.limbs()) {
            throw new IllegalArgumentException(
                    "limb 数量与位宽不符：width=" + width + " 期望 " + width.limbs()
                            + " 个 limb，实际 " + limbs.length);
        }
        return new UIntN(width, limbs.clone());
    }

    // ---- 视图 ----

    public UIntWidth width() {
        return width;
    }

    /** == width.bits() */
    public int bitWidth() {
        return width.bits();
    }

    /** == width.limbs() */
    public int limbCount() {
        return width.limbs();
    }

    /** 只读。 */
    public long limbAt(int index) {
        return limbs[index];
    }

    /** 拷贝，不暴露内部数组。 */
    public long[] toLongArray() {
        return limbs.clone();
    }

    /** 包内只读视图：直接暴露内部 limb 数组（调用方不得修改）。 */
    long[] limbsRaw() {
        return limbs;
    }

    // ---- 算术 ----

    /**
     * 同宽；异宽 → WidthMismatchException；饱和（最高 limb 之后仍有进位 → MAX）。
     *
     * <p>饱和不可观测：MAX.add(ONE) 与 MAX.add(ZERO) 同为 MAX，调用方无法区分「真值恰好等于 MAX」
     * 与「溢出」——本类不提供 addExact / 溢出标志。</p>
     */
    public UIntN add(UIntN other) {
        requireSameWidth(other);
        long[] out = new long[limbs.length];
        if (addInto(out, limbs, other.limbs)) {
            return maxValue(width);
        }
        return new UIntN(width, out);
    }

    /**
     * 同宽；异宽 → WidthMismatchException；先 compareTo &lt; 0 → ZERO（下溢饱和）。
     *
     * <p>饱和不可观测：下溢会静默变成 ZERO（例如 ZERO.subtract(MAX) == ZERO），不提供溢出标志。</p>
     */
    public UIntN subtract(UIntN other) {
        requireSameWidth(other);
        if (compareTo(other) < 0) {
            return zero(width);
        }
        long[] out = new long[limbs.length];
        long borrow = 0;
        for (int i = 0; i < out.length; i++) {
            long a = limbs[i];
            long b = other.limbs[i];
            long d = a - b;
            long b1 = borrowOut(a, b, d);
            long t = d - borrow;
            long b2 = borrowOut(d, borrow, t);
            out[i] = t;
            borrow = b1 | b2;
        }
        return new UIntN(width, out);
    }

    public UIntN min(UIntN other) {
        return compareTo(other) <= 0 ? this : other;
    }

    public UIntN max(UIntN other) {
        return compareTo(other) >= 0 ? this : other;
    }

    /** 可跨宽（零扩展后比较）。 */
    @Override
    public int compareTo(UIntN other) {
        return compareLimbs(limbs, other.limbs);
    }

    public boolean isZero() {
        for (long v : limbs) {
            if (v != 0L) {
                return false;
            }
        }
        return true;
    }

    /** 同宽 && 同值。 */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UIntN)) {
            return false;
        }
        UIntN other = (UIntN) o;
        return width == other.width && Arrays.equals(limbs, other.limbs);
    }

    @Override
    public int hashCode() {
        return 31 * width.ordinal() + Arrays.hashCode(limbs);
    }

    // ---- 移位 ----

    /** 饱和：min(v * 2^k, MAX)。 */
    public UIntN shiftLeft(int k) {
        if (k <= 0) {
            return this;
        }
        if (isZero()) {
            return this;
        }
        int bits = width.bits();
        if (k >= bits) {
            return maxValue(width);
        }
        if ((long) effectiveBitLength() + k > bits) {
            return maxValue(width);
        }
        int n = limbs.length;
        int whole = k >>> 6;
        int rem = k & 63;
        long[] out = new long[n];
        if (rem == 0) {
            for (int i = n - 1; i >= whole; i--) {
                out[i] = limbs[i - whole];
            }
        } else {
            for (int i = n - 1; i >= 0; i--) {
                int src = i - whole;
                if (src < 0) {
                    continue;
                }
                long v = limbs[src] << rem;
                if (src - 1 >= 0) {
                    v |= limbs[src - 1] >>> (64 - rem);
                }
                out[i] = v;
            }
        }
        return new UIntN(width, out);
    }

    /** floor(v / 2^k)；k >= 位宽 → ZERO。 */
    public UIntN shiftRight(int k) {
        if (k <= 0) {
            return this;
        }
        int bits = width.bits();
        if (k >= bits) {
            return zero(width);
        }
        int n = limbs.length;
        int whole = k >>> 6;
        int rem = k & 63;
        long[] out = new long[n];
        if (rem == 0) {
            for (int i = 0; i + whole < n; i++) {
                out[i] = limbs[i + whole];
            }
        } else {
            for (int i = 0; i < n; i++) {
                int j = i + whole;
                long v = j < n ? (limbs[j] >>> rem) : 0L;
                if (j + 1 < n) {
                    v |= limbs[j + 1] << (64 - rem);
                }
                out[i] = v;
            }
        }
        return new UIntN(width, out);
    }

    // ---- 转换 ----

    public long saturatingToLong() {
        for (int i = 1; i < limbs.length; i++) {
            if (limbs[i] != 0L) {
                return Long.MAX_VALUE;
            }
        }
        if (limbs[0] < 0L) {
            return Long.MAX_VALUE;
        }
        return limbs[0];
    }

    public int saturatingToInt() {
        long v = saturatingToLong();
        return v > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v;
    }

    public double toDouble() {
        return toDouble(limbs);
    }

    /** 零分配静态重载。 */
    public static double toDouble(long[] limbs) {
        double d = 0.0;
        for (int i = 0; i < limbs.length; i++) {
            d += Math.scalb(unsignedToDouble(limbs[i]), 64 * i);
        }
        return d;
    }

    private static double unsignedToDouble(long v) {
        return (double) (v >>> 1) * 2.0 + (v & 1L);
    }

    /** 每 limb 16 位十六进制，高→低。 */
    public String toHexString() {
        StringBuilder sb = new StringBuilder(limbs.length * 16);
        for (int i = limbs.length - 1; i >= 0; i--) {
            String h = Long.toHexString(limbs[i]);
            for (int pad = h.length(); pad < 16; pad++) {
                sb.append('0');
            }
            sb.append(h);
        }
        return sb.toString();
    }

    // ---- 跨档 ----

    /** 窄→宽，高位补 0。 */
    public UIntN widenTo(UIntWidth target) {
        if (target.bits() < width.bits()) {
            throw new IllegalArgumentException("不能 widenTo 更窄的位宽: " + width + " -> " + target);
        }
        if (target == width) {
            return this;
        }
        long[] out = new long[target.limbs()];
        System.arraycopy(limbs, 0, out, 0, limbs.length);
        return new UIntN(target, out);
    }

    /** 宽→窄，超界 → target.max()。 */
    public UIntN narrowSaturating(UIntWidth target) {
        if (target.bits() >= width.bits()) {
            return widenTo(target);
        }
        int tn = target.limbs();
        for (int i = tn; i < limbs.length; i++) {
            if (limbs[i] != 0L) {
                return target.max();
            }
        }
        return new UIntN(target, Arrays.copyOf(limbs, tn));
    }

    /** 结果宽 = max(widths)。 */
    public static UIntN addPromoted(UIntN a, UIntN b) {
        UIntWidth w = a.width.bits() >= b.width.bits() ? a.width : b.width;
        return a.widenTo(w).add(b.widenTo(w));
    }

    // ---- 私有静态 helpers（签名归 B，实现归 C）----

    /** 进位 out：((a & b) | ((a | b) & ~sum)) >>> 63。 */
    static long carryOut(long a, long b, long sum) {
        return ((a & b) | ((a | b) & ~sum)) >>> 63;
    }

    /** 借位 out：((~a & b) | ((~a | b) & diff)) >>> 63。 */
    static long borrowOut(long a, long b, long diff) {
        return ((~a & b) | ((~a | b) & diff)) >>> 63;
    }

    /**
     * 逐 limb 进位加法：dst = a + b（dst 可与 a/b 同数组）。
     *
     * @return 最高 limb 之后仍有进位（溢出）时 true
     */
    static boolean addInto(long[] dst, long[] a, long[] b) {
        long carry = 0;
        for (int i = 0; i < a.length; i++) {
            long ai = a[i];
            long bi = b[i];
            long s = ai + bi;
            long c1 = carryOut(ai, bi, s);
            long t = s + carry;
            long c2 = carryOut(s, carry, t);
            dst[i] = t;
            carry = c1 | c2;
        }
        return carry != 0;
    }

    /** 无符号逐 limb 比较（可不同长度：短的按高位 0 零扩展）；不分配数组。 */
    static int compareLimbs(long[] a, long[] b) {
        int n = Math.max(a.length, b.length);
        for (int i = n - 1; i >= 0; i--) {
            long x = i < a.length ? a[i] : 0L;
            long y = i < b.length ? b[i] : 0L;
            int c = Long.compareUnsigned(x, y);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    /** 包内工厂：直接接管一个已校验长度的 limb 数组（不做 clone；调用方保证不再修改）。 */
    static UIntN wrapOwned(UIntWidth width, long[] limbs) {
        return new UIntN(width, limbs);
    }

    /** 有效位宽 = 最高非零 limb 的 bit 长；全零返 0。 */
    private int effectiveBitLength() {
        for (int i = limbs.length - 1; i >= 0; i--) {
            if (limbs[i] != 0L) {
                return i * 64 + (64 - Long.numberOfLeadingZeros(limbs[i]));
            }
        }
        return 0;
    }

    private void requireSameWidth(UIntN other) {
        if (other.width != this.width) {
            throw new WidthMismatchException("位宽不一致: " + this.width + " vs " + other.width);
        }
    }
}
