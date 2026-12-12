package com.tqls.starplan.ecoextra.api;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.gui.theme.NETextures;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ecoextra.gui.theme.NEETextures;
import lombok.Generated;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;

/**
 * L13 等级实现 (tier=4)。
 * <p>
 * 数值遵循 NeoECOAE 现有增长规律：
 * - cpuThreads: 4^tier       (L4=4, L6=16, L9=64, L13=256)
 * - cpuTotalBytes: 1<<(24+2*tier) (L4=64M, L6=256M, L9=1G, L13=4G)
 * - storageTotalBytes: 1<<(22+2*tier) (L4=16M, L6=64M, L9=256M, L13=1G)
 * - powerStorageSize: L4~L13 按 10^(6+tier)；L18/L24/L31 为 10B/100B/100B（以代码为准，高 tier 不随公式增长）
 * - crafterParallel: L9 × 3
 */
public enum ECOETier implements IECOTier {
    L4 (1,    24,    32,    64,  4, 1L << 26, 1L << 24,      10_000_000L, NeoECOAE.id("textures/gui/cpu_overlay/l4.png")),
    L6 (2,    72,    96,   192, 16, 1L << 28, 1L << 26,     100_000_000L, NeoECOAE.id("textures/gui/cpu_overlay/l6.png")),
    L9 (3,   256,   384,   576, 64, 1L << 30, 1L << 28,   1_000_000_000L, NeoECOAE.id("textures/gui/cpu_overlay/l9.png")),
    L13(4,   768,  1152,  1728, 64, 1L << 32, 1L << 30,  10_000_000_000L, StarPlan.id("textures/gui/cpu_overlay/l13.png")),
    L18(5,  2304,  3456,  5184, 64, 1L << 34, 1L << 32,  10_000_000_000L, StarPlan.id("textures/gui/cpu_overlay/l18.png")),
    L24(6,  6912, 10368, 15552, 64, 1L << 36, 1L << 34, 100_000_000_000L, StarPlan.id("textures/gui/cpu_overlay/l24.png")),
    L31(7, 20736, 31104, 46656, 64, 1L << 38, 1L << 36, 100_000_000_000L, StarPlan.id("textures/gui/cpu_overlay/l31.png"));

    private final int tier;
    @Getter
    private final int crafterParallel;
    @Getter
    private final int overclockedCrafterParallel;
    private final int cpuAccelerators;
    private final int cpuThreads;
    private final long cpuTotalBytes;
    private final long storageTotalBytes;
    private final long powerStorageSize;
    private final ResourceLocation cpuOverlayTexture;

    ECOETier(int tier, int crafterParallel, int overclockedCrafterParallel, int cpuAccelerators, int cpuThreads, long cpuTotalBytes, long storageTotalBytes, long powerStorageSize, ResourceLocation cpuOverlayTexture) {
        this.tier = tier;
        this.crafterParallel = crafterParallel;
        this.overclockedCrafterParallel = overclockedCrafterParallel;
        this.cpuAccelerators = cpuAccelerators;
        this.cpuThreads = cpuThreads;
        this.cpuTotalBytes = cpuTotalBytes;
        this.storageTotalBytes = storageTotalBytes;
        this.powerStorageSize = powerStorageSize;
        this.cpuOverlayTexture = cpuOverlayTexture;
    }

    public int getCPUAccelerators() {
        return this.cpuAccelerators;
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

    @Generated
    public int getTier() {
        return this.tier;
    }

    @Generated
    public long getStorageTotalBytes() {
        return this.storageTotalBytes;
    }

    @Generated
    public long getPowerStorageSize() {
        return this.powerStorageSize;
    }
}
