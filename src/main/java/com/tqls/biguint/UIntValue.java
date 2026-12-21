package com.tqls.biguint;

/**
 * 定宽无符号饱和整数的统一只读视图。
 *
 * <p>7 个强类型薄壳（{@link UInt128} … {@link UInt512}）都实现本接口。它存在的目的是：
 * 把「与档位无关」的通用操作集中在一处（default 实现），避免 7 份重复；
 * 同时给泛型代码一个能接受「任意档位值」的公共类型。</p>
 *
 * <p><b>同档运算请用各薄壳自己的方法</b>（如 {@code UInt128.add(UInt128)} 返回 {@code UInt128}），
 * 那是编译期类型安全的来源。本接口只暴露跨档通用能力。</p>
 *
 * <p>语义与 {@link UIntN} 完全一致：定长、无符号、饱和、不可变。</p>
 */
public interface UIntValue {

    /** 底层 {@link UIntN}（宽度与本值一致）。 */
    UIntN asUIntN();

    /** 本值的档位。 */
    default UIntWidth width() {
        return asUIntN().width();
    }

    /** 位宽（128…512）。 */
    default int bitWidth() {
        return asUIntN().bitWidth();
    }

    /** limb 数（2…8）。 */
    default int limbCount() {
        return asUIntN().limbCount();
    }

    /** 只读访问第 index 个 limb（小端，index=0 最低位）。 */
    default long limbAt(int index) {
        return asUIntN().limbAt(index);
    }

    /** limb 数组的拷贝（不暴露内部数组）。 */
    default long[] toLongArray() {
        return asUIntN().toLongArray();
    }

    default boolean isZero() {
        return asUIntN().isZero();
    }

    /** 饱和转 long：超出 {@link Long#MAX_VALUE} → MAX。 */
    default long saturatingToLong() {
        return asUIntN().saturatingToLong();
    }

    /** 饱和转 int：超出 {@link Integer#MAX_VALUE} → MAX。 */
    default int saturatingToInt() {
        return asUIntN().saturatingToInt();
    }

    /** 近似转 double（约 15~16 位有效数字，<b>仅用于显示</b>）。 */
    default double toDouble() {
        return asUIntN().toDouble();
    }

    /** 十六进制（每 limb 16 位，高→低，无前缀，小写）。 */
    default String toHexString() {
        return asUIntN().toHexString();
    }

    /**
     * 扩宽到 target（高位补 0，无损）。
     *
     * <p>返回 {@link UIntN} 而非具体薄壳：目标宽度是运行时参数，编译期无法确定返回哪个类型。
     * 需要薄壳时用 {@code UInt256.from(...)} 收回来。</p>
     *
     * @throws IllegalArgumentException target 比本值更窄
     */
    default UIntN widenTo(UIntWidth target) {
        return asUIntN().widenTo(target);
    }

    /**
     * 收窄到 target（超界 → target 的 MAX）。
     *
     * <p>返回 {@link UIntN}，理由同 {@link #widenTo(UIntWidth)}。</p>
     */
    default UIntN narrowSaturating(UIntWidth target) {
        return asUIntN().narrowSaturating(target);
    }

    /**
     * 跨档比较（可跨宽：内部零扩展后比较）。
     *
     * <p>与各薄壳的同档 {@code compareTo} 分开命名，避免重载歧义：
     * {@code UInt128.compareTo(UInt128)} 是同档；本方法接受任意档位。</p>
     *
     * @return 负数/0/正数，语义同 {@link Comparable#compareTo}
     */
    default int compareToValue(UIntValue other) {
        return asUIntN().compareTo(other.asUIntN());
    }
}
