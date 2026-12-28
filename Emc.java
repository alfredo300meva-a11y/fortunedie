package com.example.fortunedie;

import net.minecraft.item.Item;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/** Optional ProjectE link, by reflection so the mod builds and runs without ProjectE. */
final class Emc {
    private static Object proxy;
    private static Method getValue;
    static final boolean PRESENT = connect();

    private static boolean connect() {
        if (!ModList.get().isLoaded("projecte")) return false;
        try {
            proxy = Class.forName("moze_intel.projecte.api.ProjectEAPI").getMethod("getEMCProxy").invoke(null);
            getValue = Class.forName("moze_intel.projecte.api.proxy.IEMCProxy").getMethod("getValue", Item.class);
            return proxy != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** The item's EMC, or 0 if it has none. */
    static long of(Item item) {
        if (!PRESENT) return 0;
        try {
            return (Long) getValue.invoke(proxy, item);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }
}
