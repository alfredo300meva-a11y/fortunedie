package com.example.fortunedie;

import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

@Mod(FortuneDie.ID)
public class FortuneDie {
    public static final String ID = "fortunedie";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final RegistryObject<Item> DIE = ITEMS.register("fortune_die",
            () -> new DieItem(new Item.Properties().group(ItemGroup.MISC).maxStackSize(1)));

    public FortuneDie() {
        ITEMS.register(FMLJavaModLoadingContext.get().getModEventBus());
        Network.register();
    }
}
