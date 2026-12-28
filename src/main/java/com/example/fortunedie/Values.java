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

        Set<Item> craftable = new HashSet<>();
        for (IRecipe<?> r : recipes.getRecipes()) {
            if (!r.getRecipeOutput().isEmpty()) craftable.add(r.getRecipeOutput().getItem());
        }

        values.putAll(base);
        for (Item item : ForgeRegistries.ITEMS.getValues()) {
            if (!craftable.contains(item) && !base.containsKey(item)) {
                int rarity = new ItemStack(item).getRarity().ordinal();
                values.put(item, 4.0 * Math.pow(8, rarity));
            }
        }

        // Repeat until no recipe gives a cheaper price (capped to stop loops).
        for (int pass = 0; pass < 20; pass++) {
            boolean changed = false;
            for (IRecipe<?> r : recipes.getRecipes()) {
                ItemStack out = r.getRecipeOutput();
                if (out.isEmpty() || base.containsKey(out.getItem())) continue;
                double cost = cost(r);
                if (cost <= 0) continue;
                double each = cost / out.getCount();
                Double old = values.get(out.getItem());
                if (old == null || each < old - 0.0001) {
                    values.put(out.getItem(), each);
                    changed = true;
                }
            }
            if (!changed) break;
        }

        // 1.16 smithing recipes don't list their ingredients, so handle vanilla netherite here.
        for (String part : new String[]{"sword", "pickaxe", "axe", "shovel", "hoe",
                "helmet", "chestplate", "leggings", "boots"}) {
            Item diamond = item("diamond_" + part);
            Item netherite = item("netherite_" + part);
            values.put(netherite, get(diamond) + get(item("netherite_ingot")));
        }
    }

    private double cost(IRecipe<?> recipe) {
        double total = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            ItemStack[] options = ingredient.getMatchingStacks();
            if (options.length == 0) continue;
            double cheapest = Double.MAX_VALUE;
            for (ItemStack option : options) {
                Double v = values.get(option.getItem());
                if (v != null) cheapest = Math.min(cheapest, v);
            }
            if (cheapest == Double.MAX_VALUE) return -1;
            total += cheapest;
        }
        return total;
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

    /** Chance (0.001 to 0.9) of turning the whole stake stack into one target. */
    public double chance(ItemStack stake, Item target) {
        double worth = get(stake.getItem()) * stake.getCount();
        if (stake.isDamageable()) {
            worth *= (double) (stake.getMaxDamage() - stake.getDamage()) / stake.getMaxDamage();
        }
        return Math.max(0.001, Math.min(0.9, 0.9 * worth / get(target)));
    }
}
