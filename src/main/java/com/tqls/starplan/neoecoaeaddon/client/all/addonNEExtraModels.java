package com.tqls.starplan.neoecoaeaddon.client.all;

import cn.dancingsnow.neoecoae.api.ECOComputationModels;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.neoecoaeaddon.all.addonNEItems;
import com.tqls.starplan.neoecoaeaddon.api.addonECOTier;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.HashSet;
import java.util.Set;

@EventBusSubscriber(value = Dist.CLIENT)
public class addonNEExtraModels {
    private static final Set<ResourceLocation> MODELS = new HashSet<>();

    public static final ResourceLocation CABLE_L13 = id("block/compute/cable_l13");
    public static final ResourceLocation CABLE_L18 = id("block/compute/cable_l18");
    public static final ResourceLocation CABLE_L24 = id("block/compute/cable_l24");
    public static final ResourceLocation CABLE_L31 = id("block/compute/cable_l31");

    public static final ResourceLocation CABLE_L13_DISCONNECTED = id("block/compute/cable_l13_disconnected");
    public static final ResourceLocation CABLE_L18_DISCONNECTED = id("block/compute/cable_l18_disconnected");
    public static final ResourceLocation CABLE_L24_DISCONNECTED = id("block/compute/cable_l24_disconnected");
    public static final ResourceLocation CABLE_L31_DISCONNECTED = id("block/compute/cable_l31_disconnected");

    public static final ResourceLocation COMPUTATION_CELL_L13 = id("block/compute/cell_l13");
    public static final ResourceLocation COMPUTATION_CELL_L18 = id("block/compute/cell_l18");
    public static final ResourceLocation COMPUTATION_CELL_L24 = id("block/compute/cell_l24");
    public static final ResourceLocation COMPUTATION_CELL_L31 = id("block/compute/cell_l31");

    public static final ResourceLocation COMPUTATION_CELL_L13_FORMED = id("block/compute/cell_l13_formed");
    public static final ResourceLocation COMPUTATION_CELL_L18_FORMED = id("block/compute/cell_l18_formed");
    public static final ResourceLocation COMPUTATION_CELL_L24_FORMED = id("block/compute/cell_l24_formed");
    public static final ResourceLocation COMPUTATION_CELL_L31_FORMED = id("block/compute/cell_l31_formed");


    private static ResourceLocation id(String path) {
        ResourceLocation id = StarPlan.id(path);
        MODELS.add(id);
        return id;
    }

    @SubscribeEvent
    public static void onRegisterExtraModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation model : MODELS) {
            event.register(ModelResourceLocation.standalone(model));
        }
    }

    public static void register() {
        ECOComputationModels.registerCableModel(addonECOTier.L13, CABLE_L13_DISCONNECTED, CABLE_L13);
        ECOComputationModels.registerCableModel(addonECOTier.L18, CABLE_L18_DISCONNECTED, CABLE_L18);
        ECOComputationModels.registerCableModel(addonECOTier.L24, CABLE_L24_DISCONNECTED, CABLE_L24);
        ECOComputationModels.registerCableModel(addonECOTier.L31, CABLE_L31_DISCONNECTED, CABLE_L31);

        ECOComputationModels.registerCellModel(addonNEItems.ECO_COMPUTATION_CELL_L13, COMPUTATION_CELL_L13, COMPUTATION_CELL_L13_FORMED);
        ECOComputationModels.registerCellModel(addonNEItems.ECO_COMPUTATION_CELL_L18, COMPUTATION_CELL_L18, COMPUTATION_CELL_L18_FORMED);
        ECOComputationModels.registerCellModel(addonNEItems.ECO_COMPUTATION_CELL_L24, COMPUTATION_CELL_L24, COMPUTATION_CELL_L24_FORMED);
        ECOComputationModels.registerCellModel(addonNEItems.ECO_COMPUTATION_CELL_L31, COMPUTATION_CELL_L31, COMPUTATION_CELL_L31_FORMED);
    }
}