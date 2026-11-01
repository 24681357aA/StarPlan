package com.tqls.starplan.generallogistics.compat.jade;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.common.integration.lookingat.ChemicalElement;
import mekanism.common.integration.lookingat.FluidElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.fluids.FluidStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade 客户端渲染（无线连接器，与路由器同步）：显示「频道」+「网络物品」+「网络流体/气体」。
 * 流体/气体用与路由器相同的 Mekanism 元素样式（GLMekElement + FluidElement/ChemicalElement）。
 * 数据由 {@link WirelessConnectorServerData} 写入。软依赖 Mekanism：未装时只显示频道+物品。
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
            tooltip.add(Component.translatable("jade.starplan.no_channel").withStyle(net.minecraft.ChatFormatting.RED));
        } else {
            tooltip.add(Component.translatable("jade.starplan.channel", channel));
        }
        // 物品（与 Jade 容器组件同风格：图标 + 数量 + 名称）
        ListTag items = data.getList("Items", Tag.TAG_COMPOUND);
        if (!items.isEmpty()) {
            snownee.jade.api.ui.IElementHelper helper = snownee.jade.api.ui.IElementHelper.get();
            for (int i = 0; i < items.size(); i++) {
                CompoundTag e = items.getCompound(i);
                long count = e.getLong("count");
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(e.getString("id")));
                ItemStack stack = new ItemStack(item);
                java.util.List<snownee.jade.api.ui.IElement> row = new java.util.ArrayList<>();
                row.add(helper.item(stack, 0.75F));
                row.add(helper.text(Component.literal(count + "× ").append(stack.getHoverName())));
                tooltip.add(row);
            }
        }
        int total = data.getInt("TotalKinds");
        if (total > items.size()) {
            tooltip.add(Component.translatable("jade.starplan.items_more", total - items.size()));
        }
        // 流体 / 气体（与路由器同样的 Mekanism 元素样式；软依赖 Mekanism）
        if (!MekanismUtils.isMekanismInstalled()) {
            return;
        }
        ListTag fluids = data.getList("Fluids", Tag.TAG_COMPOUND);
        for (int i = 0; i < fluids.size(); i++) {
            CompoundTag e = fluids.getCompound(i);
            Fluid fluid = BuiltInRegistries.FLUID.get(ResourceLocation.parse(e.getString("id")));
            if (fluid == null) {
                fluid = Fluids.EMPTY;
            }
            long amount = e.getLong("amount");
            FluidStack fs = new FluidStack(fluid, (int) Math.min(amount, Integer.MAX_VALUE));
            if (fs.isEmpty()) {
                continue;
            }
            Component title = Component.translatable("jade.starplan.fluid_title", fs.getHoverName());
            tooltip.add(new GLMekElement(title, new FluidElement(fs, (int) Math.min(amount, Integer.MAX_VALUE))));
        }
        ListTag gases = data.getList("Gases", Tag.TAG_COMPOUND);
        for (int i = 0; i < gases.size(); i++) {
            CompoundTag e = gases.getCompound(i);
            Chemical chemical = MekanismAPI.CHEMICAL_REGISTRY.get(ResourceLocation.parse(e.getString("id")));
            long amount = e.getLong("amount");
            ChemicalStack cs = new ChemicalStack(chemical, amount);
            if (cs.isEmpty()) {
                continue;
            }
            Component title = Component.translatable("jade.starplan.chem_title", cs.getTextComponent());
            tooltip.add(new GLMekElement(title, new ChemicalElement(cs, amount)));
        }
    }
}
