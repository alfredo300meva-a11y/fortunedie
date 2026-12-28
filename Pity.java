package com.example.fortunedie;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;

/** Saved per player and per target, measured in "items of that target". Survives death and restarts. */
final class Pity {
    /** Share of a lost stake's value that is banked. Above 0.11, gambling would profit over time. */
    static final double RATE = 0.1;
    private static final String KEY = "fortunedie_pity";

    static double get(PlayerEntity player, ResourceLocation target) {
        return player.getPersistentData().getCompound(PlayerEntity.PERSISTED_NBT_TAG)
                .getCompound(KEY).getDouble(target.toString());
    }

    static void set(PlayerEntity player, ResourceLocation target, double value) {
        CompoundNBT saved = player.getPersistentData().getCompound(PlayerEntity.PERSISTED_NBT_TAG);
        CompoundNBT pity = saved.getCompound(KEY);
        pity.putDouble(target.toString(), value);
        saved.put(KEY, pity);
        player.getPersistentData().put(PlayerEntity.PERSISTED_NBT_TAG, saved);
    }
}
