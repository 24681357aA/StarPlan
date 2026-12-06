package com.tqls.starplan.ae2ltaddon.block;

import com.moakiee.ae2lt.block.OverloadedControllerBlock;

/**
 * 特殊过载 ME 控制器方块基类。
 * <p>
 * 空壳：不新增任何方块行为，全部行为继承自 AE2LT 的 {@link OverloadedControllerBlock}。
 * 三档 T1/T2/T3 各自继承本类，只为获得独立的方块注册 id 与独立的 BlockEntityType 绑定。
 */
public class SEOControllerBlock extends OverloadedControllerBlock {
}
