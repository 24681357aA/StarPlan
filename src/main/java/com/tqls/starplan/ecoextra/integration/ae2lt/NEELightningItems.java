package com.tqls.starplan.ecoextra.integration.ae2lt;

import cn.dancingsnow.neoecoae.integration.ae2lt.NELightningCellTypes;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import cn.dancingsnow.neoecoae.util.ItemModelUtil;
import com.moakiee.ae2lt.me.key.LightningKeyType;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.api.ECOETier;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.world.item.Rarity;

public class NEELightningItems {
    public static final ItemEntry<ECOStorageCellItem> ECO_LIGHTNING_CELL_1G, ECO_LIGHTNING_CELL_4G, ECO_LIGHTNING_CELL_16G, ECO_LIGHTNING_CELL_64G;

    private static ItemEntry<ECOStorageCellItem> registerCell(String name, ECOETier tier, String size) {
        String level;
        switch (tier) {
            case L4 -> level = "4";
            case L6 -> level = "6";
            case L9 -> level = "9";
            case L13 -> level = "13";
            case L18 -> level = "18";
            case L24 -> level = "24";
            case L31 -> level = "31";
            default -> throw new MatchException(null, null);
        }
        return ECOExtra.REGISTRATE.item(
                name,
                (properties) -> new ECOStorageCellItem(
                        properties.stacksTo(1).rarity(Rarity.EPIC),
                        tier, LightningKeyType.INSTANCE, NELightningCellTypes.LIGHTNING,
                        (tier.getStorageTotalBytes()/16) + 16L, 8, 524288.0))
                .lang("ECO - LE" + level + " Storage Matrix (Lightning)")
                .model(ItemModelUtil.cellModel("lightning", size))
                .register();
    }

    public static void register() {
    }

    static {
        ECO_LIGHTNING_CELL_1G = registerCell("eco_lightning_cell_1g", ECOETier.L13, "1g");
        ECO_LIGHTNING_CELL_4G = registerCell("eco_lightning_cell_4g", ECOETier.L18, "4g");
        ECO_LIGHTNING_CELL_16G = registerCell("eco_lightning_cell_16g", ECOETier.L24, "16g");
        ECO_LIGHTNING_CELL_64G = registerCell("eco_lightning_cell_64g", ECOETier.L31, "64g");
    }
}
