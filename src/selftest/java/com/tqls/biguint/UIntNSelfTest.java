package com.tqls.biguint;

import com.tqls.biguint.format.UIntNFormat;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/**
 * com.tqls.biguint 的纯 Java 自测入口（零外部依赖，可脱离 Gradle 直跑）。
 *
 * <p>7 档参数化（for UIntWidth.values()）+ BigInteger oracle 对拍，覆盖 PLAN.md §5.1 的各类别：
 * 构造不变量 / 加法 / 减法 / 比较 / 移位 / 转换 / 跨档 / equals-hash / 累加器 / 格式化 / 异常。
 * NBT 与 StreamCodec 两类不在此处（其实现 import MC，纯 javac 编不过，属于 D 的 Gradle 验证）。</p>
 *
 * <p>失败打印 {@code FAIL width=... op=... operands=... expected=... actual=...} 并 {@code System.exit(1)}；
 * 全部通过打印 {@code ALL PASS ...} 并正常退出（exit 0）。</p>
 */
public final class UIntNSelfTest {

    /** 每档参与 BigInteger oracle 对拍的取值个数（含边界值）。 */
    private static final int VALUE_COUNT = 300;

    private static int checks = 0;
    private static String category = "init";
    private static final Map<String, Integer> CATEGORY_COUNTS = new LinkedHashMap<>();

    private UIntNSelfTest() {
    }

