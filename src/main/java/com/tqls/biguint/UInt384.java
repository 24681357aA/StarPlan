package com.tqls.biguint;

import com.tqls.biguint.format.UIntNFormat;

/**
 * 384 位定长无符号饱和整数（6 limb）。
 *
 * <p>是 {@link UIntN} 的<b>组合薄壳</b>：内部持有一个宽度恒为 {@link UIntWidth#U384} 的 {@link UIntN}，
 * 自身只负责把「档位」钉进类型里。这样 {@code UInt384.add(UInt384)} 返回 {@code UInt384}，
 * 且 {@code UInt384.add(UInt256)} 在<b>编译期</b>就不成立——不必等到运行时抛
 * {@link WidthMismatchException}。</p>
 *
 * <p>算法只有 {@link UIntN} 一份，本类不含任何进位/移位逻辑，只做转发。</p>
 *
 * <p>语义：定长、无符号、<b>饱和</b>（上溢 → {@link #maxValue()}，下溢 → {@link #zero()}，永不回绕）、
 * 不可变、线程安全。</p>
 */
public final class UInt384 implements UIntValue, Comparable<UInt384> {

    /** 本档位宽。 */
    public static final UIntWidth WIDTH = UIntWidth.U384;

    private final UIntN value;

    private UInt384(UIntN value) {
        this.value = value;
    }

    // ---- 工厂 ----

    /** 零值。 */
    public static UInt384 zero() {
        return new UInt384(UIntN.zero(WIDTH));
    }

    /** 最大值 2^384−1。 */
    public static UInt384 maxValue() {
        return new UInt384(UIntN.maxValue(WIDTH));
    }

    /** 由 long 构造（非负语义：value &lt;= 0 → {@link #zero()}）。 */
    public static UInt384 fromLong(long value) {
        return new UInt384(UIntN.fromLong(WIDTH, value));
    }

    /**
     * 由小端 limb 数组构造。
     *
     * @throws IllegalArgumentException 数组长度不等于 6
     */
    public static UInt384 of(long[] limbs) {
        return new UInt384(UIntN.of(WIDTH, limbs));
    }

    /**
     * 从任意 {@link UIntN} 收回本档。
     *
     * @throws WidthMismatchException 宽度不是 384
     */
    public static UInt384 from(UIntN n) {
        if (n.width() == WIDTH) {
            return new UInt384(n);
        }
        UIntN narrowed = n.narrowSaturating(WIDTH);
        // narrowSaturating 是饱和语义；这里要「绝不丢数」，所以把窄化结果比回原值。
        if (narrowed.compareTo(n) != 0) {
            throw new WidthMismatchException(
                    "UInt384.from 溢出：值 0x" + n.toHexString() + " 无法放入 " + WIDTH);
        }
        return new UInt384(narrowed);
    }

    /**
     * 从任意档位值收回本档（值必须能放下，否则抛异常——<b>不静默截断</b>）。
     *
     * @throws WidthMismatchException 值超出 384 位能表示的范围
     */
    public static UInt384 from(UIntValue v) {
        return from(v.asUIntN());
    }

    // ---- 运算（同档，编译期安全）----

    /** 同档加法，饱和（溢出 → {@link #maxValue()}）。 */
    public UInt384 add(UInt384 other) {
        return new UInt384(value.add(other.value));
    }

    /** 同档减法，饱和（下溢 → {@link #zero()}）。 */
    public UInt384 subtract(UInt384 other) {
        return new UInt384(value.subtract(other.value));
    }

    /** 较小者。 */
    public UInt384 min(UInt384 other) {
        return compareTo(other) <= 0 ? this : other;
    }

    /** 较大者。 */
    public UInt384 max(UInt384 other) {
        return compareTo(other) >= 0 ? this : other;
    }

    /** 同档比较。 */
    @Override
    public int compareTo(UInt384 other) {
        return value.compareTo(other.value);
    }

    /** 左移，饱和（溢出 → {@link #maxValue()}）。 */
    public UInt384 shiftLeft(int k) {
        return new UInt384(value.shiftLeft(k));
    }

    /** 右移（向下取整）。 */
    public UInt384 shiftRight(int k) {
        return new UInt384(value.shiftRight(k));
    }

    /** 收窄到更窄档位（超界 → 目标档 MAX）。目标更宽时等价于扩宽。 */
    public UIntN narrowSaturating(UIntWidth target) {
        return value.narrowSaturating(target);
    }

    // ---- UIntValue ----

    @Override
    public UIntN asUIntN() {
        return value;
    }

    // ---- Object ----

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof UInt384 other && value.equals(other.value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    /** 调试用：十进制近似 + 十六进制。 */
    @Override
    public String toString() {
        return "UInt384[" + UIntNFormat.format(value) + ", 0x" + value.toHexString() + "]";
    }
}
