package com.tqls.starplan.neoecoaeaddon.api;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.gui.theme.NETextures;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.neoecoaeaddon.gui.theme.addonNETextures;
import net.minecraft.resources.ResourceLocation;

/**
 * L13 等级实现 (tier=4)。
 *
 * 数值遵循 NeoECOAE 现有增长规律：
 * - cpuThreads: 4^tier       (L4=4, L6=16, L9=64, L13=256)
 * - cpuTotalBytes: 1<<(24+2*tier) (L4=64M, L6=256M, L9=1G, L13=4G)
 * - storageTotalBytes: 1<<(22+2*tier) (L4=16M, L6=64M, L9=256M, L13=1G)
 * - powerStorageSize: 10^(6+tier)  (L4=10M, L6=100M, L9=1B, L13=10B)
 * - crafterParallel: L9 × 3
 */
public enum addonECOTier implements IECOTier {
    L4(1, 24, 32, 64, 4, 67108864L, 16777216L, 10000000L, NeoECOAE.id("textures/gui/cpu_overlay/l4.png"), NETextures.Crafting.F4),
    L6(2, 72, 96, 192, 16, 268435456L, 67108864L, 100000000L, NeoECOAE.id("textures/gui/cpu_overlay/l6.png"), NETextures.Crafting.F6),
    L9(3, 256, 384, 576, 64, 1073741824L, 268435456L, 1000000000L, NeoECOAE.id("textures/gui/cpu_overlay/l9.png"), NETextures.Crafting.F9),
    L13(4, 768, 1152, 1728, 64,1L<<32, 1L<<30, 10000000000L, StarPlan.id("textures/gui/cpu_overlay/l13.png"), addonNETextures.Crafting.F13),
    L18(5, 768*3, 1152*3, 5184, 64,1L<<34, 1L<<32, 10000000000L, StarPlan.id("textures/gui/cpu_overlay/l18.png"), addonNETextures.Crafting.F18),
    L24(6, 768*9, 1152*9, 15552, 64,1L<<36, 1L<<34, 100000000000L, StarPlan.id("textures/gui/cpu_overlay/l24.png"), addonNETextures.Crafting.F24),
    L31(7, 768*27, 1152*27, 46656, 64,1L<<38, 1L<<36, 100000000000L, StarPlan.id("textures/gui/cpu_overlay/l31.png"), addonNETextures.Crafting.F31);

    private final int tier;
    private final int crafterParallel;
    private final int overclockedCrafterParallel;
    private final int cpuAccelerators;
    private final int cpuThreads;
    private final long cpuTotalBytes;
    private final long storageTotalBytes;
    private final long powerStorageSize;
    private final ResourceLocation cpuOverlayTexture;
    private final IGuiTexture craftingOverlayTexture;

    addonECOTier(int tier, int crafterParallel, int overclockedCrafterParallel, int cpuAccelerators, int cpuThreads, long cpuTotalBytes, long storageTotalBytes, long powerStorageSize, ResourceLocation cpuOverlayTexture, IGuiTexture craftingOverlayTexture) {
        this.tier = tier;
        this.crafterParallel = crafterParallel;
        this.overclockedCrafterParallel = overclockedCrafterParallel;
        this.cpuAccelerators = cpuAccelerators;
        this.cpuThreads = cpuThreads;
        this.cpuTotalBytes = cpuTotalBytes;
        this.storageTotalBytes = storageTotalBytes;
        this.powerStorageSize = powerStorageSize;
        this.cpuOverlayTexture = cpuOverlayTexture;
        this.craftingOverlayTexture = craftingOverlayTexture;
    }

    public int getCrafterParallel() {
        return NEConfig.getCraftingParallelCoreCount(this.crafterParallel);
    }

    public int getOverclockedCrafterParallel() {
        return NEConfig.getCraftingParallelCoreCount(this.overclockedCrafterParallel);
    }

    public int getCPUAccelerators() {
        return NEConfig.getComputationParallelCoreCount(this.cpuAccelerators);
    }

    public int getCPUThreads() {
        return this.cpuThreads;
    }

    public long getCPUTotalBytes() {
        return this.cpuTotalBytes;
    }

    public ResourceLocation getCPUOverlayTexture() {
        return this.cpuOverlayTexture;
    }

    public int getTier() {
        return this.tier;
    }

    public long getStorageTotalBytes() {
        return this.storageTotalBytes;
    }

    public long getPowerStorageSize() {
        return this.powerStorageSize;
    }

    public IGuiTexture getCraftingOverlayTexture() {
        return this.craftingOverlayTexture;
    }

}
