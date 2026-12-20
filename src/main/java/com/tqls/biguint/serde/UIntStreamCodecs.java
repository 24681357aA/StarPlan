package com.tqls.biguint.serde;

import com.tqls.biguint.UIntN;
import com.tqls.biguint.UIntWidth;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * UIntN 的网络 StreamCodec：先 width.ordinal（VarInt）+ 逐 limb VAR_LONG（手写循环）。
 */
public final class UIntStreamCodecs {

    private UIntStreamCodecs() {
    }

    /**
     * 编码：width.ordinal()（VarInt）→ 每个 limb writeVarLong。
     * 解码：readVarInt 得 ordinal（越界抛 IllegalArgumentException）→ 逐 limb readVarLong → UIntN.of。
     */
    public static final StreamCodec<FriendlyByteBuf, UIntN> CODEC =
            new StreamCodec<FriendlyByteBuf, UIntN>() {
                @Override
                public UIntN decode(FriendlyByteBuf buf) {
                    return read(buf);
                }

                @Override
                public void encode(FriendlyByteBuf buf, UIntN value) {
                    write(buf, value);
                }
            };

    public static void write(FriendlyByteBuf buf, UIntN value) {
        UIntWidth width = value.width();
        buf.writeVarInt(width.ordinal());
        for (int i = 0; i < width.limbs(); i++) {
            buf.writeVarLong(value.limbAt(i));
        }
    }

    public static UIntN read(FriendlyByteBuf buf) {
        int ordinal = buf.readVarInt();
        UIntWidth[] values = UIntWidth.values();
        if (ordinal < 0 || ordinal >= values.length) {
            throw new IllegalArgumentException("非法 UIntWidth ordinal: " + ordinal);
        }
        UIntWidth width = values[ordinal];
        long[] limbs = new long[width.limbs()];
        for (int i = 0; i < limbs.length; i++) {
            limbs[i] = buf.readVarLong();
        }
        return UIntN.of(width, limbs);
    }
}
