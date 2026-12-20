package com.tqls.biguint.serde;

import com.tqls.biguint.UIntN;
import com.tqls.biguint.UIntWidth;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * UIntN 的 NBT LongArray 读写（小端 limb 原样搬运）。
 */
public final class UIntSerde {

    private static final Logger LOGGER = LoggerFactory.getLogger("StarPlan/BigUint");

    private UIntSerde() {
    }

    /** tag.putLongArray(key, limbs) 原样写。 */
    public static void write(CompoundTag tag, String key, UIntN value) {
        tag.putLongArray(key, value.toLongArray());
    }

    /**
     * 短 → 高位补 0；长 → 取低位 N 个 limb + WARN（不抛异常）；缺 key → zero。
     */
    public static UIntN read(CompoundTag tag, String key, UIntWidth expected) {
        if (!tag.contains(key)) {
            return UIntN.zero(expected);
        }
        long[] raw = tag.getLongArray(key);
        if (raw == null || raw.length == 0) {
            return UIntN.zero(expected);
        }
        int want = expected.limbs();
        if (raw.length == want) {
            return UIntN.of(expected, raw);
        }
        if (raw.length < want) {
            // 旧版本小位宽：读到的放低位，高位补 0（无损扩宽）
            long[] padded = new long[want];
            System.arraycopy(raw, 0, padded, 0, raw.length);
            return UIntN.of(expected, padded);
        }
        // 长度过多：饱和截断，只取前 want 个低位 limb，丢高位，不抛异常
        long[] trimmed = new long[want];
        System.arraycopy(raw, 0, trimmed, 0, want);
        LOGGER.warn("[StarPlan/BigUint] UIntSerde.read: key={} 的 NBT LongArray 过长，已饱和截断：期望 {} 个 limb，实际 {} 个 limb，丢弃高位 {} 个 limb",
                key, want, raw.length, raw.length - want);
        return UIntN.of(expected, trimmed);
    }
}
