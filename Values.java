package com.example.fortunedie;

import net.minecraft.item.*;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.RecipeManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

/** Prices items from raw material values plus recipes. Same result on client and server. */
public class Values {
    private static final Set<String> BANNED = new HashSet<>(Arrays.asList(
            "air", "bedrock", "barrier", "command_block", "chain_command_block",
            "repeating_command_block", "command_block_minecart", "structure_block",
            "structure_void", "jigsaw", "end_portal_frame", "spawner", "debug_stick",
            "knowledge_book", "enchanted_book", "written_book", "filled_map",
            "potion", "splash_potion", "lingering_potion", "tipped_arrow"));

    private final Map<Item, Double> values = new HashMap<>();

    public Values(RecipeManager recipes) {
        Map<Item, Double> base = new HashMap<>();
        put(base, "cobblestone", 1); put(base, "dirt", 1); put(base, "sand", 1);
        put(base, "oak_log", 4); put(base, "spruce_log", 4); put(base, "birch_log", 4);
        put(base, "jungle_log", 4); put(base, "acacia_log", 4); put(base, "dark_oak_log", 4);
        put(base, "coal", 8); put(base, "iron_ingot", 32); put(base, "gold_ingot", 64);
        put(base, "redstone", 8); put(base, "lapis_lazuli", 16); put(base, "quartz", 16);
        put(base, "diamond", 256); put(base, "emerald", 192); put(base, "ancient_debris", 700);
        put(base, "ender_pearl", 64); put(base, "blaze_rod", 96); put(base, "nether_star", 4000);
        put(base, "elytra", 3000); put(base, "dragon_egg", 10000); put(base, "totem_of_undying", 1500);

        put(base, "netherite_scrap", 750); put(base, "netherite_ingot", 3250);
        put(base, "netherite_block", 29250);

        // With ProjectE, work in EMC: scale our own numbers up, then let real EMC override them.
        double scale = Emc.PRESENT ? 32 : 1;
        base.replaceAll((item, value) -> value * scale);
        for (Item item : ForgeRegistries.ITEMS.getValues()) {
            long emc = Emc.of(item);
            if (emc > 0) base.put(item, (double) emc);
        }

        Map<Item, Double> fallback = new LinkedHashMap<>();
        for (Item item : ForgeRegistries.ITEMS.getValues()) {
            double guess = 4.0 * Math.pow(8, new ItemStack(item).getRarity().ordinal());
            // Unknown modded items are worth at least as much as iron.
            if (!item.getRegistryName().getNamespace().equals("minecraft")) guess = Math.max(guess, 32);
            fallback.put(item, guess * scale);
        }
        List<Pricing.Recipe<Item>> list = new ArrayList<>();
        for (IRecipe<?> r : recipes.getRecipes()) {
            ItemStack out = r.getRecipeOutput();
            if (out.isEmpty()) continue;
            List<List<Item>> slots = new ArrayList<>();
            for (Ingredient ingredient : r.getIngredients()) {
                List<Item> options = new ArrayList<>();
                for (ItemStack option : ingredient.getMatchingStacks()) options.add(option.getItem());
                if (!options.isEmpty()) slots.add(options);
            }
            if (!slots.isEmpty()) list.add(new Pricing.Recipe<>(out.getItem(), out.getCount(), slots));
        }
        values.putAll(Pricing.solve(base, fallback, list));

        // 1.16 smithing recipes don't list their ingredients, so handle vanilla netherite here.
        for (String part : new String[]{"sword", "pickaxe", "axe", "shovel", "hoe",
                "helmet", "chestplate", "leggings", "boots"}) {
            Item diamond = item("diamond_" + part);
            Item netherite = item("netherite_" + part);
            if (Emc.of(netherite) == 0) values.put(netherite, get(diamond) + get(item("netherite_ingot")));
        }
    }

    private static Item item(String name) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(name));
    }

    private static void put(Map<Item, Double> map, String name, double value) {
        map.put(item(name), value);
    }

    private double get(Item item) { return values.getOrDefault(item, 4.0); }

    public static boolean allowed(Item item) {
        return item != null && item != Items.AIR && !(item instanceof SpawnEggItem)
                && item != FortuneDie.DIE.get()
                && !BANNED.contains(item.getRegistryName().getPath());
    }

    /** Pity earned by losing this stake, in items of the target. */
    public double pityFor(ItemStack stake, int amount, Item target) {
        double worth = get(stake.getItem()) * amount;
        if (stake.isDamageable()) {
            worth *= (double) (stake.getMaxDamage() - stake.getDamage()) / stake.getMaxDamage();
        }
        return Pity.RATE * worth / get(target);
    }

    /** Chance (0.001 to 0.9) of turning "amount" of the stake into "wanted" of the target. */
    public double chance(ItemStack stake, int amount, Item target, int wanted, double pity) {
        double worth = get(stake.getItem()) * amount;
        if (stake.isDamageable()) {
            worth *= (double) (stake.getMaxDamage() - stake.getDamage()) / stake.getMaxDamage();
        }
        // Anything with "creative" in its ID is capped at 0.5%.
        double cap = target.getRegistryName().getPath().contains("creative") ? 0.005 : 0.9;
        return Math.max(0.001, Math.min(cap, 0.9 * (worth + pity * get(target)) / (get(target) * wanted)));
    }
}
