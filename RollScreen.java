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
    private static final int COLS = 7, ROWS = 4, CELL = 18, RADIUS = 28, SPIN = 40, PARTY = 30;

    private final List<Item> shown = new ArrayList<>();
    private TextFieldWidget search;
    private Button button;
    private int slot = -1, amount = 1, wanted = 1;
    private Values values;
    private Item target;
    private int scroll, ticks;
    private float roll = -1, chance;
    private boolean waiting;
    private static boolean each; // remembered while the game is open
    private int wins, rolls, party;
    private double pity;

    private RollScreen() { super(new TranslationTextComponent("screen.fortunedie.title")); }

    private static String modeName() { return each ? "One roll per item" : "All in one roll"; }

    public static void open() { Minecraft.getInstance().displayGuiScreen(new RollScreen()); }

    public static void showPity(net.minecraft.util.ResourceLocation id, double pity) {
        Screen current = Minecraft.getInstance().currentScreen;
        if (current instanceof RollScreen) {
            RollScreen s = (RollScreen) current;
            if (s.target != null && id.equals(s.target.getRegistryName())) s.pity = pity;
        }
    }

    public static void showResult(Network.Result result) {
        Screen current = Minecraft.getInstance().currentScreen;
        if (current instanceof RollScreen) {
            RollScreen s = (RollScreen) current;
            s.roll = result.roll;
            s.pity = result.pity;
            s.chance = result.chance;
            s.wins = result.wins;
            s.rolls = result.rolls;
            s.party = 0;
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
        addButton(new Button(width / 2 + 40, top() + 176, 116, 20, new StringTextComponent(modeName()), b -> {
            if (busy()) return;
            each = !each;
            roll = -1;
            b.setMessage(new StringTextComponent(modeName()));
        }));
        button = addButton(new Button(width / 2 + 40, top() + 152, 116, 20,
                new TranslationTextComponent("screen.fortunedie.roll"), b -> {
            waiting = true;
            roll = -1;
            Network.CHANNEL.sendToServer(new Network.Roll(slot, stake().getItem().getRegistryName(),
                    amount, target.getRegistryName(), wanted, each));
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
        if (party > 0) party--;
        if (roll >= 0 && ticks < SPIN && ++ticks == SPIN && wins > 0 && chance <= 0.10F) {
            party = PARTY; // a long shot came in
            minecraft.player.playSound(net.minecraft.util.SoundEvents.ENTITY_PLAYER_LEVELUP, 0.7F, 1.2F);
        }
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
                pity = 0;
                Network.CHANNEL.sendToServer(new Network.PityAsk(clicked.getRegistryName()));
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
        int per = each ? 1 : amount;
        float odds = roll >= 0 ? chance : ready ? (float) values.chance(stake, per, target, wanted, pity) : 0;

        // "point" is the part of the wheel under the pointer. It eases to a stop on the roll.
        float point = 0;
        if (roll >= 0) {
            float t = Math.min(1F, (ticks + (spinning() ? partial : 0)) / SPIN);
            point = (roll + 3 * (1 - t) * (1 - t) * (1 - t)) % 1F;
        }
        int cx = width / 2, cy = y + 172;
        wheel(ms, cx, cy, odds, point);

        String status = !ready && roll < 0 ? "Pick stake + target" : String.format("Chance: %.1f%%", odds * 100);
        String extra = "";
        if (roll >= 0) {
            if (spinning()) status = "Rolling...";
            else if (rolls > 1) status = "Won " + wins + " of " + rolls;
            else status = wins > 0 ? "You won!" : "Stake lost.";
        } else if (ready) {
            double bonus = odds - values.chance(stake, per, target, wanted, 0);
            extra = String.format("Pity +%.1f%%", bonus * 100);
            if (each) status += " x" + amount;
        }
        drawString(ms, font, status, l, y + 160, 0xFFFFFF);
        drawString(ms, font, extra, l, y + 174, 0xAAAAAA);

        button.active = ready && !busy();
        super.render(ms, mx, my, partial);

        Item hovered = itemAt(mx, my);
        if (hovered != null) renderTooltip(ms, new ItemStack(hovered).getDisplayName(), mx, my);
        int over = slotUnder(mx, my);
        if (over >= 0 && !minecraft.player.inventory.getStackInSlot(over).isEmpty())
            renderTooltip(ms, minecraft.player.inventory.getStackInSlot(over).getDisplayName(), mx, my);
        if (party > 0) confetti(ms, width / 2, y + 172, PARTY - party + partial);
    }

    /** Green is the winning share. Drawn as horizontal strips. */
    private void wheel(MatrixStack ms, int cx, int cy, float odds, float point) {
        for (int dy = -RADIUS; dy <= RADIUS; dy++) {
            int half = (int) Math.sqrt(RADIUS * RADIUS - dy * dy);
            int start = -half, colour = 0;
            for (int dx = -half; dx <= half + 1; dx++) {
                int next = 0;
                if (dx <= half) {
                    double turn = Math.atan2(dx, -dy) / (2 * Math.PI) + 1 + point;
                    next = dx * dx + dy * dy < 36 ? 0xFFE0B030
                            : turn % 1 < odds ? 0xFF30A040 : 0xFF802020;
                }
                if (next != colour) {
                    if (colour != 0) fill(ms, cx + start, cy + dy, cx + dx, cy + dy + 1, colour);
                    start = dx;
                    colour = next;
                }
            }
        }
        for (int i = 0; i < 6; i++) // pointer
            fill(ms, cx - 5 + i, cy - RADIUS - 5 + i, cx + 6 - i, cy - RADIUS - 4 + i, 0xFFFFFFFF);
    }

    private void confetti(MatrixStack ms, int cx, int cy, float t) {
        int[] colours = {0xFFFFD040, 0xFF40D0FF, 0xFFFF60A0, 0xFF60E060};
        Random random = new Random(7);
        ms.push();
        ms.translate(0, 0, 500); // above item icons
        for (int i = 0; i < 80; i++) {
            float vx = random.nextFloat() * 10 - 5, vy = -random.nextFloat() * 7 - 1;
            int px = cx + (int) (vx * t), py = cy + (int) (vy * t + 0.2F * t * t);
            fill(ms, px, py, px + 3, py + 3, colours[i % colours.length]);
        }
        drawCenteredString(ms, font, "LUCKY WIN!", cx, cy - 50, 0xFFD040);
        ms.pop();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
