package com.tqls.starplan.generallogistics.datagen;

import com.tqls.starplan.StarPlan;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * General Logistics 数据生成入口（阶段 2 步骤 2.1，X12/P3）。
 *
 * <p>全仓此前无任何 {@code GatherDataEvent} 挂点（GL 侧 0 个 data 目录）。
 * 本类自建挂点并注册 5 个 provider：</p>
 * <ul>
 *   <li>{@link GLLootProvider}：8 方块自掉落（步骤 2.2，对齐默认 loot key
 *       {@code starplan:blocks/<path>}）；</li>
 *   <li>{@link GLRecipeProvider}：12 条配方（步骤 2.3）；</li>
 *   <li>{@link GLBlockTagsProvider}：mineable/pickaxe×8（步骤 2.4，合并 ecoextra 现有
 *       32 条防覆盖）；</li>
 *   <li>{@link GLItemTagsProvider}：{@code c:} wrench tag×2（步骤 2.5，X21）；</li>
 *   <li>{@link GLGuiTextureProvider}：5 张 GUI png 256×360（步骤 2.7，X20；router.png
 *       已于 2026-10-25 GUI 贴图修复入列第 5 张；写 src/main/resources，见该类注释）。</li>
 * </ul>
 *
 * <p><b>挂点</b>：{@link StarPlan} 构造器内 {@code GLDataGen.init(modEventBus)}（GatherDataEvent
 * 是 mod-bus 事件，挂 mod 总线；runData 走 build.gradle 既有 data run 配置，数据输出
 * {@code src/generated/resources}；GUI 贴图 provider 例外写 main 树，理由见其类注释）。</p>
 */
public final class GLDataGen {
    public static final Logger LOG = LoggerFactory.getLogger("GLDataGen");

    private GLDataGen() {
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(GLDataGen::onGatherData);
        // GL 英文翻译走 Registrate 的 LANG provider（与 ecoextra .lang() 合写 en_us.json）
        StarPlan.REGISTRATE.addDataGenerator(com.tterrag.registrate.providers.ProviderType.LANG, GLLangProvider::accept);
    }

    private static void onGatherData(GatherDataEvent event) {
        var generator = event.getGenerator();
        var output = generator.getPackOutput();
        var lookupProvider = event.getLookupProvider();
        var existingFileHelper = event.getExistingFileHelper();

        // 方块 tag 先跑：ItemTagsProvider 构造依赖 BlockTagsProvider 的 contentsGetter()。
        GLLootProvider loot = new GLLootProvider(output, lookupProvider);
        GLRecipeProvider recipes = new GLRecipeProvider(output, lookupProvider);
        GLBlockTagsProvider blockTags = new GLBlockTagsProvider(output, lookupProvider, existingFileHelper);
        GLItemTagsProvider itemTags = new GLItemTagsProvider(output, lookupProvider, blockTags.contentsGetter(), existingFileHelper);

        event.addProvider(loot);
        event.addProvider(recipes);
        event.addProvider(blockTags);
        event.addProvider(itemTags);
        event.addProvider(new GLGuiTextureProvider(resolveMainGuiTextureDir(output)));
    }

    /**
     * GUI 贴图目标：{@code <项目根>/src/main/resources/assets/starplan/textures/gui}。
     * 项目根从 PackOutput 反推（build.gradle 的 data run 用
     * {@code --output <abs>/src/generated/resources} 启动，PackOutput 根即该绝对路径），
     * 不依赖进程 CWD（ModDevGradle run 工作目录可能是 run/ 而非项目根）：
     * {@code <root>/data} 的三层父级 = {@code src/generated} → {@code src} → 项目根。
     */
    private static java.nio.file.Path resolveMainGuiTextureDir(net.minecraft.data.PackOutput output) {
        var generatedRoot = output.getOutputFolder(net.minecraft.data.PackOutput.Target.DATA_PACK).getParent();
        var projectRoot = generatedRoot.getParent().getParent().getParent();
        return projectRoot.resolve(java.nio.file.Path.of("src", "main", "resources", "assets", "starplan", "textures", "gui"));
    }
}