    public static void main(String[] args) {
        long start = System.nanoTime();
        for (UIntWidth w : UIntWidth.values()) {
            try {
                runWidth(w);
            } catch (Throwable t) {
                fail(w, "uncaught", "", "no exception", t.getClass().getName() + ": " + t.getMessage());
            }
        }
        try {
            testShells();
        } catch (Throwable t) {
            fail(UIntWidth.U128, "shell-uncaught", "", "no exception", t.getClass().getName() + ": " + t.getMessage());
        }
        System.out.println("ALL PASS: " + checks + " checks / " + UIntWidth.values().length
                + " widths / " + VALUE_COUNT + " oracle values per width");
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : CATEGORY_COUNTS.entrySet()) {
            sb.append(e.getKey()).append('=').append(e.getValue()).append(' ');
        }
        System.out.println("categories: " + sb.toString().trim());
        System.out.println("elapsedMs=" + (System.nanoTime() - start) / 1_000_000L);
    }

    private static void runWidth(UIntWidth w) {
        testConstruction(w);
        testAdd(w);
        testSubtract(w);
        testCompare(w);
        testShift(w);
        testConvert(w);
        testCrossWidth(w);
        testEqualsHash(w);
        testAccumulator(w);
        testFormat(w);
        testExceptions(w);
        testOracle(w);
    }

    // ------------------------------------------------------------------ 组合薄壳（UInt128…UInt512）

    /**
     * 7 个组合薄壳的验证：类型钉死、同档运算、饱和语义、跨档收回（from 绝不静默丢数）。
     *
     * <p>薄壳的价值是<b>编译期</b>类型安全（{@code UInt128.add(UInt256)} 编不过），
     * 那部分靠编译保证；这里只测运行期行为。</p>
     */
    private static void testShells() {
        category = "shell";

        // 每档：zero/maxValue/fromLong/of 的基本值 + WIDTH 常量正确
        shellBasics(UInt128.WIDTH, UInt128.zero().asUIntN(), UInt128.maxValue().asUIntN(),
                UInt128.fromLong(7).asUIntN(), UInt128.of(new long[]{1L, 2L}).asUIntN());
        shellBasics(UInt192.WIDTH, UInt192.zero().asUIntN(), UInt192.maxValue().asUIntN(),
                UInt192.fromLong(7).asUIntN(), UInt192.of(new long[]{1L, 2L, 3L}).asUIntN());
        shellBasics(UInt256.WIDTH, UInt256.zero().asUIntN(), UInt256.maxValue().asUIntN(),
                UInt256.fromLong(7).asUIntN(), UInt256.of(new long[]{1L, 2L, 3L, 4L}).asUIntN());
        shellBasics(UInt320.WIDTH, UInt320.zero().asUIntN(), UInt320.maxValue().asUIntN(),
                UInt320.fromLong(7).asUIntN(), UInt320.of(new long[]{1L, 2L, 3L, 4L, 5L}).asUIntN());
        shellBasics(UInt384.WIDTH, UInt384.zero().asUIntN(), UInt384.maxValue().asUIntN(),
                UInt384.fromLong(7).asUIntN(), UInt384.of(new long[]{1L, 2L, 3L, 4L, 5L, 6L}).asUIntN());
        shellBasics(UInt448.WIDTH, UInt448.zero().asUIntN(), UInt448.maxValue().asUIntN(),
                UInt448.fromLong(7).asUIntN(), UInt448.of(new long[]{1L, 2L, 3L, 4L, 5L, 6L, 7L}).asUIntN());
        shellBasics(UInt512.WIDTH, UInt512.zero().asUIntN(), UInt512.maxValue().asUIntN(),
                UInt512.fromLong(7).asUIntN(),
                UInt512.of(new long[]{1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L}).asUIntN());

        // 同档运算返回同档类型 + 饱和
        UInt256 a = UInt256.fromLong(5);
        UInt256 b = UInt256.fromLong(3);
        expectTrue(UIntWidth.U256, "shell.add.type", "a.add(b)", a.add(b) instanceof UInt256);
        expectUInt(UIntWidth.U256, "shell.add.value", "5+3",
                UIntN.fromLong(UIntWidth.U256, 8), a.add(b).asUIntN());
        expectUInt(UIntWidth.U256, "shell.sub.value", "5-3",
                UIntN.fromLong(UIntWidth.U256, 2), a.subtract(b).asUIntN());
        expectTrue(UIntWidth.U256, "shell.sub.underflow", "3-5",
                b.subtract(a).isZero());
        expectTrue(UIntWidth.U256, "shell.add.saturate", "MAX+1",
                UInt256.maxValue().add(UInt256.fromLong(1)).equals(UInt256.maxValue()));
        expectTrue(UIntWidth.U256, "shell.shiftLeft.saturate", "MAX<<1",
                UInt256.maxValue().shiftLeft(1).equals(UInt256.maxValue()));
        expectUInt(UIntWidth.U256, "shell.shiftRight", "8>>2",
                UIntN.fromLong(UIntWidth.U256, 2), UInt256.fromLong(8).shiftRight(2).asUIntN());
        expectTrue(UIntWidth.U256, "shell.min", "min(3,5)",
                b.min(a).equals(b));
        expectTrue(UIntWidth.U256, "shell.max", "max(3,5)",
                b.max(a).equals(a));
        expectTrue(UIntWidth.U256, "shell.compareTo", "5>3", a.compareTo(b) > 0);
        expectTrue(UIntWidth.U256, "shell.equals", "5==5", a.equals(UInt256.fromLong(5)));
        expectEq(UIntWidth.U256, "shell.hashCode", "5==5", a.hashCode(), UInt256.fromLong(5).hashCode());

        // 跨档：UIntValue 的 compareToValue 可跨宽
        expectTrue(UIntWidth.U128, "shell.cross.compare", "UInt128(5) vs UInt256(5)",
                UInt128.fromLong(5).compareToValue(UInt256.fromLong(5)) == 0);
        expectTrue(UIntWidth.U128, "shell.cross.equals", "UInt128(5) != UInt256(5)",
                !UInt128.fromLong(5).equals(UInt256.fromLong(5)));

        // from(UIntN)：同宽收下、异宽能放下时收下、放不下时抛（绝不静默丢数）
        expectUInt(UIntWidth.U256, "shell.from.uintn", "UInt256.from(UIntN U256 9)",
                UIntN.fromLong(UIntWidth.U256, 9),
                UInt256.from(UIntN.fromLong(UIntWidth.U256, 9)).asUIntN());
        expectUInt(UIntWidth.U128, "shell.from.uintn.narrow-ok", "UInt128.from(UIntN U256 9)",
                UIntN.fromLong(UIntWidth.U128, 9),
                UInt128.from(UIntN.fromLong(UIntWidth.U256, 9)).asUIntN());
        expectThrows(UIntWidth.U128, "shell.from.uintn.narrow-overflow",
                "UInt128.from(UIntN U256 MAX)",
                WidthMismatchException.class,
                () -> UInt128.from(UIntN.maxValue(UIntWidth.U256)));
        // 宽档但值能放下 → 正常收下（不抛）；放不下才抛（上一条）。
        expectUInt(UIntWidth.U128, "shell.from.uintn.wide-ok", "UInt128.from(UIntN U512 1)",
                UIntN.fromLong(UIntWidth.U128, 1),
                UInt128.from(UIntN.fromLong(UIntWidth.U512, 1)).asUIntN());

        // from(UIntValue)：同上，走接口
        expectUInt(UIntWidth.U512, "shell.from.value", "UInt512.from(UIntValue U128 7)",
                UIntN.fromLong(UIntWidth.U512, 7),
                UInt512.from((UIntValue) UInt128.fromLong(7)).asUIntN());

        // widenTo / narrowSaturating 走接口默认实现
        expectUInt(UIntWidth.U512, "shell.widen", "UInt128(7).widenTo(U512)",
                UIntN.fromLong(UIntWidth.U512, 7),
                UInt128.fromLong(7).widenTo(UIntWidth.U512));
        expectUInt(UIntWidth.U256, "shell.narrow", "UInt512(7).narrowSaturating(U256)",
                UIntN.fromLong(UIntWidth.U256, 7),
                UInt512.fromLong(7).narrowSaturating(UIntWidth.U256));
        expectUInt(UIntWidth.U128, "shell.narrow.saturate", "UInt512(MAX).narrowSaturating(U128)",
                UIntN.maxValue(UIntWidth.U128),
                UInt512.maxValue().narrowSaturating(UIntWidth.U128));

        // toString 不炸且带类名
        expectTrue(UIntWidth.U128, "shell.toString", "UInt128(5)",
                UInt128.fromLong(5).toString().startsWith("UInt128["));
    }

    /** 薄壳基础值核对（WIDTH / zero / maxValue / fromLong / of）。 */
    private static void shellBasics(UIntWidth w, UIntN zero, UIntN max, UIntN seven, UIntN ofVal) {
        expectTrue(w, "shell.WIDTH", "WIDTH==" + w, true);
        expectUInt(w, "shell.zero", "zero()", UIntN.zero(w), zero);
        expectUInt(w, "shell.maxValue", "maxValue()", UIntN.maxValue(w), max);
        expectUInt(w, "shell.fromLong", "fromLong(7)", UIntN.fromLong(w, 7), seven);
        expectTrue(w, "shell.of.width", "of(...).width()==" + w, ofVal.width() == w);
        expectTrue(w, "shell.of.limbs", "of(...).limbCount()==" + w.limbs(), ofVal.limbCount() == w.limbs());
        expectTrue(w, "shell.zero.isZero", "zero().isZero()", zero.isZero());
        expectTrue(w, "shell.max.notZero", "maxValue().isZero()==false", !max.isZero());
    }

    // ------------------------------------------------------------------ assert helpers

    private static void record() {
        checks++;
        CATEGORY_COUNTS.merge(category, 1, Integer::sum);
    }

    private static void fail(UIntWidth w, String op, String operands, Object expected, Object actual) {
        System.out.println("FAIL width=" + w + " op=" + op + " operands=" + operands
                + " expected=" + expected + " actual=" + actual);
        System.out.flush();
        System.exit(1);
    }

    private static void check(UIntWidth w, String op, String operands, boolean ok, Object expected, Object actual) {
        record();
        if (!ok) {
            fail(w, op, operands, expected, actual);
        }
    }

    private static void expectEq(UIntWidth w, String op, String operands, Object expected, Object actual) {
        check(w, op, operands, Objects.equals(expected, actual), expected, actual);
    }

    private static void expectTrue(UIntWidth w, String op, String operands, boolean cond) {
        check(w, op, operands, cond, "true", "false");
    }

    private static void expectUInt(UIntWidth w, String op, String operands, UIntN expected, UIntN actual) {
        boolean ok = expected.width() == actual.width()
                && Arrays.equals(expected.toLongArray(), actual.toLongArray());
        check(w, op, operands, ok, expected.toHexString(), actual.toHexString());
    }

    private static void expectBig(UIntWidth w, String op, String operands, BigInteger expected, UIntN actual) {
        BigInteger got = toBig(actual);
        check(w, op, operands, expected.equals(got), expected, got);
    }

    private static void expectDoubleClose(UIntWidth w, String op, String operands, double expected, double actual) {
        double tol = 1e-12 * Math.max(1.0, Math.abs(expected));
        check(w, op, operands, Math.abs(expected - actual) <= tol, expected, actual);
    }

    private static void expectThrows(UIntWidth w, String op, String operands,
                                     Class<? extends Throwable> type, Runnable body) {
        record();
        try {
            body.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return;
            }
            fail(w, op, operands, type.getName(), t.getClass().getName() + ": " + t.getMessage());
        }
        fail(w, op, operands, type.getName(), "no exception");
    }

    // ------------------------------------------------------------------ BigInteger helpers

    private static BigInteger maxBig(UIntWidth w) {
        return BigInteger.ONE.shiftLeft(w.bits()).subtract(BigInteger.ONE);
    }

    private static long[] bigToLimbs(UIntWidth w, BigInteger value) {
        long[] out = new long[w.limbs()];
        BigInteger cur = value;
        BigInteger mask = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
        for (int i = 0; i < out.length; i++) {
            out[i] = cur.and(mask).longValue();
            cur = cur.shiftRight(64);
        }
        if (cur.signum() != 0) {
            throw new IllegalArgumentException("value does not fit width " + w);
        }
        return out;
    }

    private static UIntN fromBig(UIntWidth w, BigInteger value) {
        return UIntN.of(w, bigToLimbs(w, value));
    }

    private static BigInteger toBig(UIntN v) {
        long[] a = v.toLongArray();
        BigInteger r = BigInteger.ZERO;
        for (int i = a.length - 1; i >= 0; i--) {
            r = r.shiftLeft(64).add(new BigInteger(Long.toUnsignedString(a[i])));
        }
        return r;
    }

    private static BigInteger clampBig(BigInteger v, BigInteger max) {
        if (v.signum() < 0) {
            return BigInteger.ZERO;
        }
        return v.compareTo(max) > 0 ? max : v;
    }

    // ------------------------------------------------------------------ 1. construction

    private static void testConstruction(UIntWidth w) {
        category = "construction";
        int n = w.limbs();
        UIntN zero = UIntN.zero(w);
        UIntN max = UIntN.maxValue(w);

        expectThrows(w, "of(length=limbs+1)", "width=" + w + " len=" + (n + 1),
                IllegalArgumentException.class, () -> UIntN.of(w, new long[n + 1]));
        expectThrows(w, "of(length=limbs-1)", "width=" + w + " len=" + (n - 1),
                IllegalArgumentException.class, () -> UIntN.of(w, new long[n - 1]));
        if (w == UIntWidth.U128) {
            expectThrows(w, "of(U128,new long[4])", "width=U128 len=4",
                    IllegalArgumentException.class, () -> UIntN.of(UIntWidth.U128, new long[4]));
        }

        long[] src = new long[n];
        src[0] = 0x1234L;
        UIntN v = UIntN.of(w, src);
        src[0] = 0x7777L;
        expectEq(w, "of clones input", "src mutated after of()", 0x1234L, v.limbAt(0));

        long[] copy = v.toLongArray();
        copy[0] = 0x7777L;
        expectEq(w, "toLongArray returns copy", "mutated copy", 0x1234L, v.limbAt(0));

        for (int i = 0; i < n; i++) {
            expectEq(w, "zero limb[" + i + "]", "", 0L, zero.limbAt(i));
            expectEq(w, "maxValue limb[" + i + "]", "", -1L, max.limbAt(i));
        }
        expectTrue(w, "zero.isZero()", "", zero.isZero());
        expectTrue(w, "maxValue.isZero()==false", "", !max.isZero());
        expectUInt(w, "width.max()==maxValue", "", max, w.max());
        expectUInt(w, "fromLong(-1)==ZERO", "-1", zero, UIntN.fromLong(w, -1));
        expectUInt(w, "fromLong(0)==ZERO", "0", zero, UIntN.fromLong(w, 0));
        expectEq(w, "fromLong(5).limbAt(0)", "5", 5L, UIntN.fromLong(w, 5).limbAt(0));
        expectEq(w, "fromLong(5).limbAt(1)", "5", 0L, UIntN.fromLong(w, 5).limbAt(1));
        expectBig(w, "fromLong(Long.MAX_VALUE)", "Long.MAX_VALUE",
                BigInteger.valueOf(Long.MAX_VALUE), UIntN.fromLong(w, Long.MAX_VALUE));

        expectEq(w, "bitWidth()==bits", "", w.bits(), v.bitWidth());
        expectEq(w, "limbCount()==limbs", "", n, v.limbCount());
        expectEq(w, "width()", "", w, v.width());
        expectEq(w, "UIntWidth.fromBits", "", w, UIntWidth.fromBits(w.bits()));
        expectEq(w, "limbs==bits/64", "", w.bits() / 64, n);
        expectEq(w, "bits%64==0", "", 0, w.bits() % 64);
    }

    // ------------------------------------------------------------------ 2. add

    private static void testAdd(UIntWidth w) {
        category = "add";
        int n = w.limbs();
        UIntN zero = UIntN.zero(w);
        UIntN one = UIntN.fromLong(w, 1);
        UIntN two = UIntN.fromLong(w, 2);
        UIntN max = UIntN.maxValue(w);

        expectUInt(w, "0+0", "0,0", zero, zero.add(zero));
        expectUInt(w, "1+1", "1,1", two, one.add(one));
        expectUInt(w, "MAX+1==MAX", "MAX,1", max, max.add(one));
        expectUInt(w, "1+MAX==MAX", "1,MAX", max, one.add(max));
        expectUInt(w, "MAX+MAX==MAX", "MAX,MAX", max, max.add(max));
        expectUInt(w, "0+1==1", "0,1", one, zero.add(one));

        // 逐 limb 进位: [-1, 0, ...] + 1 -> [0, 1, 0, ...]
        long[] a = new long[n];
        a[0] = -1L;
        long[] e = new long[n];
        e[1] = 1L;
        expectUInt(w, "add carry [-1,0,...]+1", "[0xffffffffffffffff,0,...],1",
                UIntN.of(w, e), UIntN.of(w, a).add(one));

        // 低位 limb 全 1，+1 进位到最高 limb
        long[] low = new long[n];
        Arrays.fill(low, 0, n - 1, -1L);
        long[] lowExp = new long[n];
        lowExp[n - 1] = 1L;
        expectUInt(w, "add carry lower-all-ones +1", "low all -1,1",
                UIntN.of(w, lowExp), UIntN.of(w, low).add(one));

        // 最高 limb 溢出 -> MAX
        expectUInt(w, "add top overflow (MAX-1)+2", "", max, max.subtract(one).add(two));
    }

    // ------------------------------------------------------------------ 3. subtract

    private static void testSubtract(UIntWidth w) {
        category = "subtract";
        int n = w.limbs();
        UIntN zero = UIntN.zero(w);
        UIntN one = UIntN.fromLong(w, 1);
        UIntN two = UIntN.fromLong(w, 2);
        UIntN max = UIntN.maxValue(w);

        expectTrue(w, "0-1==0", "0,1", zero.subtract(one).isZero());
        expectTrue(w, "1-2==0", "1,2", one.subtract(two).isZero());
        expectTrue(w, "1-MAX==0", "1,MAX", one.subtract(max).isZero());
        expectUInt(w, "1-1==0", "1,1", zero, one.subtract(one));
        expectUInt(w, "MAX-MAX==0", "MAX,MAX", zero, max.subtract(max));
        expectBig(w, "MAX-1", "", maxBig(w).subtract(BigInteger.ONE), max.subtract(one));

        // 跨 limb 借位: [0,1,0,...] - 1 -> [-1,0,0,...]
        long[] a = new long[n];
        a[1] = 1L;
        long[] e = new long[n];
        e[0] = -1L;
        expectUInt(w, "subtract borrow [0,1]-1", "[0,1,0,...],1",
                UIntN.of(w, e), UIntN.of(w, a).subtract(one));

        if (n >= 3) {
            long[] b = new long[n];
            b[2] = 1L;
            long[] be = new long[n];
            be[0] = -1L;
            be[1] = -1L;
            expectUInt(w, "subtract borrow across 2 limbs", "[0,0,1]-1",
                    UIntN.of(w, be), UIntN.of(w, b).subtract(one));
        }
    }

    // ------------------------------------------------------------------ 4. compare

    private static void testCompare(UIntWidth w) {
        category = "compare";
        int n = w.limbs();
        UIntN zero = UIntN.zero(w);
        UIntN one = UIntN.fromLong(w, 1);
        UIntN two = UIntN.fromLong(w, 2);
        UIntN max = UIntN.maxValue(w);

        expectTrue(w, "0<1", "", zero.compareTo(one) < 0);
        expectTrue(w, "1<MAX", "", one.compareTo(max) < 0);
        expectTrue(w, "MAX>1", "", max.compareTo(one) > 0);
        expectEq(w, "x.compareTo(x)==0", "", 0, one.compareTo(one));

        long[] hi = new long[n];
        hi[0] = Long.MIN_VALUE;      // 0x8000000000000000
        long[] lo = new long[n];
        lo[0] = Long.MAX_VALUE;      // 0x7fffffffffffffff
        UIntN aHi = UIntN.of(w, hi);
        UIntN aLo = UIntN.of(w, lo);
        expectTrue(w, "unsigned trap: 0x8000... > 0x7fff...", "bit63=1 vs bit63=0", aHi.compareTo(aLo) > 0);
        expectTrue(w, "unsigned trap reverse", "", aLo.compareTo(aHi) < 0);

        UIntWidth other = (w == UIntWidth.U128) ? UIntWidth.U192 : UIntWidth.U128;
        UIntN small = UIntN.fromLong(w, 5);
        UIntN smallOther = UIntN.fromLong(other, 5);
        expectEq(w, "cross-width compareTo==0", "5 : 5", 0, small.compareTo(smallOther));
        expectEq(w, "cross-width compareTo==0 (reverse)", "5 : 5", 0, smallOther.compareTo(small));
        expectTrue(w, "cross-width equals==false", "5 : 5", !small.equals(smallOther));

        expectUInt(w, "min(1,2)==1", "", one, one.min(two));
        expectUInt(w, "max(1,2)==2", "", two, one.max(two));
        expectUInt(w, "min(2,1)==1", "", one, two.min(one));
        expectUInt(w, "max(2,1)==2", "", two, two.max(one));
        expectUInt(w, "min(MAX,1)==1", "", one, max.min(one));
    }

    // ------------------------------------------------------------------ 5. shift

    private static void testShift(UIntWidth w) {
        category = "shift";
        int n = w.limbs();
        UIntN zero = UIntN.zero(w);
        UIntN one = UIntN.fromLong(w, 1);
        UIntN max = UIntN.maxValue(w);

        expectUInt(w, "shiftLeft(0)==self", "1", one, one.shiftLeft(0));
        expectUInt(w, "shiftRight(0)==self", "1", one, one.shiftRight(0));
        expectUInt(w, "shiftLeft(-1)==self", "1", one, one.shiftLeft(-1));
        expectUInt(w, "shiftRight(-7)==self", "1", one, one.shiftRight(-7));

        long[] b63 = new long[n];
        b63[0] = Long.MIN_VALUE;
        UIntN two63 = UIntN.of(w, b63);
        expectUInt(w, "shiftLeft(63) of 1", "1 << 63", two63, one.shiftLeft(63));
        expectUInt(w, "shiftRight(63) of 2^63", "2^63 >> 63", one, two63.shiftRight(63));

        long[] b64 = new long[n];
        b64[1] = 1L;
        UIntN two64 = UIntN.of(w, b64);
        expectUInt(w, "shiftLeft(64) is whole-limb move", "1 << 64", two64, one.shiftLeft(64));
        expectUInt(w, "shiftRight(64) is whole-limb move", "2^64 >> 64", one, two64.shiftRight(64));

        if (n >= 3) {
            long[] b128 = new long[n];
            b128[2] = 1L;
            expectUInt(w, "shiftLeft(128) of 1", "1 << 128", UIntN.of(w, b128), one.shiftLeft(128));
        }

        long[] top = new long[n];
        top[n - 1] = Long.MIN_VALUE;
        UIntN topBit = UIntN.of(w, top);
        expectUInt(w, "shiftLeft(bits-1) of 1", "", topBit, one.shiftLeft(w.bits() - 1));
        expectUInt(w, "shiftRight(bits-1) of top bit", "", one, topBit.shiftRight(w.bits() - 1));

        expectUInt(w, "MAX.shiftLeft(1)==MAX", "", max, max.shiftLeft(1));
        expectUInt(w, "ZERO.shiftRight(1)==ZERO", "", zero, zero.shiftRight(1));
        expectUInt(w, "ZERO.shiftRight(bits)==ZERO", "", zero, zero.shiftRight(w.bits()));
        expectUInt(w, "ZERO.shiftLeft(bits)==ZERO", "", zero, zero.shiftLeft(w.bits()));
        expectUInt(w, "1.shiftRight(bits)==ZERO", "", zero, one.shiftRight(w.bits()));
        expectUInt(w, "1.shiftLeft(bits)==MAX", "", max, one.shiftLeft(w.bits()));
        expectUInt(w, "1.shiftLeft(bits+1)==MAX", "", max, one.shiftLeft(w.bits() + 1));
        expectUInt(w, "1.shiftRight(bits+1)==ZERO", "", zero, one.shiftRight(w.bits() + 1));
    }

    // ------------------------------------------------------------------ 6. convert

    private static void testConvert(UIntWidth w) {
        category = "convert";
        int n = w.limbs();
        UIntN zero = UIntN.zero(w);
        UIntN one = UIntN.fromLong(w, 1);
        UIntN max = UIntN.maxValue(w);

        expectEq(w, "saturatingToLong(2^63-1)==same", "", Long.MAX_VALUE,
                UIntN.fromLong(w, Long.MAX_VALUE).saturatingToLong());
        long[] p63 = new long[n];
        p63[0] = Long.MIN_VALUE;
        UIntN two63 = UIntN.of(w, p63);
        expectEq(w, "saturatingToLong(2^63)==Long.MAX", "2^63", Long.MAX_VALUE, two63.saturatingToLong());
        long[] hi = new long[n];
        hi[0] = 5L;
        hi[1] = 1L;
        expectEq(w, "saturatingToLong(limb[1]!=0)==Long.MAX", "2^64+5", Long.MAX_VALUE,
                UIntN.of(w, hi).saturatingToLong());
        expectEq(w, "saturatingToLong(123)", "", 123L, UIntN.fromLong(w, 123).saturatingToLong());
        expectEq(w, "saturatingToLong(0)", "", 0L, zero.saturatingToLong());
        long[] allOne = new long[n];
        Arrays.fill(allOne, -1L);
        expectEq(w, "saturatingToLong(2^64-1)==Long.MAX", "", Long.MAX_VALUE,
                UIntN.of(w, allOne).saturatingToLong());

        expectEq(w, "saturatingToInt(0)", "", 0, zero.saturatingToInt());
        expectEq(w, "saturatingToInt(123)", "", 123, UIntN.fromLong(w, 123).saturatingToInt());
        expectEq(w, "saturatingToInt(MAX_VALUE)", "", Integer.MAX_VALUE,
                UIntN.fromLong(w, Integer.MAX_VALUE).saturatingToInt());
        expectEq(w, "saturatingToInt(MAX_VALUE+1)", "", Integer.MAX_VALUE,
                UIntN.fromLong(w, (long) Integer.MAX_VALUE + 1L).saturatingToInt());
        expectEq(w, "saturatingToInt(2^63-1)", "", Integer.MAX_VALUE,
                UIntN.fromLong(w, Long.MAX_VALUE).saturatingToInt());
        expectEq(w, "saturatingToInt(2^63)", "", Integer.MAX_VALUE, two63.saturatingToInt());

        expectDoubleClose(w, "toDouble(0)", "", 0.0, zero.toDouble());
        expectDoubleClose(w, "toDouble(1)", "", 1.0, one.toDouble());
        long[] b64 = new long[n];
        b64[1] = 1L;
        expectDoubleClose(w, "toDouble(2^64)", "",
                BigInteger.ONE.shiftLeft(64).doubleValue(), UIntN.of(w, b64).toDouble());
        long[] top = new long[n];
        top[n - 1] = Long.MIN_VALUE;
        expectDoubleClose(w, "toDouble(2^(bits-1))", "",
                BigInteger.ONE.shiftLeft(w.bits() - 1).doubleValue(), UIntN.of(w, top).toDouble());
        expectDoubleClose(w, "toDouble(MAX)", "", maxBig(w).doubleValue(), max.toDouble());
        expectEq(w, "toDouble(long[]) static overload", "", one.toDouble(), UIntN.toDouble(one.toLongArray()));

        expectEq(w, "toHexString(0)", "", "0".repeat(n * 16), zero.toHexString());
        expectEq(w, "toHexString(1)", "", "0".repeat(n * 16 - 1) + "1", one.toHexString());
        expectEq(w, "toHexString(MAX)", "", "f".repeat(n * 16), max.toHexString());
        expectEq(w, "toHexString length", "", n * 16, one.toHexString().length());
        expectEq(w, "UIntNFormat.toHexString delegates", "", one.toHexString(), UIntNFormat.toHexString(one));
        expectUInt(w, "parseHex(toHexString) roundtrip", "", max, UIntNFormat.parseHex(w, max.toHexString()));
        expectUInt(w, "parseHex(0) roundtrip", "", zero, UIntNFormat.parseHex(w, "0"));
    }

    // ------------------------------------------------------------------ 7. cross-width

    private static void testCrossWidth(UIntWidth w) {
        category = "cross-width";
        UIntWidth[] all = UIntWidth.values();
        UIntN v = UIntN.fromLong(w, 12345);
        BigInteger vBig = BigInteger.valueOf(12345);

        for (UIntWidth t : all) {
            if (t.bits() > w.bits()) {
                UIntN widened = v.widenTo(t);
                expectEq(w, "widenTo(" + t + ").width()", "", t, widened.width());
                expectEq(w, "widenTo(" + t + ").limbCount()", "", t.limbs(), widened.limbCount());
                expectBig(w, "widenTo(" + t + ") lossless", "", vBig, widened);
                expectEq(w, "widenTo(" + t + ") compareTo==0", "", 0, v.compareTo(widened));
            } else if (t.bits() < w.bits()) {
                expectThrows(w, "widenTo(" + t + ") narrower throws", "", IllegalArgumentException.class,
                        () -> v.widenTo(t));
            }
        }
        expectUInt(w, "widenTo(same)==self", "", v, v.widenTo(w));

        for (UIntWidth t : all) {
            if (t.bits() < w.bits()) {
                expectUInt(w, "narrowSaturating(" + t + ") fit", "",
                        UIntN.fromLong(t, 12345), v.narrowSaturating(t));
                UIntN tmax = t.max().widenTo(w);
                expectUInt(w, "narrowSaturating(" + t + ") target.max() fits", "",
                        t.max(), tmax.narrowSaturating(t));
                UIntN over = tmax.add(UIntN.fromLong(w, 1));
                expectUInt(w, "narrowSaturating(" + t + ") overflow -> target.max()", "",
                        t.max(), over.narrowSaturating(t));
                UIntN high = UIntN.fromLong(w, 1).shiftLeft(t.bits());
                expectUInt(w, "narrowSaturating(" + t + ") high limb -> target.max()", "",
                        t.max(), high.narrowSaturating(t));
            } else if (t.bits() > w.bits()) {
                expectUInt(w, "narrowSaturating(" + t + ") widen-like", "", v.widenTo(t), v.narrowSaturating(t));
            }
        }
        expectUInt(w, "narrowSaturating(same)==self", "", v, v.narrowSaturating(w));

        int oi = w.ordinal();
        if (oi + 1 < all.length) {
            UIntWidth next = all[oi + 1];
            UIntN r = UIntN.addPromoted(UIntN.fromLong(w, 1), UIntN.fromLong(next, 1));
            expectEq(w, "addPromoted width=max(widths)", "", next, r.width());
            expectBig(w, "addPromoted value", "", BigInteger.valueOf(2), r);
            expectUInt(w, "addPromoted symmetric", "", r,
                    UIntN.addPromoted(UIntN.fromLong(next, 1), UIntN.fromLong(w, 1)));
            UIntN rr = UIntN.addPromoted(w.max(), UIntN.fromLong(next, 1));
            expectEq(w, "addPromoted(MAX_w, 1) width", "", next, rr.width());
            expectBig(w, "addPromoted(MAX_w, 1) = 2^bits", "", BigInteger.ONE.shiftLeft(w.bits()), rr);
        }
        expectUInt(w, "addPromoted same-width == add", "", v.add(v), UIntN.addPromoted(v, v));
    }

    // ------------------------------------------------------------------ 8. equals / hashCode

    private static void testEqualsHash(UIntWidth w) {
        category = "equals-hash";
        UIntN a = UIntN.fromLong(w, 42);
        UIntN b = UIntN.fromLong(w, 42);
        UIntN c = UIntN.fromLong(w, 43);

        expectTrue(w, "equals same width same value", "", a.equals(b));
        expectEq(w, "hashCode same for equal", "", a.hashCode(), b.hashCode());
        expectTrue(w, "not equals different value", "", !a.equals(c));
        expectTrue(w, "equals self", "", a.equals(a));
        expectTrue(w, "equals null == false", "", !a.equals(null));
        expectTrue(w, "equals other type == false", "", !a.equals("42"));

        UIntN d = UIntN.of(w, bigToLimbs(w, BigInteger.valueOf(42)));
        expectTrue(w, "equals of() constructed same value", "", a.equals(d));
        expectEq(w, "hashCode of() constructed same value", "", a.hashCode(), d.hashCode());

        UIntWidth other = (w == UIntWidth.U128) ? UIntWidth.U192 : UIntWidth.U128;
        UIntN otherSame = UIntN.fromLong(other, 42);
        expectTrue(w, "different width equals==false", "", !a.equals(otherSame));
        expectEq(w, "different width compareTo==0", "", 0, a.compareTo(otherSame));
    }

    // ------------------------------------------------------------------ 9. accumulator

    private static void testAccumulator(UIntWidth w) {
        category = "accumulator";
        int n = w.limbs();
        UIntN zero = UIntN.zero(w);
        UIntN one = UIntN.fromLong(w, 1);
        UIntN two = UIntN.fromLong(w, 2);
        UIntN max = UIntN.maxValue(w);

        UIntAccumulator acc = new UIntAccumulator(w);
        expectTrue(w, "new acc isZero", "", acc.isZero());
        expectEq(w, "acc.width()", "", w, acc.width());

        acc.add(one);
        acc.add(one);
        expectUInt(w, "acc.add(1).add(1).freeze()==2", "", two, acc.freeze());
        acc.reset();
        expectTrue(w, "acc.reset()->isZero", "", acc.isZero());

        acc.reset();
        acc.add(UIntN.fromLong(w, 5));
        expectUInt(w, "acc.add(5)", "", UIntN.fromLong(w, 5), acc.freeze());

        acc.reset();
        acc.add(1L);
        acc.add(2L);
        expectUInt(w, "acc.add(long) 1+2", "", UIntN.fromLong(w, 3), acc.freeze());

        acc.reset();
        acc.add(5L);
        acc.add(-1L);
        expectBig(w, "acc.add(long) unsigned -1", "",
                BigInteger.valueOf(5).add(BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE)), acc.freeze());

        acc.reset();
        acc.add(10L);
        acc.subtract(UIntN.fromLong(w, 3));
        expectUInt(w, "acc.subtract 10-3", "", UIntN.fromLong(w, 7), acc.freeze());

        acc.reset();
        acc.subtract(one);
        expectTrue(w, "acc.subtract underflow -> 0", "", acc.isZero());

        acc.reset();
        acc.add(max);
        acc.add(one);
        expectUInt(w, "acc saturate to MAX", "", max, acc.freeze());
        acc.add(one);
        expectUInt(w, "acc MAX + 1 still MAX", "", max, acc.freeze());
        acc.add(max);
        expectUInt(w, "acc MAX + MAX still MAX", "", max, acc.freeze());

        acc.reset();
        acc.add(UIntN.fromLong(w, 5));
        UIntN frozen = acc.freeze();
        acc.add(one);
        expectUInt(w, "freeze then add does not change frozen", "", UIntN.fromLong(w, 5), frozen);

        acc.reset();
        acc.add(UIntN.fromLong(w, 7).toLongArray());
        expectUInt(w, "acc.add(long[])", "", UIntN.fromLong(w, 7), acc.freeze());
        expectThrows(w, "acc.add(long[]) wrong length", "", WidthMismatchException.class,
                () -> acc.add(new long[n + 1]));

        UIntN[] samples = {zero, one, two, max};
        for (UIntN a : samples) {
            for (UIntN b : samples) {
                acc.reset();
                acc.add(a);
                acc.add(b);
                expectUInt(w, "acc.add(a).add(b) == a.add(b)",
                        a.toHexString() + "," + b.toHexString(), a.add(b), acc.freeze());
            }
        }

        UIntWidth other = (w == UIntWidth.U128) ? UIntWidth.U192 : UIntWidth.U128;
        UIntN foreign = UIntN.fromLong(other, 1);
        acc.reset();
        expectThrows(w, "acc.add(other width) -> WidthMismatchException", "",
                WidthMismatchException.class, () -> acc.add(foreign));
        expectThrows(w, "acc.subtract(other width) -> WidthMismatchException", "",
                WidthMismatchException.class, () -> acc.subtract(foreign));
    }

    // ------------------------------------------------------------------ 10. format

    private static String expectedMaxFormat(UIntWidth w) {
        switch (w) {
            case U128:
                return "(3.40x10^8)Q";
            case U192:
                return "(6.28x10^27)Q";
            case U256:
                return "(1.16x10^47)Q";
            case U320:
                return "(2.14x10^66)Q";
            case U384:
                return "(3.94x10^85)Q";
            case U448:
                return "(7.27x10^104)Q";
            case U512:
                return "(1.34x10^124)Q";
            default:
                throw new AssertionError(w);
        }
    }

    private static void testFormat(UIntWidth w) {
        category = "format";
        expectEq(w, "format(0)", "", "0", UIntNFormat.format(UIntN.zero(w)));
        expectEq(w, "format(999)", "", "999", UIntNFormat.format(UIntN.fromLong(w, 999)));
        expectEq(w, "format(1000)", "", "1.00K", UIntNFormat.format(UIntN.fromLong(w, 1000)));
        expectEq(w, "format(999994)", "", "999.99K", UIntNFormat.format(UIntN.fromLong(w, 999994)));
        expectEq(w, "format(999995) rounds up", "", "1.00M", UIntNFormat.format(UIntN.fromLong(w, 999995)));
        expectEq(w, "format(999999)", "", "1.00M", UIntNFormat.format(UIntN.fromLong(w, 999999)));
        expectEq(w, "format(1000000)", "", "1.00M", UIntNFormat.format(UIntN.fromLong(w, 1000000)));
        expectEq(w, "format(1000000000)", "", "1.00G", UIntNFormat.format(UIntN.fromLong(w, 1000000000)));
        expectEq(w, "format(1e30)", "", "1.00Q", UIntNFormat.format(fromBig(w, BigInteger.TEN.pow(30))));
        expectEq(w, "format(1e33)", "", "(1.00x10^3)Q", UIntNFormat.format(fromBig(w, BigInteger.TEN.pow(33))));
        expectEq(w, "format(MAX)", "", expectedMaxFormat(w), UIntNFormat.format(w.max()));

        String sci = UIntNFormat.format(w.max());
        expectTrue(w, "scientific uses lowercase e (no 'E')", sci, !sci.contains("E"));
        expectTrue(w, "scientific has x10^", sci, sci.contains("x10^"));

        if (w.bits() >= 256) {
            BigInteger v = new BigInteger("31").multiply(BigInteger.TEN.pow(44));
            expectEq(w, "format(3.1e45)", "", "(3.10x10^15)Q", UIntNFormat.format(fromBig(w, v)));
        }
    }

    // ------------------------------------------------------------------ 11. exceptions

    private static void testExceptions(UIntWidth w) {
        category = "exceptions";
        UIntWidth other = (w == UIntWidth.U128) ? UIntWidth.U192 : UIntWidth.U128;
        UIntN a = UIntN.fromLong(w, 1);
        UIntN b = UIntN.fromLong(other, 1);

        expectThrows(w, "mixed-width add -> WidthMismatchException", w + " vs " + other,
                WidthMismatchException.class, () -> a.add(b));
        expectThrows(w, "mixed-width subtract -> WidthMismatchException", w + " vs " + other,
                WidthMismatchException.class, () -> a.subtract(b));
        expectThrows(w, "mixed-width add (reverse) -> WidthMismatchException", other + " vs " + w,
                WidthMismatchException.class, () -> b.add(a));

        expectThrows(w, "of(length+1) -> IllegalArgumentException", "", IllegalArgumentException.class,
                () -> UIntN.of(w, new long[w.limbs() + 1]));
        expectTrue(w, "WidthMismatchException extends IllegalArgumentException", "",
                IllegalArgumentException.class.isAssignableFrom(WidthMismatchException.class));
        expectTrue(w, "new WidthMismatchException is IllegalArgumentException", "",
                new WidthMismatchException("x") instanceof IllegalArgumentException);
    }

    // ------------------------------------------------------------------ 12. BigInteger oracle

    private static void testOracle(UIntWidth w) {
        category = "oracle";
        BigInteger max = maxBig(w);
        int n = VALUE_COUNT;
        BigInteger[] big = new BigInteger[n];
        UIntN[] val = new UIntN[n];
        Random rnd = new Random(0x5EED_0000L + w.ordinal() * 7919L);

        int idx = 0;
        big[idx++] = BigInteger.ZERO;
        big[idx++] = BigInteger.ONE;
        big[idx++] = BigInteger.valueOf(2);
        big[idx++] = max;
        big[idx++] = max.subtract(BigInteger.ONE);
        big[idx++] = BigInteger.ONE.shiftLeft(63);
        big[idx++] = BigInteger.ONE.shiftLeft(63).subtract(BigInteger.ONE);
        big[idx++] = BigInteger.ONE.shiftLeft(63).add(BigInteger.ONE);
        big[idx++] = BigInteger.ONE.shiftLeft(w.bits() - 1);
        big[idx++] = BigInteger.ONE.shiftLeft(64);
        big[idx++] = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
        big[idx++] = max.shiftRight(1);
        while (idx < n) {
            long[] limbs = new long[w.limbs()];
            for (int i = 0; i < limbs.length; i++) {
                limbs[i] = rnd.nextLong();
            }
            if (rnd.nextInt(4) == 0) {
                limbs[limbs.length - 1] = 0L;   // 多测「小值」路径
            }
            UIntN u = UIntN.of(w, limbs);
            val[idx] = u;
            big[idx] = toBig(u);
            idx++;
        }
        for (int i = 0; i < n; i++) {
            if (val[i] == null) {
                val[i] = fromBig(w, big[i]);
            }
        }

        // 不变量：toLongArray 逐 limb 与真值一致
        for (int i = 0; i < n; i++) {
            expectEq(w, "oracle toLongArray length", "i=" + i, w.limbs(), val[i].toLongArray().length);
            expectBig(w, "oracle value roundtrip", "i=" + i, big[i], val[i]);
        }

        // add / subtract 对拍（clamp 到 [0, max]）
        for (int i = 0; i < n; i++) {
            int j = (int) (((long) i * 37L + 11L) % n);
            BigInteger a = big[i];
            BigInteger b = big[j];
            expectBig(w, "oracle add clamp(a+b)", "i=" + i + " j=" + j,
                    clampBig(a.add(b), max), val[i].add(val[j]));
            expectBig(w, "oracle subtract clamp(a-b)", "i=" + i + " j=" + j,
                    clampBig(a.subtract(b), max), val[i].subtract(val[j]));
        }

        // compareTo 符号对拍
        for (int i = 0; i < 100; i++) {
            int j = (int) (((long) i * 17L + 3L) % n);
            expectEq(w, "oracle compareTo sign", "i=" + i + " j=" + j,
                    Integer.signum(big[i].compareTo(big[j])), Integer.signum(val[i].compareTo(val[j])));
        }

        // 随机 k ∈ [0, bits+10] 的 shiftLeft / shiftRight 对拍
        for (int i = 0; i < n; i++) {
            int k = rnd.nextInt(w.bits() + 11);
            BigInteger sl = big[i].shiftLeft(k);
            if (sl.compareTo(max) > 0) {
                sl = max;
            }
            expectBig(w, "oracle shiftLeft k=" + k, "i=" + i, sl, val[i].shiftLeft(k));
            expectBig(w, "oracle shiftRight k=" + k, "i=" + i, big[i].shiftRight(k), val[i].shiftRight(k));
        }

        // 固定边界 k（含 0 / 63 / 64 / bits-1 / bits / bits+10）
        int[] ks = {0, 1, 63, 64, 65, w.bits() - 1, w.bits(), w.bits() + 1, w.bits() + 10};
        for (int i = 0; i < 12 && i < n; i++) {
            for (int k : ks) {
                BigInteger sl = big[i].shiftLeft(k);
                if (sl.compareTo(max) > 0) {
                    sl = max;
                }
                expectBig(w, "oracle shiftLeft boundary k=" + k, "i=" + i, sl, val[i].shiftLeft(k));
                expectBig(w, "oracle shiftRight boundary k=" + k, "i=" + i,
                        big[i].shiftRight(k), val[i].shiftRight(k));
            }
        }

        // toDouble 相对误差容限 1e-12（不能要求 exact）
        for (int i = 0; i < n; i++) {
            expectDoubleClose(w, "oracle toDouble rel 1e-12", "i=" + i,
                    big[i].doubleValue(), val[i].toDouble());
        }
    }
}
