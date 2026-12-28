package com.example.fortunedie;

import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.Hand;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.network.simple.SimpleChannel;
import net.minecraftforge.registries.ForgeRegistries;

public class Network {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(FortuneDie.ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static class Roll {
        final ResourceLocation target;
        public Roll(ResourceLocation target) { this.target = target; }
    }

    public static class Result {
        final float roll, chance;
        public Result(float roll, float chance) { this.roll = roll; this.chance = chance; }
    }

    public static void register() {
        CHANNEL.registerMessage(0, Roll.class,
                (msg, buf) -> buf.writeResourceLocation(msg.target),
                buf -> new Roll(buf.readResourceLocation()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> roll(ctx.get().getSender(), msg.target));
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
    private static void roll(ServerPlayerEntity player, ResourceLocation id) {
        if (player == null || player.getHeldItemMainhand().getItem() != FortuneDie.DIE.get()) return;
        ItemStack stake = player.getHeldItemOffhand();
        Item target = ForgeRegistries.ITEMS.getValue(id);
        if (stake.isEmpty() || !Values.allowed(target) || target == stake.getItem()) return;

        float chance = (float) new Values(player.world.getRecipeManager()).chance(stake, target);
        float roll = player.getRNG().nextFloat();
        player.setHeldItem(Hand.OFF_HAND, roll < chance ? new ItemStack(target) : ItemStack.EMPTY);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Result(roll, chance));
    }
}
