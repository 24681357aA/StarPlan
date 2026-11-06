package com.tqls.starplan.generallogistics.compat.jade;

import com.tqls.starplan.StarPlan;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade 客户端渲染（无线连接器）：仅显示「频道」。
 *
 * <p>用户需求（2026-11-05）：不再显示网络资源（物品/流体/气体）清单——
 * 资源展示已交给路由器/其它面板，无线连接器只保留频道标识以免刷屏。</p>
 *
 * <p>数据由 {@link WirelessConnectorServerData} 写入。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class WirelessConnectorTooltip implements IBlockComponentProvider {
    public static final WirelessConnectorTooltip INSTANCE = new WirelessConnectorTooltip();
    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "wireless_connector_tooltip");

    private WirelessConnectorTooltip() {
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        CompoundTag data = accessor.getServerData();
        if (!data.contains("Channel")) {
            return;
        }
        String channel = data.getString("Channel");
        if (channel.isEmpty()) {
            // 未设置频道：红色警示（Jade 文本元素尊重 Component 样式）
            tooltip.add(Component.translatable("jade.starplan.no_channel").withStyle(ChatFormatting.RED));
        } else {
            tooltip.add(Component.translatable("jade.starplan.channel", channel));
        }
    }
}