package com.tqls.starplan.generallogistics.datagen;

import com.tqls.starplan.generallogistics.registry.ModItems;
import com.tqls.starplan.generallogistics.registry.ModBlocks;
import com.tqls.starplan.StarPlan;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

/**
 * 阶段 2 步骤 2.3：GL 12 条配方（X12：此前 12 物品全部无法合成，唯一获取途径 /give）。
 *
 * <p>清单对齐方案 §4.2（recipe×12）：4 管道 + 4 路由/无线方块 + 3 扳手 + logistics_core。
 * 配方设计（管道=功能核心链、扳手=工具链、进度解锁=拥有 logistics_core）：</p>
 * <ul>
 *   <li>logistics_core：铁锭×4 + 红石块（能量核心，合成树根）；</li>
 *   <li>item_pipe：铁锭+玻璃（×4）；fluid_pipe：铁锭+水桶（×4）；gas_pipe：铁锭+玻璃瓶（×4）；
 *       universal_pipe：三管道+logistics_core（升级合成，×2）；</li>
 *   <li>router：铁锭×4+logistics_core+红石块；energy_router：router 配方变体（FE 路由）；
 *       wireless_connector：router+末影珍珠；wireless_manager：router+音符盒（频道管理）；</li>
 *   <li>wrench：铁锭×2 竖排夹 logistics_core；ghost_wrench：wrench+末影珍珠；
 *       factory_wrench：wrench+红石块。</li>
 * </ul>
 * <p>进度解锁统一 {@code has_logistics_core}（模板 {@link RecipeProvider#has(ItemLike)}）。
 * 路由 4 方块注册已由阶段 3.2 恢复（ModBlocks.ROUTER 等 DeferredBlock 均可 {@code get()}）。</p>
 */
public class GLRecipeProvider extends RecipeProvider {
    public GLRecipeProvider(PackOutput output, CompletableFuture<net.minecraft.core.HolderLookup.Provider> lookup) {
        super(output, lookup);
    }

    @Override
    protected void buildRecipes(@NotNull RecipeOutput out) {
        var core = ModItems.LOGISTICS_CORE.get();
        var router = ModBlocks.ROUTER.get();

        // 1) logistics_core：铁锭×4 + 红石块（形状对称）
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, core)
                .pattern("IAI")
                .pattern("AAA")
                .pattern("IAI")
                .define('I', Items.IRON_INGOT)
                .define('A', Items.REDSTONE_BLOCK)
                .unlockedBy("has_logistics_core", has(Items.REDSTONE_BLOCK))
                .save(out, StarPlan.id("logistics_core"));

        // 2) item_pipe：铁锭 + 玻璃（×4）
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ModBlocks.ITEM_PIPE.get(), 4)
                .pattern("IGI")
                .define('I', Items.IRON_INGOT)
                .define('G', Items.GLASS)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("item_pipe"));

        // 3) fluid_pipe：铁锭 + 水桶（×4）
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ModBlocks.FLUID_PIPE.get(), 4)
                .pattern("IBI")
                .define('I', Items.IRON_INGOT)
                .define('B', Items.WATER_BUCKET)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("fluid_pipe"));

        // 4) gas_pipe：铁锭 + 玻璃瓶（×4）
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ModBlocks.GAS_PIPE.get(), 4)
                .pattern("IVI")
                .define('I', Items.IRON_INGOT)
                .define('V', Items.GLASS_BOTTLE)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("gas_pipe"));

        // 5) universal_pipe：三管道 + logistics_core（升级合成，×2）
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ModBlocks.UNIVERSAL_PIPE.get(), 2)
                .pattern("PFP")
                .pattern("PCP")
                .pattern("PGP")
                .define('P', ModBlocks.ITEM_PIPE.get())
                .define('F', ModBlocks.FLUID_PIPE.get())
                .define('G', ModBlocks.GAS_PIPE.get())
                .define('C', core)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("universal_pipe"));

        // 6) router：铁锭×4 + logistics_core + 红石块
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, router)
                .pattern("IRI")
                .pattern("RCR")
                .pattern("IRI")
                .define('I', Items.IRON_INGOT)
                .define('R', Items.REDSTONE)
                .define('C', core)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("router"));

        // 7) energy_router：铁锭×4 + logistics_core + 红石块（FE 语义，区分于 6 用红石块）
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ModBlocks.ENERGY_ROUTER.get())
                .pattern("IRI")
                .pattern("RCR")
                .pattern("IRI")
                .define('I', Items.IRON_INGOT)
                .define('R', Items.REDSTONE_BLOCK)
                .define('C', core)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("energy_router"));

        // 8) wireless_connector：router + 末影珍珠
        ShapelessRecipeBuilder.shapeless(RecipeCategory.DECORATIONS, ModBlocks.WIRELESS_CONNECTOR.get())
                .requires(router)
                .requires(Items.ENDER_PEARL)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("wireless_connector"));

        // 9) wireless_manager：router + 音符盒（频道管理语义）
        ShapelessRecipeBuilder.shapeless(RecipeCategory.DECORATIONS, ModBlocks.WIRELESS_MANAGER.get())
                .requires(router)
                .requires(Items.NOTE_BLOCK)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("wireless_manager"));

        // 10) wrench：铁锭×2 竖排夹 logistics_core
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.WRENCH.get())
                .pattern("I")
                .pattern("C")
                .pattern("I")
                .define('I', Items.IRON_INGOT)
                .define('C', core)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("wrench"));

        // 11) ghost_wrench：wrench + 末影珍珠
        ShapelessRecipeBuilder.shapeless(RecipeCategory.TOOLS, ModItems.GHOST_WRENCH.get())
                .requires(ModItems.WRENCH.get())
                .requires(Items.ENDER_PEARL)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("ghost_wrench"));

        // 12) factory_wrench：wrench + 红石块
        ShapelessRecipeBuilder.shapeless(RecipeCategory.TOOLS, ModItems.FACTORY_WRENCH.get())
                .requires(ModItems.WRENCH.get())
                .requires(Items.REDSTONE_BLOCK)
                .unlockedBy("has_logistics_core", has(core))
                .save(out, StarPlan.id("factory_wrench"));
    }
}
