package com.example.fortunedie;

import com.mojang.blaze3d.matrix.MatrixStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

/** Your inventory on the left, searchable targets on the right, odds underneath. */
public class RollScreen extends Screen {
    private static final int COLS = 7, ROWS = 4, CELL = 18, BAR = 240, SPIN = 40;

    private final List<Item> shown = new ArrayList<>();
    private TextFieldWidget search;
    private Button button;
    private int slot = -1, amount = 1, wanted = 1;
    private Values values;
    private Item target;
    private int scroll, ticks;
    private float roll = -1, chance;
    private boolean waiting;

    private RollScreen() { super(new TranslationTextComponent("screen.fortunedie.title")); }

    public static void open() { Minecraft.getInstance().displayGuiScreen(new RollScreen()); }

    public static void showResult(float roll, float chance) {
        Screen current = Minecraft.getInstance().currentScreen;
        if (current instanceof RollScreen) {
            RollScreen s = (RollScreen) current;
            s.roll = roll;
            s.chance = chance;
            s.ticks = 0;
            s.waiting = false;
        }
    }

    private int left() { return width / 2 - 158; }
    private int right() { return width / 2 + 32; }
    private int top() { return height / 2 - 105; }
    private boolean busy() { return waiting || spinning(); }

    private ItemStack stake() {
        return slot < 0 ? ItemStack.EMPTY : minecraft.player.inventory.getStackInSlot(slot);
    }

    /** Grid positions 0-26 are the backpack, 27-35 the hotbar, then the off hand. */
    private static int slotAt(int cell) { return cell < 27 ? cell + 9 : cell < 36 ? cell - 27 : 40; }

    private void clamp() {
        amount = Math.max(1, Math.min(amount, Math.max(1, stake().getCount())));
        int max = target == null ? 1 : new ItemStack(target).getMaxStackSize();
        wanted = Math.max(1, Math.min(wanted, max));
    }

    private void quantityButtons(int x, boolean isStake) {
        String[] labels = {"-", "+", "Max"};
        int[] offsets = {0, 52, 74};
        for (int i = 0; i < 3; i++) {
            final int kind = i;
            addButton(new Button(x + offsets[i], top() + 120, i == 2 ? 30 : 20, 20,
                    new StringTextComponent(labels[i]), b -> {
                if (busy()) return;
                int step = hasShiftDown() ? 8 : 1;
                int change = kind == 0 ? -step : kind == 1 ? step : 64;
                if (isStake) amount += change; else wanted += change;
                roll = -1;
                clamp();
            }));
        }
    }

    @Override
    protected void init() {
        values = new Values(minecraft.world.getRecipeManager());
        search = new TextFieldWidget(font, right(), top() + 24, COLS * CELL, 16, new StringTextComponent("search"));
        search.setResponder(text -> filter(text));
        children.add(search);
        setFocusedDefault(search);
        quantityButtons(left(), true);
        quantityButtons(right(), false);
        button = addButton(new Button(width / 2 - 50, top() + 184, 100, 20,
                new TranslationTextComponent("screen.fortunedie.roll"), b -> {
            waiting = true;
            roll = -1;
            Network.CHANNEL.sendToServer(new Network.Roll(slot, stake().getItem().getRegistryName(),
                    amount, target.getRegistryName(), wanted));
        }));
        filter("");
    }

    private void filter(String text) {
        String q = text.toLowerCase(Locale.ROOT);
        shown.clear();
        scroll = 0;
        for (Item item : ForgeRegistries.ITEMS.getValues()) {
            if (Values.allowed(item) && (new ItemStack(item).getDisplayName().getString().toLowerCase(Locale.ROOT).contains(q)
                    || item.getRegistryName().toString().contains(q))) {
                shown.add(item);
            }
        }
    }

    private boolean spinning() { return roll >= 0 && ticks < SPIN; }

