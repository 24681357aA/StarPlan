package com.tqls.starplan.ecoextra.integration.ae2omnicells;

import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.api.ECOTier;
import cn.dancingsnow.neoecoae.integration.ae2omnicells.NEOmniCellTypes;
import cn.dancingsnow.neoecoae.integration.ae2omnicells.NEOmniItems;
import cn.dancingsnow.neoecoae.integration.ae2omnicells.item.ECOUniversalStorageCellItem;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.registration.NECellTypeEntry;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.api.ECOETier;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.wintercogs.ae2omnicells.common.init.OCItems;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;

public class NEEOmniItems {
    private static final long LE13_CAPACITY = ECOETier.L13.getStorageTotalBytes() * 4;
    private static final long LE18_CAPACITY = ECOETier.L18.getStorageTotalBytes() * 4;
    private static final long LE24_CAPACITY = ECOETier.L24.getStorageTotalBytes() * 4;
    private static final long LE31_CAPACITY = ECOETier.L31.getStorageTotalBytes() * 4;

    public static final ItemEntry<ECOUniversalStorageCellItem> ECO_OMNI_CELL_1G, ECO_OMNI_CELL_4G, ECO_OMNI_CELL_16G, ECO_OMNI_CELL_64G;
    public static final ItemEntry<ECOUniversalStorageCellItem> ECO_COMPLEX_OMNI_CELL_1G, ECO_COMPLEX_OMNI_CELL_4G, ECO_COMPLEX_OMNI_CELL_16G, ECO_COMPLEX_OMNI_CELL_64G;
    public static final ItemEntry<ECOUniversalStorageCellItem> ECO_QUANTUM_OMNI_CELL_1G, ECO_QUANTUM_OMNI_CELL_4G, ECO_QUANTUM_OMNI_CELL_16G, ECO_QUANTUM_OMNI_CELL_64G;

    private static ItemEntry<ECOUniversalStorageCellItem> registerCell(String name, ECOETier tier, NECellTypeEntry cellType, double idleDrain, int totalTypes, long totalBytes, ItemLike component, ItemLike processor, int processorCount, int singularityCount, ItemLike housingItem, String housing, String size, boolean hasQuantumLayer, Rarity rarity) {
        return ECOExtra.REGISTRATE.item(
                name,
                (properties) -> new ECOUniversalStorageCellItem(
                        properties.rarity(rarity), tier, cellType,
                        idleDrain, totalTypes, totalBytes
                )
        ).recipe((ctx, prov) -> {
            RecipeOutput omniCellsInstalled = prov.withConditions(new ModLoadedCondition("ae2omnicells"));
            IntegratedWorkingStationRecipe.builder().require(component, 3).require(processor, processorCount)
                    .require(AEItems.SINGULARITY, singularityCount)
                    .require(housingItem).energy(energyFor(tier))
                    .itemOutput(ctx.get()).save(omniCellsInstalled, ctx.getId().withPrefix("integrated_working_station/"));
        }).lang(cellName(name, tier, totalBytes))
                .model((ctx, prov) -> {
        }).register();
    }

    private static int energyFor(ECOETier tier) {
        int var10000;
        switch (tier) {
            case L4 -> var10000 = 1000;
            case L6 -> var10000 = 12000;
            case L9 -> var10000 = 144000;
            case L13 -> var10000 = 192000;
            case L18 -> var10000 = 256000;
            case L24 -> var10000 = 288000;
            case L31 -> var10000 = 320000;
            default -> throw new MatchException(null, null);
        }

        return var10000;
    }

    private static String cellName(String name, ECOETier tier, long totalBytes) {
        String family = name.contains("quantum") ? "Quantum Omni" : (name.contains("complex") ? "Complex Omni" : "Omni");
        String var10000;
        switch (tier) {
            case L4 -> var10000 = "4";
            case L6 -> var10000 = "6";
            case L9 -> var10000 = "9";
            case L13 -> var10000 = "13";
            case L18 -> var10000 = "18";
            case L24 -> var10000 = "24";
            case L31 -> var10000 = "31";
            default -> throw new MatchException(null, null);
        }
        return "ECO - LE" + var10000 + " Storage Matrix (" + family + ")";
    }

    public static void register() {
    }

