package com.tqls.starplan.generallogistics.datagen;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ecoextra.NERegister;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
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
 *   <li>{@link GLItemTagsProvider}：{@code c:} wrench tag×2（步骤 2.5，X21）。</li>
 * </ul>
 *
 * <p><b>GUI 贴图不在 datagen 范围</b>（2026-11-28 移除 {@code GLGuiTextureProvider}）：
 * {@code assets/starplan/textures/gui/*.png} 由作者手绘直接提交，代码不再生成或兜底。
 * 原生成器是沙箱写不了二进制时的权宜之计，副作用是美术被 Java 代码绑死、
 * 且「文件已存在则跳过」的规则会让手绘图与生成逻辑形成两套真相源。</p>
 *
 * <p><b>挂点</b>：{@link StarPlan} 构造器内 {@code GLDataGen.init(modEventBus)}（GatherDataEvent
 * 是 mod-bus 事件，挂 mod 总线；runData 走 build.gradle 既有 data run 配置，数据输出
 * {@code src/generated/resources}）。</p>
 */
public final class GLDataGen {
    public static final Logger LOG = LoggerFactory.getLogger("GLDataGen");

    private GLDataGen() {
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(GLDataGen::onGatherData);
        // GL 英文翻译：经主类桥接写入「当前唯一活跃的 Registrate LANG provider」，
        // 与 ecoextra 的 .lang() 条目合写同一份 en_us.json。
        // 路线 1（2026-12-10）：此处不再直接引用 ProviderType / RegistrateLangProvider，
        // GL 侧对 registrate 零 import；由 StarPlan.addGLLang 承担类型适配。
        if (ModList.get().isLoaded("neoecoae")) {
            NERegister.addGLLang(GLLangProvider::accept);
        }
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
        // 2026-11-28：GUI 贴图改由作者手绘 PNG（assets/starplan/textures/gui/）直接提供，
        // 已移除程序化生成器 GLGuiTextureProvider —— 美术资产不再由代码兜底，
        // 与 AE2 的实践一致（AE2 全项目零处用 BufferedImage 生成 GUI 贴图）。
    }
}