    @Override
    public void tick() {
        search.tick();
        if (roll >= 0 && ticks < SPIN) ticks++;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        int max = Math.max(0, (shown.size() + COLS - 1) / COLS - ROWS);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(delta)));
        return true;
    }

    private Item itemAt(double x, double y) {
        int col = (int) Math.floor((x - right()) / CELL);
        int row = (int) Math.floor((y - top() - 44) / CELL);
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) return null;
        int index = (scroll + row) * COLS + col;
        return index < shown.size() ? shown.get(index) : null;
    }

    private int slotUnder(double x, double y) {
        int col = (int) Math.floor((x - left()) / CELL);
        int row = (int) Math.floor((y - top() - 26) / CELL);
        if (col < 0 || col >= 9 || row < 0 || row >= 5) return -1;
        int cell = row * 9 + col;
        return cell < 37 ? slotAt(cell) : -1;
    }

    @Override
    public boolean mouseClicked(double x, double y, int mouseButton) {
        if (!busy()) {
            int picked = slotUnder(x, y);
            if (picked >= 0) {
                ItemStack in = minecraft.player.inventory.getStackInSlot(picked);
                if (!in.isEmpty() && in.getItem() != FortuneDie.DIE.get()) {
                    slot = picked;
                    amount = 1;
                    roll = -1;
                }
                return true;
            }
            Item clicked = itemAt(x, y);
            if (clicked != null) {
                target = clicked;
                wanted = 1;
                roll = -1;
                return true;
            }
        }
        return super.mouseClicked(x, y, mouseButton);
    }

    private void cell(MatrixStack ms, int x, int y, ItemStack stack, boolean selected) {
        fill(ms, x, y, x + 17, y + 17, selected ? 0xFFE0B030 : 0x80606060);
        if (stack.isEmpty()) return;
        itemRenderer.renderItemAndEffectIntoGUI(stack, x, y);
        itemRenderer.renderItemOverlays(font, stack, x, y);
    }

    @Override
    public void render(MatrixStack ms, int mx, int my, float partial) {
        renderBackground(ms);
        clamp();
        int l = left(), r = right(), y = top();
        fill(ms, l - 6, y - 4, r + COLS * CELL + 6, y + 210, 0xE0201828);
        drawCenteredString(ms, font, title, width / 2, y + 2, 0xFFE0B030);
        drawString(ms, font, "Your stake", l, y + 14, 0xFFFFFF);
        drawString(ms, font, "You want", r, y + 14, 0xFFFFFF);
        search.render(ms, mx, my, partial);

        for (int i = 0; i < 37; i++) {
            int s = slotAt(i);
            cell(ms, l + i % 9 * CELL, y + 26 + i / 9 * CELL,
                    minecraft.player.inventory.getStackInSlot(s), s == slot);
        }
        for (int i = 0; i < COLS * ROWS; i++) {
            int index = scroll * COLS + i;
            if (index >= shown.size()) break;
            cell(ms, r + i % COLS * CELL, y + 44 + i / COLS * CELL,
                    new ItemStack(shown.get(index)), shown.get(index) == target);
        }
        drawCenteredString(ms, font, "x" + amount, l + 36, y + 126, 0xFFFFFF);
        drawCenteredString(ms, font, "x" + wanted, r + 36, y + 126, 0xFFFFFF);

        ItemStack stake = stake();
        boolean ready = !stake.isEmpty() && target != null && target != stake.getItem();
        float odds = roll >= 0 ? chance : ready ? (float) values.chance(stake, amount, target, wanted) : 0;

        int bx = width / 2 - BAR / 2, by = y + 152;
        fill(ms, bx, by, bx + BAR, by + 12, 0xFF802020);
        fill(ms, bx, by, bx + Math.round(BAR * odds), by + 12, 0xFF30A040);

        String status = !ready ? "Pick a stake and a different target"
                : String.format("Chance: %.1f%%", odds * 100);
        if (roll >= 0) {
            float t = Math.min(1F, (ticks + (spinning() ? partial : 0)) / SPIN);
            float eased = 1 - (1 - t) * (1 - t) * (1 - t);
            int marker = bx + Math.round(BAR * (((2 + roll) * eased) % 1F));
            fill(ms, marker - 1, by - 3, marker + 1, by + 15, 0xFFFFFFFF);
            status = spinning() ? "Rolling..." : roll < chance ? "You won!" : "You lost the stake.";
        }
        drawCenteredString(ms, font, status, width / 2, by + 18, 0xFFFFFF);

        button.active = ready && !busy();
        super.render(ms, mx, my, partial);

        Item hovered = itemAt(mx, my);
        if (hovered != null) renderTooltip(ms, new ItemStack(hovered).getDisplayName(), mx, my);
        int over = slotUnder(mx, my);
        if (over >= 0 && !minecraft.player.inventory.getStackInSlot(over).isEmpty())
            renderTooltip(ms, minecraft.player.inventory.getStackInSlot(over).getDisplayName(), mx, my);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
