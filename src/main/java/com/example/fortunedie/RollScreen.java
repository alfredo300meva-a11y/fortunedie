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

/** Searchable item grid on top, odds bar underneath. */
public class RollScreen extends Screen {
    private static final int COLS = 9, ROWS = 4, CELL = 20, BAR = 180, SPIN = 40;

    private final List<Item> shown = new ArrayList<>();
    private TextFieldWidget search;
    private Button button;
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

    private int left() { return width / 2 - COLS * CELL / 2; }
    private int top() { return height / 2 - 80; }

    @Override
    protected void init() {
        values = new Values(minecraft.world.getRecipeManager());
        search = new TextFieldWidget(font, left(), top(), COLS * CELL, 16, new StringTextComponent("search"));
        search.setResponder(text -> filter(text));
        children.add(search);
        setFocusedDefault(search);
        button = addButton(new Button(width / 2 - 50, top() + 148, 100, 20,
                new TranslationTextComponent("screen.fortunedie.roll"), b -> {
            waiting = true;
            roll = -1;
            Network.CHANNEL.sendToServer(new Network.Roll(target.getRegistryName()));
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
        int col = (int) Math.floor((x - left()) / CELL);
        int row = (int) Math.floor((y - top() - 22) / CELL);
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) return null;
        int index = (scroll + row) * COLS + col;
        return index < shown.size() ? shown.get(index) : null;
    }

    @Override
    public boolean mouseClicked(double x, double y, int mouseButton) {
        Item clicked = itemAt(x, y);
        if (clicked != null && !spinning() && !waiting) {
            target = clicked;
            roll = -1;
            return true;
        }
        return super.mouseClicked(x, y, mouseButton);
    }

    @Override
    public void render(MatrixStack ms, int mx, int my, float partial) {
        renderBackground(ms);
        int x = left(), y = top();
        search.render(ms, mx, my, partial);

        for (int i = 0; i < COLS * ROWS; i++) {
            int index = scroll * COLS + i;
            if (index >= shown.size()) break;
            int cx = x + i % COLS * CELL, cy = y + 22 + i / COLS * CELL;
            fill(ms, cx, cy, cx + 18, cy + 18, shown.get(index) == target ? 0xFFE0B030 : 0x80404040);
            itemRenderer.renderItemAndEffectIntoGUI(new ItemStack(shown.get(index)), cx + 1, cy + 1);
        }

        ItemStack stake = minecraft.player.getHeldItemOffhand();
        boolean ready = !stake.isEmpty() && target != null && target != stake.getItem();
        float odds = roll >= 0 ? chance : ready ? (float) values.chance(stake, target) : 0;

        int bx = width / 2 - BAR / 2, by = y + 122;
        fill(ms, bx, by, bx + BAR, by + 10, 0xFF802020);
        fill(ms, bx, by, bx + Math.round(BAR * odds), by + 10, 0xFF30A040);

        String status = stake.isEmpty() ? "Put your stake in your off hand"
                : target == null ? "Pick a target"
                : String.format("Chance: %.1f%%", odds * 100);
        if (roll >= 0) {
            float t = Math.min(1F, (ticks + (spinning() ? partial : 0)) / SPIN);
            float eased = 1 - (1 - t) * (1 - t) * (1 - t);
            float travel = (2 + roll) * eased;
            int marker = bx + Math.round(BAR * (travel % 1F));
            fill(ms, marker - 1, by - 4, marker + 1, by + 14, 0xFFFFFFFF);
            status = spinning() ? "Rolling..." : roll < chance ? "You won!" : "You lost the stake.";
        }
        drawCenteredString(ms, font, status, width / 2, by + 14, 0xFFFFFF);

        button.active = ready && !spinning() && !waiting;
        super.render(ms, mx, my, partial);

        Item hovered = itemAt(mx, my);
        if (hovered != null) renderTooltip(ms, new ItemStack(hovered).getDisplayName(), mx, my);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
