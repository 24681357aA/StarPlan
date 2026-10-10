package com.tqls.starplan.generallogistics.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

public final class GuiPayloads {
    private GuiPayloads() {}

    public static void writeNbt(FriendlyByteBuf buf, CompoundTag tag) {
        buf.writeNbt(tag);
    }

    public static CompoundTag readNbt(FriendlyByteBuf buf) {
        return buf.readNbt();
    }
}