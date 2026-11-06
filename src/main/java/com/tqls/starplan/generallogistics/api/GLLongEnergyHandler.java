package com.tqls.starplan.generallogistics.api;

/**
 * GL 自定义长整能量能力（long），用于突破 Forge {@code IEnergyStorage} 的 int 上限（2.14G）。
 *
 * <p>纯 GL 定义，<b>不依赖任何外部 mod</b>——没有任何 Mekanism 时，GL 设备之间用它即可进行
 * long 级（到 {@link Long#MAX_VALUE}）能量搬运。Mekanism {@code STRICT_ENERGY}(long) 与 Forge
 * {@code IEnergyStorage}(int) 作为额外兼容 / 回退通道。</p>
 *
 * <p>语义：{@link #insertEnergy}/{@link #extractEnergy} 返回「实际搬运量」（非剩余）。</p>
 */
public interface GLLongEnergyHandler {
    long getEnergyStored();

    long getMaxEnergyStored();

    /** 尝试插入最多 {@code maxInsert}，返回实际插入量。 */
    long insertEnergy(long maxInsert, boolean simulate);

    /** 尝试抽取最多 {@code maxExtract}，返回实际抽取量。 */
    long extractEnergy(long maxExtract, boolean simulate);

    boolean canExtract();

    boolean canReceive();
}