    static {
        ECO_OMNI_CELL_1G = registerCell("eco_omni_cell_1g", ECOETier.L13, NEOmniCellTypes.OMNI,
                11.0F, 63, LE13_CAPACITY, NEOmniItems.ECO_OMNI_CELL_256M,
                OCItems.OMNI_LINK_PROCESSOR, 16, 64, NEOmniItems.ECO_OMNI_CELL_HOUSING,
                "omni_cell_housing", "1g", false, Rarity.EPIC);
        ECO_OMNI_CELL_4G = registerCell("eco_omni_cell_4g", ECOETier.L18, NEOmniCellTypes.OMNI,
                12.0F, 63, LE18_CAPACITY, ECO_OMNI_CELL_1G,
                OCItems.OMNI_LINK_PROCESSOR, 32, 64, NEOmniItems.ECO_OMNI_CELL_HOUSING,
                "omni_cell_housing", "4g", false, Rarity.EPIC);
        ECO_OMNI_CELL_16G = registerCell("eco_omni_cell_16g", ECOETier.L24, NEOmniCellTypes.OMNI,
                13.0F, 63, LE24_CAPACITY, ECO_OMNI_CELL_4G,
                OCItems.OMNI_LINK_PROCESSOR, 64, 64, NEOmniItems.ECO_OMNI_CELL_HOUSING,
                "omni_cell_housing", "16g", false, Rarity.EPIC);
        ECO_OMNI_CELL_64G = registerCell("eco_omni_cell_64g", ECOETier.L31, NEOmniCellTypes.OMNI,
                14.0F, 63, LE31_CAPACITY, ECO_OMNI_CELL_16G,
                OCItems.OMNI_LINK_PROCESSOR, 64, 64, NEOmniItems.ECO_OMNI_CELL_HOUSING,
                "omni_cell_housing", "64g", false, Rarity.EPIC);

        ECO_COMPLEX_OMNI_CELL_1G = registerCell("eco_complex_omni_cell_1g", ECOETier.L13, NEOmniCellTypes.COMPLEX_OMNI,
                2048.0F, 12800, LE13_CAPACITY, NEOmniItems.ECO_COMPLEX_OMNI_CELL_256M,
                OCItems.COMPLEX_LINK_PROCESSOR, 16, 64, NEOmniItems.ECO_COMPLEX_OMNI_CELL_HOUSING,
                "complex_omni_cell_housing", "1g", false, Rarity.EPIC);
        ECO_COMPLEX_OMNI_CELL_4G = registerCell("eco_complex_omni_cell_4g", ECOETier.L18, NEOmniCellTypes.COMPLEX_OMNI,
                4096.0F, 25600, LE18_CAPACITY, ECO_COMPLEX_OMNI_CELL_1G,
                OCItems.COMPLEX_LINK_PROCESSOR, 32, 64, NEOmniItems.ECO_COMPLEX_OMNI_CELL_HOUSING,
                "complex_omni_cell_housing", "4g", false, Rarity.EPIC);
        ECO_COMPLEX_OMNI_CELL_16G = registerCell("eco_complex_omni_cell_16g", ECOETier.L24, NEOmniCellTypes.COMPLEX_OMNI,
                4096.0F, 25600, LE24_CAPACITY, ECO_COMPLEX_OMNI_CELL_4G,
                OCItems.COMPLEX_LINK_PROCESSOR, 64, 64, NEOmniItems.ECO_COMPLEX_OMNI_CELL_HOUSING,
                "complex_omni_cell_housing", "16g", false, Rarity.EPIC);
        ECO_COMPLEX_OMNI_CELL_64G = registerCell("eco_complex_omni_cell_64g", ECOETier.L31, NEOmniCellTypes.COMPLEX_OMNI,
                4096.0F, 25600, LE31_CAPACITY, ECO_COMPLEX_OMNI_CELL_16G,
                OCItems.COMPLEX_LINK_PROCESSOR, 64, 64, NEOmniItems.ECO_COMPLEX_OMNI_CELL_HOUSING,
                "complex_omni_cell_housing", "64g", false, Rarity.EPIC);

        ECO_QUANTUM_OMNI_CELL_1G = registerCell("eco_quantum_omni_cell_1g", ECOETier.L13, NEOmniCellTypes.QUANTUM_OMNI,
                59049.0F, -1, LE13_CAPACITY, NEOmniItems.ECO_QUANTUM_OMNI_CELL_256M,
                OCItems.MULTIDIMENSIONAL_EXPANSION_PROCESSOR, 16, 64,
                NEOmniItems.ECO_QUANTUM_OMNI_CELL_HOUSING, "quantum_omni_cell_housing", "1g",
                true, Rarity.EPIC);
        ECO_QUANTUM_OMNI_CELL_4G = registerCell("eco_quantum_omni_cell_4g", ECOETier.L18, NEOmniCellTypes.QUANTUM_OMNI,
                59049.0F, -1, LE18_CAPACITY, ECO_QUANTUM_OMNI_CELL_1G,
                OCItems.MULTIDIMENSIONAL_EXPANSION_PROCESSOR, 32, 64,
                NEOmniItems.ECO_QUANTUM_OMNI_CELL_HOUSING, "quantum_omni_cell_housing", "4g",
                true, Rarity.EPIC);
        ECO_QUANTUM_OMNI_CELL_16G = registerCell("eco_quantum_omni_cell_16g", ECOETier.L24, NEOmniCellTypes.QUANTUM_OMNI,
                59049.0F, -1, LE24_CAPACITY, ECO_QUANTUM_OMNI_CELL_4G,
                OCItems.MULTIDIMENSIONAL_EXPANSION_PROCESSOR, 64, 64,
                NEOmniItems.ECO_QUANTUM_OMNI_CELL_HOUSING, "quantum_omni_cell_housing", "16g",
                true, Rarity.EPIC);
        ECO_QUANTUM_OMNI_CELL_64G = registerCell("eco_quantum_omni_cell_64g", ECOETier.L31, NEOmniCellTypes.QUANTUM_OMNI,
                59049.0F, -1, LE31_CAPACITY, ECO_QUANTUM_OMNI_CELL_16G,
                OCItems.MULTIDIMENSIONAL_EXPANSION_PROCESSOR, 64, 64,
                NEOmniItems.ECO_QUANTUM_OMNI_CELL_HOUSING, "quantum_omni_cell_housing", "64g",
                true, Rarity.EPIC);
    }
}
