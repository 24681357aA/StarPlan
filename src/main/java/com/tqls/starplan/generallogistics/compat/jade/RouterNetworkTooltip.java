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
 * Jade 客户端渲染：路由器网络中的流体 / 气体（各最多 2 种）。样式对齐 Mekanism 自身（图3/4）：
 * 一行「液体：水 / 化学品：氧」标题 + 一条带图标、进度条、且文字为「水：1,000 mB」的元素。
 * 直接复用 Mekanism 的 {@link FluidElement}/{@link ChemicalElement}（经 {@link GLMekElement} 包装成 Jade 元素）。
 *
 * <p>软依赖 Mekanism：FluidElement/ChemicalElement 是 Mekanism 客户端渲染，未装 Mekanism 时不显示流体/气体。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class RouterNetworkTooltip implements IBlockComponentProvider {
    public static final RouterNetworkTooltip INSTANCE = new RouterNetworkTooltip();
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "router_network_tooltip");

    private RouterNetworkTooltip() {
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!MekanismUtils.isMekanismInstalled()) {
            return;
        }
        CompoundTag data = accessor.getServerData();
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
