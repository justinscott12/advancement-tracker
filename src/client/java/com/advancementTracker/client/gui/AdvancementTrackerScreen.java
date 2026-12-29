package com.advancementTracker.client.gui;

import com.advancementTracker.data.AdvancementRequirements.Category;
import com.advancementTracker.data.PlayerTrackingData;
import com.advancementTracker.manager.ClientDataManager;
import com.advancementTracker.network.AdvancementTrackerClientNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class AdvancementTrackerScreen extends Screen {
    private static final int BUTTON_WIDTH = 200;
    private static final int BUTTON_HEIGHT = 20;
    private static final int LINE_HEIGHT = 11;
    private static final int COLUMN_GAP = 12;
    private static final int MAX_COLUMNS = 4;
    private static final int SCROLLBAR_WIDTH = 4;

    private static final Category[] CATEGORIES = Category.values();

    private int currentCategory = 0;
    /** First visible row of the grid. */
    private int scrollRow = 0;
    /** Rows that don't fit on screen; recomputed every frame. */
    private int maxScrollRow = 0;

    // Bounds of the item list, recomputed every frame, used for mouse-wheel hit testing.
    private int listX0, listY0, listX1, listY1;

    private record Entry(String text, boolean done) {}

    public AdvancementTrackerScreen() {
        super(Component.literal("Advancement Tracker"));
    }

    @Override
    protected void init() {
        super.init();

        // Ask for fresh data (including vanilla progress) every time the screen opens.
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.getConnection() != null) {
            AdvancementTrackerClientNetworking.requestPlayerData(client.player.getUUID());
        }

        int startX = 10;
        int startY = 30;
        for (int i = 0; i < CATEGORIES.length; i++) {
            final int categoryIndex = i;
            this.addRenderableWidget(Button.builder(
                            Component.literal(CATEGORIES[i].title),
                            btn -> {
                                currentCategory = categoryIndex;
                                scrollRow = 0;
                            })
                    .bounds(startX, startY + i * 25, BUTTON_WIDTH, BUTTON_HEIGHT)
                    .build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("Close"), btn -> this.onClose())
                .bounds(this.width / 2 - 50, this.height - 30, 100, 20)
                .build());
    }

    // 26.4: mouse position and partial ticks moved onto the extractor
    // (extractor.mouseX()/mouseY()/partialTicks()), so they're no longer parameters.
    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor) {
        super.extractRenderState(extractor);
        renderCategoryContent(extractor);
    }

    private void renderCategoryContent(GuiGraphicsExtractor extractor) {
        int startX = 10 + BUTTON_WIDTH + 12;
        int rightEdge = this.width - 10;
        int titleY = 32;

        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            extractor.text(this.font, Component.literal("Player not available."), startX, titleY, 0xFFFFFFFF, true);
            return;
        }

        PlayerTrackingData data = ClientDataManager.getPlayerData(client.player.getUUID());
        if (data == null) {
            data = new PlayerTrackingData(client.player.getUUID());
        }

        Category category = CATEGORIES[currentCategory];
        List<Identifier> required = category.requirements(data);
        Set<Identifier> completed = category.completed(data);

        List<Entry> entries = new ArrayList<>(required.size());
        int doneCount = 0;
        for (Identifier id : required) {
            boolean done = completed.contains(id);
            if (done) doneCount++;
            entries.add(new Entry((done ? "✓ " : "✗ ") + displayName(category, id), done));
        }

        extractor.text(this.font,
                Component.literal("Category: " + category.title).withStyle(ChatFormatting.YELLOW),
                startX, titleY, 0xFFFFFFFF, true);
        extractor.text(this.font,
                Component.literal("Progress: " + doneCount + "/" + required.size()).withStyle(ChatFormatting.AQUA),
                startX, titleY + 14, 0xFFFFFFFF, true);

        listX0 = startX;
        listY0 = titleY + 34;
        listX1 = rightEdge;
        listY1 = this.height - 40;

        if (entries.isEmpty()) {
            maxScrollRow = 0;
            extractor.text(this.font, Component.literal("No items in this category yet."), listX0, listY0, 0xFF888888, true);
            return;
        }

        // Size columns to the widest entry so names aren't cut off; use as many as fit.
        int widest = 0;
        for (Entry entry : entries) widest = Math.max(widest, this.font.width(entry.text()));
        int availableWidth = Math.max(1, listX1 - listX0 - SCROLLBAR_WIDTH - 4);
        int columns = Math.max(1, Math.min(MAX_COLUMNS, (availableWidth + COLUMN_GAP) / (widest + COLUMN_GAP)));
        int columnWidth = columns == 1 ? availableWidth : widest + COLUMN_GAP;

        // Fill columns top-to-bottom so the list reads alphabetically down each column;
        // scrolling moves every column together by whole rows.
        int visibleRows = Math.max(1, (listY1 - listY0) / LINE_HEIGHT);
        int totalRows = (entries.size() + columns - 1) / columns;
        maxScrollRow = Math.max(0, totalRows - visibleRows);
        scrollRow = Math.min(Math.max(scrollRow, 0), maxScrollRow);

        for (int i = 0; i < entries.size(); i++) {
            int column = i / totalRows;
            int row = i % totalRows - scrollRow;
            if (row < 0 || row >= visibleRows) continue;

            Entry entry = entries.get(i);
            String text = entry.text();
            // Only a single column on a very narrow screen can still be too tight.
            if (this.font.width(text) > columnWidth) {
                while (text.length() > 1 && this.font.width(text + "...") > columnWidth) {
                    text = text.substring(0, text.length() - 1);
                }
                text = text + "...";
            }
            int color = entry.done() ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(text),
                    listX0 + column * columnWidth, listY0 + row * LINE_HEIGHT, color, true);
        }

        if (maxScrollRow > 0) {
            int trackX = listX1 - SCROLLBAR_WIDTH;
            int trackTop = listY0;
            int trackBottom = listY0 + visibleRows * LINE_HEIGHT;
            int trackHeight = trackBottom - trackTop;
            int thumbHeight = Math.max(10, trackHeight * visibleRows / totalRows);
            int thumbTop = trackTop + (trackHeight - thumbHeight) * scrollRow / maxScrollRow;
            extractor.fill(trackX, trackTop, listX1, trackBottom, 0x40FFFFFF);
            extractor.fill(trackX, thumbTop, listX1, thumbTop + thumbHeight, 0xC0FFFFFF);
            extractor.text(this.font,
                    Component.literal("Scroll for more (" + (scrollRow + 1) + "-"
                            + Math.min(totalRows, scrollRow + visibleRows) + " of " + totalRows + " rows)"),
                    listX0, trackBottom + 3, 0xFF888888, true);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScrollRow > 0 && mouseX >= listX0 && mouseX <= listX1 && mouseY >= listY0 && mouseY <= listY1) {
            int step = scrollY > 0 ? -1 : scrollY < 0 ? 1 : 0;
            scrollRow = Math.min(Math.max(scrollRow + step * 3, 0), maxScrollRow);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** Use the game's own name for biomes, items and mobs; fall back to a title-cased id. */
    private static String displayName(Category category, Identifier id) {
        if (category.langPrefix != null) {
            Language language = Language.getInstance();
            String key = category.langPrefix + "." + id.getNamespace() + "." + id.getPath();
            if (language.has(key)) return language.getOrDefault(key);
            if (category.langPrefix.equals("item")) {
                String blockKey = "block." + id.getNamespace() + "." + id.getPath();
                if (language.has(blockKey)) return language.getOrDefault(blockKey);
            }
        }
        return formatName(id.getPath());
    }

    private static String formatName(String name) {
        StringBuilder result = new StringBuilder();
        for (String word : name.split("_")) {
            if (word.isEmpty()) continue;
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase());
        }
        return result.toString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
