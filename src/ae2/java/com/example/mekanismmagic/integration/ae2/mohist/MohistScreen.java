package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.client.AEKeyRendering;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.core.definitions.AEItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.jetbrains.annotations.Nullable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static com.example.mekanismmagic.integration.ae2.mohist.MohistConsoleSkin.*;

final class MohistScreen extends AbstractContainerScreen<MohistMenu> {
    private static final String KEY = "gui.mekanism_magic.mohist.";
    private static final int CONSOLE_HEIGHT = 196;
    private static final int LEFT = 40, RIGHT = 308;
    private final List<Button> controls = new ArrayList<>();
    private final MohistStructurePlan plan = new MohistStructurePlan();
    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.ROOT);
    private final Component heading;
    private final PatternPreview[] previews = new PatternPreview[MohistCoreBlockEntity.PATTERN_SLOTS];
    private int shownPage = -1;

    MohistScreen(MohistMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        heading = title.copy().withStyle(ChatFormatting.BOLD);
        imageWidth = MohistMenu.VAULT_WIDTH;
        imageHeight = panelHeight();
    }

    static Component label(String key, Object... args) { return Component.translatable(KEY + key, args); }

    private int panelHeight() {
        return menu.page() == MohistMenu.PATTERNS ? MohistMenu.VAULT_HEIGHT : CONSOLE_HEIGHT;
    }

    @Override protected void init() {
        imageHeight = panelHeight();
        super.init();
        shownPage = -1;
        controls.clear();
        refresh();
    }

    @Override protected void containerTick() {
        super.containerTick();
        refresh();
    }

    private void refresh() {
        if (shownPage != menu.page()) rebuild();
        if (shownPage == MohistMenu.STRUCTURE) plan.update(minecraft.level, menu.position(), menu.missing);
    }

    private void rebuild() {
        shownPage = menu.page();
        imageHeight = panelHeight();
        leftPos = (width - imageWidth) / 2;
        topPos = (height - imageHeight) / 2;
        for (var control : controls) removeWidget(control);
        controls.clear();

        nav(MohistMenu.OVERVIEW, "overview", "nav_overview", Icon.OVERVIEW);
        nav(MohistMenu.PATTERNS, "patterns", "nav_patterns", Icon.PATTERNS);
        nav(MohistMenu.RESOURCES, "resources", "nav_resources", Icon.MAGIC);
        nav(MohistMenu.STRUCTURE, "structure", "nav_structure", Icon.STRUCTURE);

        if (shownPage == MohistMenu.RESOURCES) {
            setting(40, "interval", MohistMenu.INTERVAL, () -> label("ticks", MohistResources.INTERVALS[menu.interval]));
            setting(68, "rate", MohistMenu.RATE, () -> Component.literal(numbers.format(MohistResources.RATES[menu.rate])));
            setting(96, "limit", MohistMenu.LIMIT, () -> label("stock_preset." + menu.limit));
            control(164, 133, 140, 21, "toggle", Kind.ACTION, () -> menu.enabled != 0 ? Icon.PAUSE : Icon.PLAY,
                    () -> label(menu.enabled != 0 ? "pause_generation" : "start_generation"), () -> false, MohistMenu.ENABLE);
        } else if (shownPage == MohistMenu.STRUCTURE) {
            control(181, 103, 122, 22, "build", Kind.ACTION, () -> Icon.BUILD, () -> label("build"), () -> false, MohistMenu.BUILD);
            control(181, 131, 122, 21, "projection", Kind.SECONDARY, () -> Icon.PROJECT,
                    () -> label(MohistClient.projectionActive(menu.position()) ? "hide_projection" : "show_projection"),
                    () -> MohistClient.projectionActive(menu.position()), -1);
        }
    }

    private void nav(int page, String name, String shortName, Icon symbol) {
        // Center the dock on the viewport so switching to the taller vault keeps the destinations under the pointer.
        int y = (imageHeight - 136) / 2 + 1 + page * 34;
        control(2, y, SPINE - 2, 30, name, Kind.NAVIGATION, () -> symbol,
                () -> label(shortName), () -> menu.page() == page, page);
    }

    private void setting(int y, String name, int id, Supplier<Component> value) {
        control(164, y, 140, 23, name, Kind.SETTING, () -> Icon.NEXT, value, () -> false, id);
    }

    private void control(int x, int y, int w, int h, String name, Kind kind, Supplier<Icon> symbol,
                         Supplier<Component> value, BooleanSupplier selected, int action) {
        var button = new ConsoleButton(leftPos + x, topPos + y, w, h, label(name), kind, symbol, value, selected, ignored -> {
            if (action < 0) MohistClient.toggleProjection(menu.position());
            else if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
        });
        controls.add(addRenderableWidget(button));
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        shell(g, imageWidth, imageHeight);
        switch (shownPage) {
            case MohistMenu.OVERVIEW -> {
                art(g, OVERVIEW, LEFT, 32, RIGHT - LEFT, 116, 804, 348);
                g.hLine(LEFT, RIGHT - 1, 148, 0xff435850);
                g.vLine(174, 158, 184, LINE);
            }
            case MohistMenu.PATTERNS -> drawVault(g);
            case MohistMenu.RESOURCES -> {
                g.fillGradient(LEFT, 32, 154, 160, 0xff213331, 0xff1b2b2b);
                g.vLine(154, 37, 158, LINE);
                art(g, INSTRUMENT, 56, 48, 82, 82, 188, 188);
                if (menu.resourceStatus == MohistResources.Status.GENERATING.ordinal()) {
                    double phase = (minecraft.level.getGameTime() % 160 + partialTick) * Math.PI / 80;
                    lamp(g, 95 + (int) Math.round(29 * Math.cos(phase)), 87 + (int) Math.round(29 * Math.sin(phase)), JADE);
                }
                footer(g);
            }
            case MohistMenu.STRUCTURE -> {
                plan.draw(g, font, mouseX - leftPos, mouseY - topPos);
                g.hLine(181, 302, 91, LINE);
                footer(g);
            }
            default -> { }
        }
        g.pose().popPose();
    }

    private void drawVault(GuiGraphics g) {
        int columns = MohistCoreBlockEntity.PATTERN_COLUMNS;
        for (int group = 0; group < 3; group++) {
            int x = MohistMenu.VAULT_LEFT + group * (columns / 3) * 18;
            g.hLine(x - 1, x + 86, 32, 0xff53675c);
            g.hLine(x - 1, x + 7, 32, 0xffb1976b);
        }
        g.fillGradient(SPINE + 2, 144, imageWidth - 2, imageHeight - 3, 0xff293634, 0xff202c2c);
        g.hLine(LEFT, RIGHT - 1, 144, LINE);
        for (int index = 0; index < menu.slots.size(); index++) {
            var slot = menu.slots.get(index);
            if (!slot.isActive()) continue;
            boolean rack = index < MohistCoreBlockEntity.PATTERN_SLOTS;
            slot(g, slot.x, slot.y, rack, slot.hasItem(), index % columns / 5);
        }
    }

    private record PatternPreview(ItemStack encoded, @Nullable AEKey product) { }

    @Override
    protected void renderSlotContents(GuiGraphics g, ItemStack stack, Slot slot, @Nullable String countText) {
        // Vanilla supplies stand-in stacks for touch splitting and drag previews. Only the stored pattern gets this treatment.
        if (shownPage != MohistMenu.PATTERNS || slot.index < 0 || slot.index >= previews.length || stack != slot.getItem()
                || !stack.is(AEItems.PROCESSING_PATTERN.asItem())) {
            super.renderSlotContents(g, stack, slot, countText);
            return;
        }
        var preview = previews[slot.index];
        if (preview == null || !ItemStack.isSameItemSameComponents(preview.encoded(), stack)) {
            preview = new PatternPreview(stack.copy(), primaryProduct(stack));
            previews[slot.index] = preview;
        }
        var product = preview.product();
        if (product == null || AEKeyRendering.get(product.getType()) == null) {
            super.renderSlotContents(g, stack, slot, countText);
            return;
        }
        AEKeyRendering.drawInGui(minecraft, g, slot.x, slot.y, product);
        g.renderItemDecorations(font, stack, slot.x, slot.y, countText);
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        g.fill(slot.x + 10, slot.y + 10, slot.x + 16, slot.y + 16, 0xff21302d);
        g.fill(slot.x + 11, slot.y + 11, slot.x + 15, slot.y + 12, GOLD);
        g.fill(slot.x + 11, slot.y + 13, slot.x + 14, slot.y + 14, GOLD);
        g.pose().popPose();
    }

    @Nullable
    private AEKey primaryProduct(ItemStack pattern) {
        try {
            var details = PatternDetailsHelper.decodePattern(pattern, minecraft.level);
            if (details == null || details.getOutputs().isEmpty()) return null;
            var product = details.getPrimaryOutput().what();
            if (product instanceof AEItemKey item && !PatternDetailsHelper.isEncodedPattern(item.toStack())) return product;
            if (product instanceof AEFluidKey) return product;
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            // Damaged or obsolete patterns keep their native item icon and remain removable.
        }
        return null;
    }

    private void footer(GuiGraphics g) {
        g.hLine(LEFT, RIGHT - 1, 165, LINE);
        g.hLine(LEFT, LEFT + 15, 165, 0xff8b795c);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        header(g);
        switch (shownPage) {
            case MohistMenu.OVERVIEW -> overview(g);
            case MohistMenu.PATTERNS -> {
                g.drawString(font, playerInventoryTitle, MohistMenu.INVENTORY_LEFT, 146, PAPER, false);
                var count = label("vault_count", menu.occupied, MohistCoreBlockEntity.PATTERN_SLOTS, menu.available);
                g.drawString(font, count, RIGHT - font.width(count), 146, JADE, false);
            }
            case MohistMenu.RESOURCES -> resources(g);
            case MohistMenu.STRUCTURE -> structure(g);
            default -> { }
        }
    }

    private void header(GuiGraphics g) {
        var network = label(menu.online != 0 ? "online" : "offline");
        int color = menu.online != 0 ? JADE : GOLD;
        // Leave space at the right for third-party container controls.
        int networkX = imageWidth - 24 - font.width(network);
        icon(g, Icon.LINK, networkX - 14, 8, 12, color);
        g.drawString(font, network, networkX, 10, color, false);
        int titleRight = networkX - 21;
        if (shownPage == MohistMenu.PATTERNS) {
            var bank = label("vault_number", menu.vaultNumber());
            int bankX = Math.min(LEFT + font.width(heading) + 9, titleRight - font.width(bank));
            if (bankX > LEFT + 34) {
                g.vLine(bankX - 5, 9, 18, LINE);
                g.drawString(font, bank, bankX, 10, MUTED, false);
                titleRight = bankX - 9;
            }
        }
        if (font.width(heading) <= titleRight - LEFT) {
            g.drawString(font, heading, LEFT, 9, PAPER, false);
        } else {
            AbstractWidget.renderScrollingString(g, font, heading, LEFT, 3, titleRight, 23, PAPER);
        }
    }

    private void overview(GuiGraphics g) {
        int accent = menu.missing == 0 ? JADE : GOLD;
        g.drawString(font, label("structure_state"), 49, 51, MUTED, false);
        var state = structureStatus().copy().withStyle(ChatFormatting.BOLD);
        fitted(g, font, state, 49, 68, 77, accent);
        int total = MohistStructure.cells().size();
        int placed = Math.clamp(total - menu.missing, 0, total);
        g.fill(49, 90, 115, 93, 0xff354e47);
        if (menu.missing >= 0) {
            g.fill(49, 90, 49 + 66 * placed / total, 93, accent);
            g.drawString(font, placed + " / " + total, 49, 101, PAPER, false);
        }
        stat(g, 43, Icon.PATTERNS, label("pattern_slots"), Component.literal(menu.occupied + " / " + menu.capacity), PAPER);
        var order = label(menu.pending > 0 ? "pending_short" : menu.missing == 0 && menu.online > 0 ? "ready_short" : "waiting_short");
        stat(g, 183, Icon.ORDERS, label("orders"), order, menu.pending > 0 || menu.missing != 0 || menu.online == 0 ? GOLD : JADE);
    }

    private void stat(GuiGraphics g, int x, Icon symbol, Component name, Component value, int color) {
        icon(g, symbol, x, 158, 14, MUTED);
        g.drawString(font, name, x + 19, 160, MUTED, false);
        fitted(g, font, value.copy().withStyle(ChatFormatting.BOLD), x + 19, 176, 103, color);
    }

    private void resources(GuiGraphics g) {
        centered(g, font, Component.translatable("mekanism_magic.storage.common_magic"), 97, 36, PAPER);
        centered(g, font, label("target_rate"), 97, 135, MUTED);
        int perSecond = MohistResources.RATES[menu.rate] * 20 / MohistResources.INTERVALS[menu.interval];
        centered(g, font, label("per_second", numbers.format(perSecond)), 97, 148, JADE);
        var status = label("resource_state." + menu.resourceStatus);
        int color = menu.resourceStatus == MohistResources.Status.GENERATING.ordinal() ? JADE
                : menu.resourceStatus == MohistResources.Status.PAUSED.ordinal() ? MUTED : GOLD;
        icon(g, Icon.MAGIC, LEFT, 171, 13, color);
        fitted(g, font, status, LEFT + 18, 174, RIGHT - LEFT - 20, color);
    }

    private void structure(GuiGraphics g) {
        g.drawString(font, label("structure_state"), 181, 38, MUTED, false);
        fitted(g, font, structureStatus().copy().withStyle(ChatFormatting.BOLD), 181, 52, 122, menu.missing == 0 ? JADE : GOLD);
        g.drawString(font, label("installed_vaults"), 181, 75, MUTED, false);
        String vaults = menu.capacity / MohistCoreBlockEntity.PATTERN_SLOTS + " / " + MohistStructure.vaultSockets().size();
        g.drawString(font, vaults, 302 - font.width(vaults), 75, PAPER, false);
        if (menu.buildStatus == MohistStructureBuilder.Status.NONE) {
            MohistStructurePlan.legend(g, font, LEFT, 175);
        } else {
            var feedback = buildStatus();
            int color = switch (menu.buildStatus) {
                case COMPLETE, BUILT -> JADE;
                case OBSTRUCTED, PROTECTED, FAILED -> ALERT;
                default -> GOLD;
            };
            icon(g, Icon.BUILD, LEFT, 172, 12, color);
            var lines = font.split(feedback, RIGHT - LEFT - 19);
            for (int i = 0; i < Math.min(lines.size(), 2); i++) {
                g.drawString(font, lines.get(i), LEFT + 17, (lines.size() == 1 ? 175 : 169) + 10 * i, color, false);
            }
        }
    }

    private Component structureStatus() {
        return menu.missing == 0 ? label("formed_short") : menu.missing < 0 ? label("unloaded_short") : label("missing_short", menu.missing);
    }

    private Component buildStatus() {
        int detail = menu.buildDetail;
        int amount = menu.buildAmount;
        return switch (menu.buildStatus) {
            case COMPLETE -> label("build_complete");
            case BUILT -> label("build_built", amount);
            case MISSING -> label("build_missing", MohistStructure.blockFor(MohistStructure.Part.values()[detail]).getName(), amount);
            case OBSTRUCTED, UNLOADED -> {
                var front = minecraft.level.getBlockState(menu.position()).getOptionalValue(BlockStateProperties.HORIZONTAL_FACING)
                        .orElse(Direction.NORTH);
                var pos = MohistStructure.worldPos(menu.position(), front, MohistStructure.cells().get(detail));
                yield label(menu.buildStatus == MohistStructureBuilder.Status.OBSTRUCTED ? "build_obstructed" : "build_unloaded",
                        pos.getX(), pos.getY(), pos.getZ());
            }
            case PROTECTED -> label("build_protected");
            case FAILED -> label("build_failed");
            case NONE -> Component.empty();
        };
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        refresh();
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if (shownPage == MohistMenu.STRUCTURE) {
            var hint = plan.tooltip(mouseX - leftPos, mouseY - topPos);
            if (!hint.isEmpty()) g.renderComponentTooltip(font, hint, mouseX, mouseY);
        } else if (shownPage == MohistMenu.RESOURCES && isHovering(LEFT, 32, 114, 127, mouseX, mouseY)) {
            g.renderTooltip(font, label("energy_source"), mouseX, mouseY);
        }
    }

    private enum Kind { NAVIGATION, SETTING, ACTION, SECONDARY }

    private static final class ConsoleButton extends Button {
        private final Kind kind;
        private final Supplier<Icon> symbol;
        private final Supplier<Component> face;
        private final BooleanSupplier selected;

        private ConsoleButton(int x, int y, int w, int h, Component accessibleName, Kind kind, Supplier<Icon> symbol,
                              Supplier<Component> face, BooleanSupplier selected, OnPress press) {
            super(x, y, w, h, accessibleName, press, DEFAULT_NARRATION);
            this.kind = kind;
            this.symbol = symbol;
            this.face = face;
            this.selected = selected;
            if (kind == Kind.NAVIGATION) setTooltip(Tooltip.create(accessibleName));
        }

        @Override protected MutableComponent createNarrationMessage() {
            var name = super.createNarrationMessage();
            if (kind == Kind.SETTING || kind == Kind.ACTION || kind == Kind.SECONDARY) {
                var current = face.get();
                if (!current.equals(getMessage())) name.append(" ").append(current);
            }
            return name;
        }

        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            Font font = Minecraft.getInstance().font;
            boolean hover = isHoveredOrFocused();
            boolean chosen = selected.getAsBoolean();
            var text = face.get();
            switch (kind) {
                case NAVIGATION -> {
                    int color = chosen ? GOLD : hover ? PAPER : MUTED;
                    if (chosen || hover) {
                        g.fillGradient(x + 1, y, x + w, y + h, chosen ? 0xff3e4438 : 0xff263e38, 0xff263532);
                        g.fill(x, y + 2, x + 1, y + h - 2, chosen ? GOLD : JADE);
                        g.hLine(x + 4, x + w - 2, y + h - 1, chosen ? 0xff807451 : LINE);
                    }
                    icon(g, symbol.get(), x + (w - 14) / 2, y + 2, 14, color);
                    centered(g, font, text, x + w / 2, y + 18, color);
                }
                case SETTING -> {
                    g.fill(x, y, x + w, y + h, hover ? 0xff32463f : 0xff243735);
                    g.hLine(x, x + w - 1, y + h - 1, hover ? 0xff899978 : LINE);
                    int valueX = x + w - 16 - font.width(text);
                    fitted(g, font, getMessage(), x + 5, y + 7, valueX - x - 10, hover ? PAPER : MUTED);
                    g.drawString(font, text, valueX, y + 7, hover ? JADE : PAPER, false);
                    icon(g, Icon.NEXT, x + w - 11, y + 7, 8, hover ? JADE : GOLD);
                }
                case ACTION, SECONDARY -> {
                    boolean primary = kind == Kind.ACTION;
                    int color = primary ? 0xff162d29 : chosen || hover ? JADE : PAPER;
                    int edge = primary ? (hover ? 0xffd2f0d4 : 0xffa2cdb3) : (hover || chosen ? 0xff899d80 : LINE);
                    g.fill(x + 1, y, x + w - 1, y + h, edge);
                    g.fill(x, y + 1, x + w, y + h - 1, edge);
                    g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1,
                            primary ? (hover ? 0xffb5ddbd : 0xffa0c7a9) : 0xff2b403b,
                            primary ? (hover ? 0xff96bfa5 : 0xff86af96) : 0xff223531);
                    int labelWidth = Math.min(w - 24, font.width(text));
                    int left = x + (w - 13 - labelWidth) / 2;
                    icon(g, symbol.get(), left, y + (h - 12) / 2, 12, color);
                    fitted(g, font, text, left + 15, y + (h - font.lineHeight) / 2 + 1, labelWidth, color);
                }
            }
        }
    }
}
