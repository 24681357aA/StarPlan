package com.tqls.starplan.ecoextra.integration.dataenergistics;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.storage.cells.ISaveProvider;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCell;
import cn.dancingsnow.neoecoae.integration.dataenergistics.NEDataCellTypes;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * 前置 ECODataStorageCellItem 的 capacityFor 只支持 tier 1~3 (L4/L6/L9)，
 * tier>=4 在构造时直接抛 IllegalArgumentException——这是启用 dataenergistics
 * 集成即崩的根源。本类复刻其 data 语义，容量按 1<<(26+2*tier) 规律延伸：
 * L13=16G、L18=64G、L24=256G、L31=1T 字节。
 * <p>
 * keyType 用 Supplier 延迟解析，避免在 data_energistics 的 AEKeyType 注册前取值。
 */
public class ECOEDataStorageCellItem extends ECOStorageCellItem {
    private static final ResourceLocation DIGITALIZATION = ResourceLocation.fromNamespaceAndPath(
        "data_energistics", "digitalization");
    private static final ResourceLocation MANIFEST_BINARY = ResourceLocation.fromNamespaceAndPath(
        "data_energistics", "manifest_binary");

    public ECOEDataStorageCellItem(Properties properties, IECOTier tier) {
        super(properties, tier,
            () -> AEKeyTypes.get(DIGITALIZATION),
            NEDataCellTypes.DATA,
            1L << (26 + 2 * tier.getTier()),
            1 << (12 + tier.getTier()),
            (double) tier.getStorageTotalBytes() / (1 << 20));
    }

    @Override
    public Set<AEKeyType> getKeyTypes() {
        return Set.of(AEKeyTypes.get(DIGITALIZATION), AEKeyTypes.get(MANIFEST_BINARY));
    }

    @Override
    public boolean isBlackListed(ItemStack cellStack, AEKey what) {
        return !supportsDataKey(what);
    }

    static boolean supportsDataKey(AEKey key) {
        if (key == null) return false;
        AEKeyType type = key.getType();
        return (type == AEKeyTypes.get(DIGITALIZATION) || type == AEKeyTypes.get(MANIFEST_BINARY))
            && type.contains(key);
    }

    @Override
    protected @NotNull ECOStorageCell createCellInventory(@NotNull ItemStack stack, @Nullable ISaveProvider host) {
        return new ECOStorageCell(stack, host) {
            @Override
            protected boolean acceptsKey(AEKey key) {
                return supportsDataKey(key);
            }
        };
    }
}
