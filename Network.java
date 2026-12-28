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
    private static final String VERSION = "4";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(FortuneDie.ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static class Roll {
        final int slot, amount, wanted;
        final boolean each;
        final ResourceLocation stake, target;
        public Roll(int slot, ResourceLocation stake, int amount, ResourceLocation target, int wanted, boolean each) {
            this.each = each;
            this.slot = slot; this.stake = stake; this.amount = amount;
            this.target = target; this.wanted = wanted;
        }
    }

    public static class Result {
        final float roll, chance;
        final double pity;
        final int wins, rolls;
        public Result(float roll, float chance, double pity, int wins, int rolls) {
            this.wins = wins; this.rolls = rolls;
            this.roll = roll; this.chance = chance; this.pity = pity;
        }
    }

    /** Client asks with pity 0; server answers with the saved amount. */
    public static class PityAsk {
        final ResourceLocation target;
        public PityAsk(ResourceLocation target) { this.target = target; }
    }

    public static class PityInfo {
        final ResourceLocation target;
        final double pity;
        public PityInfo(ResourceLocation target, double pity) { this.target = target; this.pity = pity; }
    }

    public static void register() {
        CHANNEL.registerMessage(0, Roll.class,
                (m, buf) -> {
                    buf.writeVarInt(m.slot); buf.writeResourceLocation(m.stake); buf.writeVarInt(m.amount);
                    buf.writeResourceLocation(m.target); buf.writeVarInt(m.wanted); buf.writeBoolean(m.each);
                },
                buf -> new Roll(buf.readVarInt(), buf.readResourceLocation(), buf.readVarInt(),
                        buf.readResourceLocation(), buf.readVarInt(), buf.readBoolean()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> roll(ctx.get().getSender(), msg));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(1, Result.class,
                (msg, buf) -> { buf.writeFloat(msg.roll); buf.writeFloat(msg.chance); buf.writeDouble(msg.pity); buf.writeVarInt(msg.wins); buf.writeVarInt(msg.rolls); },
                buf -> new Result(buf.readFloat(), buf.readFloat(), buf.readDouble(), buf.readVarInt(), buf.readVarInt()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> RollScreen.showResult(msg)));
                    ctx.get().setPacketHandled(true);
                });
    }

    static {
        CHANNEL.registerMessage(2, PityAsk.class,
                (m, buf) -> buf.writeResourceLocation(m.target),
                buf -> new PityAsk(buf.readResourceLocation()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayerEntity player = ctx.get().getSender();
                        if (player != null) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                                new PityInfo(msg.target, Pity.get(player, msg.target)));
                    });
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(3, PityInfo.class,
                (m, buf) -> { buf.writeResourceLocation(m.target); buf.writeDouble(m.pity); },
                buf -> new PityInfo(buf.readResourceLocation(), buf.readDouble()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> RollScreen.showPity(msg.target, msg.pity)));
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

        Values values = new Values(player.world.getRecipeManager());
        double pity = Pity.get(player, msg.target);
        int rolls = msg.each ? msg.amount : 1;
        int perRoll = msg.each ? 1 : msg.amount;
        double earned = values.pityFor(stake, perRoll, target);
        int wins = 0;
        float shownRoll = 0, shownChance = 0; // the first win, or else the last loss
        for (int i = 0; i < rolls; i++) {
            float chance = (float) values.chance(stake, perRoll, target, msg.wanted, pity);
            float roll = player.getRNG().nextFloat();
            boolean won = roll < chance;
            if (wins == 0) { shownRoll = roll; shownChance = chance; }
            if (won) wins++;
            pity = won ? 0 : pity + earned;
        }
        Pity.set(player, msg.target, pity);
        stake.shrink(msg.amount);
        int left = wins * msg.wanted;
        while (left > 0) {
            ItemStack reward = new ItemStack(target, Math.min(left, new ItemStack(target).getMaxStackSize()));
            left -= reward.getCount();
            player.inventory.addItemStackToInventory(reward);
            if (!reward.isEmpty()) player.dropItem(reward, false);
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Result(shownRoll, shownChance, pity, wins, rolls));
    }
}
