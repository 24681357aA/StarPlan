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

    /** 测试期开关：true=自研能量条恒显示（与 Mekanism 条并存，便于对比验证）；上线改 false 恢复互斥策略。 */
    private static final boolean SHOW_SELF_ENERGY_BAR_ALWAYS = true;

    private RouterNetworkTooltip() {
    }

    /** 紧凑数值格式（long，支持到 E；如 6.4e12 → 6  .40T，9.22e18 → 9.22E）。 */
    private static String fmt(long v) {
        if (v < 0L) v = 0L;
        if (v >= 1_000_000_000_000_000_000L) return String.format("%.2fE", v / 1_000_000_000_000_000_000.0);
        if (v >= 1_000_000_000_000_000L) return String.format("%.2fP", v / 1_000_000_000_000_000.0);
        if (v >= 1_000_000_000_000L) return String.format("%.2fT", v / 1_000_000_000_000.0);
        if (v >= 1_000_000_000L) return String.format("%.2fG", v / 1_000_000_000.0);
        if (v >= 1_000_000L) return String.format("%.2fM", v / 1_000_000.0);
        if (v >= 1_000L) return String.format("%.2fK", v / 1_000.0);
        return String.valueOf(v);
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        // T-D1b：电力路由器诊断行——读 ServerData（客户端 BE 字段恒 0，不可用）。
        CompoundTag diag = accessor.getServerData();
        if (diag.contains("Handlers")) {
            // 用户反馈：同一方块两次查看显示不一致（未被推送过的路由器 diag 全 0 时整行隐藏）。
            // 改为恒显示：无数据时也列出 0 值，保证同类型方块 tooltip 结构一致。
            if (diag.getInt("Handlers") > 0) {
                tooltip.add(Component.literal(String.format(
                        "[GL诊断] 接收端:%d[出:%d/入:%d] 可用:%d 预算:%s 已分:%s 份额:%s FE",
                        diag.getInt("Handlers"), diag.getInt("Sinks"), diag.getInt("Sources"),
                        diag.getInt("Alive"),
                        fmt(diag.getLong("Budget")), fmt(diag.getLong("Inserted")),
                        fmt(diag.getLong("Share")))));
            } else {
                tooltip.add(Component.literal("[GL诊断] 待机——尚无电源推送（未被 query 过）"));
            }
        }
        // 自研能量条：测试期强制露出（SHOW_SELF_ENERGY_BAR_ALWAYS=true，与 Mekanism 条并存便于对比）；
        // 上线前改回 false，即恢复「有 MEK 时 Mekanism 条唯一、无 MEK 才用自研条」的互斥策略。
        if (SHOW_SELF_ENERGY_BAR_ALWAYS || !MekanismUtils.isMekanismInstalled()) {
            long eStored = diag.getLong("EnergyStored");
            long eCap = diag.getLong("EnergyCapacity");
            if (eCap > 0L) {
                snownee.jade.api.ui.IElementHelper helper = snownee.jade.api.ui.IElementHelper.get();
                float frac = (float) Math.max(0.0, Math.min(1.0, (double) eStored / (double) eCap));
                Component text = Component.literal(fmt(eStored) + " / " + fmt(eCap) + " FE");
                tooltip.add(helper.progress(frac, text,
                        helper.progressStyle().color(0xFFCA2828),
                        snownee.jade.api.ui.BoxStyle.getNestedBox(), true));
            }
        }
        // 流体不依赖 Mekanism（NeoForge FluidStack），气体已交给 Mekanism 自带 Jade 显示——
        // 故此处不再有 Mekanism 守卫，未装 Mekanism 时仍正常显示流体。
        CompoundTag data = accessor.getServerData();
        // 用户反馈：同一类型（同 id）的流体/气体只显示一条（Jade ServerData 可能含多条
        // 未聚合条目——多路由器/多来源叠加），客户端渲染前按 id 去重、数量取最大。
        ListTag fluids = dedup(data.getList("Fluids", Tag.TAG_COMPOUND));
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
        // 气体显示统一交给 Mekanism 自带 Jade 集成（读 RouterChemicalHandler 按化学种类聚合后的单罐视图，
        // 每种化学 1 条）。此处不再渲染 Gases，避免同一气体重复两份（自家聚合 + Mekanism）。
    }

    /** T-R5：同 id 去重——保留数量最大的一条（显示层兜底，不重复渲染同类）。 */
    private static ListTag dedup(ListTag raw) {
        java.util.Map<String, CompoundTag> best = new java.util.LinkedHashMap<>();
        for (int i = 0; i < raw.size(); i++) {
            CompoundTag e = raw.getCompound(i);
            String id = e.getString("id");
            CompoundTag prev = best.get(id);
            if (prev == null || e.getLong("amount") > prev.getLong("amount")) {
                best.put(id, e);
            }
        }
        ListTag out = new ListTag();
        best.values().forEach(out::add);
        return out;
    }
}
