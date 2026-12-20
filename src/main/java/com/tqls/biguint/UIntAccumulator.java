package com.tqls.biguint;

import java.util.Arrays;

/**
 * 零分配可变累加器（非线程安全，单线程局部变量使用）。
 *
 * <p>内部复用一个 long[]，{@link #freeze()} 才 clone 出不可变 UIntN。</p>
 */
public final class UIntAccumulator {

    private final UIntWidth width;
    private final long[] limbs;
    /** add(long) 快路径的复用小数组（limb0 放 v，其余 0）。 */
    private final long[] scratch;

    public UIntAccumulator(UIntWidth width) {
        this.width = width;
        this.limbs = new long[width.limbs()];
        this.scratch = new long[width.limbs()];
    }

    public void reset() {
        Arrays.fill(limbs, 0L);
    }

    public void add(UIntN v) {
        requireSameWidth(v.width());
        boolean carry = UIntN.addInto(limbs, limbs, v.limbsRaw());
        if (carry) {
            Arrays.fill(limbs, -1L);
        }
    }

    /** 无符号 long 快路径。 */
    public void add(long v) {
        Arrays.fill(scratch, 0L);
        scratch[0] = v;
        boolean carry = UIntN.addInto(limbs, limbs, scratch);
        if (carry) {
            Arrays.fill(limbs, -1L);
        }
    }

    public void add(long[] limbs) {
        if (limbs.length != this.limbs.length) {
            throw new WidthMismatchException(
                    "limb 数量不一致: " + this.width + " 期望 " + this.limbs.length + " 个 limb，实际 " + limbs.length);
        }
        boolean carry = UIntN.addInto(this.limbs, this.limbs, limbs);
        if (carry) {
            Arrays.fill(this.limbs, -1L);
        }
    }

    /** 下溢夹 0。 */
    public void subtract(UIntN v) {
        requireSameWidth(v.width());
        long[] b = v.limbsRaw();
        if (UIntN.compareLimbs(limbs, b) < 0) {
            Arrays.fill(limbs, 0L);
            return;
        }
        long borrow = 0;
        for (int i = 0; i < limbs.length; i++) {
            long a = limbs[i];
            long bi = b[i];
            long d = a - bi;
            long b1 = UIntN.borrowOut(a, bi, d);
            long t = d - borrow;
            long b2 = UIntN.borrowOut(d, borrow, t);
            limbs[i] = t;
            borrow = b1 | b2;
        }
    }

    /** 唯一一次分配；必须 clone。 */
    public UIntN freeze() {
        return UIntN.wrapOwned(width, limbs.clone());
    }

    public boolean isZero() {
        for (long v : limbs) {
            if (v != 0L) {
                return false;
            }
        }
        return true;
    }

    public UIntWidth width() {
        return width;
    }

    private void requireSameWidth(UIntWidth otherWidth) {
        if (otherWidth != this.width) {
            throw new WidthMismatchException("位宽不一致: " + this.width + " vs " + otherWidth);
        }
    }
}
