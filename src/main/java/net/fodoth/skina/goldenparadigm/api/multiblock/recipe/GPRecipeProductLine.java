package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

/** 反应的一项输出，附单次合成的产量。 */
public record GPRecipeProductLine(GPRecipeStack stack, long amountPerCraft, int processingTime) {

    /** 每秒产量，由单次产量与合成耗时换算。 */
    public double perSecond() {
        if (this.processingTime <= 0) {
            return 0.0D;
        }
        return this.amountPerCraft * 20.0D / this.processingTime;
    }
}
