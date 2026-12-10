package net.fodoth.skina.goldenparadigm.api.multiblock.host;

/**
 * 能源端口普查的结果：最高等级，以及有多少端口处于该等级。
 *
 * <p>超频上限与能量预算都要读它，因此每次查询只计算一次，然后把这两个数字一起带走。</p>
 *
 * @param topTier  在场的最高能源端口等级；没有能源输入端口时为 0
 * @param topCount 处于该等级的端口数
 */
record GPEnergyCensus(int topTier, int topCount) {
    static final GPEnergyCensus NONE = new GPEnergyCensus(0, 0);
}
