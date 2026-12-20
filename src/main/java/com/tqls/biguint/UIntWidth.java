package com.tqls.biguint;

/**
 * 7 档定宽无符号整数的位宽枚举（U128..U512）。
 *
 * <p>ordinal 固定为 U128→U512 的顺序，UIntStreamCodecs 直接以 ordinal 作为 width 编码。</p>
 */
public enum UIntWidth {
    U128(128),
    U192(192),
    U256(256),
    U320(320),
    U384(384),
    U448(448),
    U512(512);

    /** 位宽（128..512，恒为 64 的整数倍）。 */
    private final int bits;

    UIntWidth(int bits) {
        this.bits = bits;
    }

    /** @return 位宽 128..512 */
    public int bits() {
        return bits;
    }

    /** @return limb 数（bits / 64 == 2..8） */
    public int limbs() {
        return bits / 64;
    }

    /** @return 2^bits - 1（每个 limb 全 1） */
    public UIntN max() {
        return UIntN.maxValue(this);
    }

    /** @return 匹配 bits 的 UIntWidth；找不到抛 IllegalArgumentException */
    public static UIntWidth fromBits(int bits) {
        for (UIntWidth w : values()) {
            if (w.bits == bits) {
                return w;
            }
        }
        throw new IllegalArgumentException("未知位宽: " + bits);
    }
}
