package com.ashbill.yukisaki.compat.cauldron;
public interface MilkAccess {
    /** -1 for an unmanaged tank; otherwise exact mB (milkshakes use 250 per serving). */
    int yukisaki$milkAmount();
    void yukisaki$setMilkAmount(int amount);
    String yukisaki$content();
    int yukisaki$capacity();
    void yukisaki$setContent(String content, int amount, int capacity);
    void yukisaki$markGlowing();
    void yukisaki$setMappedFluid(net.mehvahdjukaar.moonlight.api.fluids.SoftFluidStack fluid, int amount);
}
