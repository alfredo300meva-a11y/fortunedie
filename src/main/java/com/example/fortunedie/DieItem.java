package com.example.fortunedie;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

public class DieItem extends Item {
    public DieItem(Properties properties) { super(properties); }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, PlayerEntity player, Hand hand) {
        ItemStack die = player.getHeldItem(hand);
        if (hand != Hand.MAIN_HAND) return ActionResult.resultPass(die);
        if (world.isRemote) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RollScreen.open());
        }
        return ActionResult.resultSuccess(die);
    }
}
