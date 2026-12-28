package com.example.fortunedie;

import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.network.simple.SimpleChannel;
import net.minecraftforge.registries.ForgeRegistries;

public class Network {
    private static final String VERSION = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(FortuneDie.ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static class Roll {
        final int slot, amount, wanted;
        final ResourceLocation stake, target;
        public Roll(int slot, ResourceLocation stake, int amount, ResourceLocation target, int wanted) {
            this.slot = slot; this.stake = stake; this.amount = amount;
            this.target = target; this.wanted = wanted;
        }
    }

    public static class Result {
        final float roll, chance;
        public Result(float roll, float chance) { this.roll = roll; this.chance = chance; }
    }

    public static void register() {
        CHANNEL.registerMessage(0, Roll.class,
                (m, buf) -> {
                    buf.writeVarInt(m.slot); buf.writeResourceLocation(m.stake); buf.writeVarInt(m.amount);
                    buf.writeResourceLocation(m.target); buf.writeVarInt(m.wanted);
                },
                buf -> new Roll(buf.readVarInt(), buf.readResourceLocation(), buf.readVarInt(),
                        buf.readResourceLocation(), buf.readVarInt()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> roll(ctx.get().getSender(), msg));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(1, Result.class,
                (msg, buf) -> { buf.writeFloat(msg.roll); buf.writeFloat(msg.chance); },
                buf -> new Result(buf.readFloat(), buf.readFloat()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> RollScreen.showResult(msg.roll, msg.chance)));
                    ctx.get().setPacketHandled(true);
                });
    }

    /** Server side: validates everything, then rolls. */
    private static void roll(ServerPlayerEntity player, Roll msg) {
        if (player == null || player.getHeldItemMainhand().getItem() != FortuneDie.DIE.get()) return;
        if (!(msg.slot >= 0 && msg.slot < 36 || msg.slot == 40)) return;
        ItemStack stake = player.inventory.getStackInSlot(msg.slot);
        Item target = ForgeRegistries.ITEMS.getValue(msg.target);
        if (stake.isEmpty() || stake.getItem() == FortuneDie.DIE.get() || !Values.allowed(target)) return;
        if (!msg.stake.equals(stake.getItem().getRegistryName()) || target == stake.getItem()) return;
        if (msg.amount < 1 || msg.amount > stake.getCount()) return;
        if (msg.wanted < 1 || msg.wanted > new ItemStack(target).getMaxStackSize()) return;

        float chance = (float) new Values(player.world.getRecipeManager())
                .chance(stake, msg.amount, target, msg.wanted);
        float roll = player.getRNG().nextFloat();
        stake.shrink(msg.amount);
        if (roll < chance) {
            ItemStack reward = new ItemStack(target, msg.wanted);
            player.inventory.addItemStackToInventory(reward);
            if (!reward.isEmpty()) player.dropItem(reward, false);
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Result(roll, chance));
    }
}
