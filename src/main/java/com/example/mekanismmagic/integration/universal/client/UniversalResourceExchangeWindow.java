package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity.ProductionMode;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import mekanism.client.gui.element.button.MekanismButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.List;

import static com.example.mekanismmagic.integration.universal.client.UniversalResourceScreen.text;

/** The current direction and a paged group of routes, within the resource machine's work area. */
final class UniversalResourceExchangeWindow extends UniversalPickerWindow {
    private static final int PAGE_SIZE = UniversalPanelLayout.RESOURCE_PICKER_PAGE_SIZE;
    private final UniversalResourceScreen screen;
    private final List<ProductionMode> exchanges;
    private final MekanismButton[] entries = new MekanismButton[PAGE_SIZE];
    private final MekanismButton direction, previous, next;
    private boolean fromMagic;
    private int page;
    private List<ProductionMode> choices;

    static void toggle(UniversalResourceScreen screen, ProductionMode initial) {
        if (closeOpenPicker(screen, UniversalResourceExchangeWindow.class)) return;
        var all = UniversalMagicResourceBlockEntity.availableProduction();
        if (!all.isEmpty()) screen.addWindow(new UniversalResourceExchangeWindow(screen, all, initial));
    }

    private UniversalResourceExchangeWindow(UniversalResourceScreen screen, List<ProductionMode> exchanges, ProductionMode initial) {
        super(screen, UniversalPanelLayout.RESOURCE.resourcePicker());
        this.screen = screen;
        this.exchanges = exchanges;
        fromMagic = initial != null && fromMagic(initial);
        if (initial != null) page = Math.max(0, matching().indexOf(initial)) / PAGE_SIZE;
        direction = key(19, 4, 111, Component.empty(), () -> { fromMagic = !fromMagic; page = 0; refresh(); });
        previous = key(133, 4, 12, Component.literal("‹"), () -> changePage(-1));
        next = key(148, 4, 12, Component.literal("›"), () -> changePage(1));
        previous.setTooltip(Tooltip.create(text("previous")));
        next.setTooltip(Tooltip.create(text("next")));
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = i;
            var box = UniversalPanelLayout.RESOURCE.resourcePickerChoice(i);
            entries[i] = key(box.x(), box.y(), box.width(), Component.empty(), () -> {
                int position = page * PAGE_SIZE + index;
                if (position < choices.size()) screen.selectExchange(choices.get(position));
                close();
            });
        }
        refresh();
    }

    private MekanismButton key(int x, int y, int width, Component label, Runnable action) {
        return addChild(new MekanismButton(gui(), relativeX + x, relativeY + y, width, 12, label,
                (button, mx, my) -> { action.run(); return true; }, null));
    }

    private List<ProductionMode> matching() {
        return exchanges.stream().filter(mode -> fromMagic(mode) == fromMagic).toList();
    }

    private void refresh() {
        choices = matching();
        page = Math.clamp(page, 0, Math.max(0, (choices.size() - 1) / PAGE_SIZE));
        var label = text(fromMagic ? "from_magic" : "to_magic");
        direction.setMessage(label);
        direction.setTooltip(Tooltip.create(label));
        previous.visible = next.visible = choices.size() > PAGE_SIZE;
        previous.active = page > 0;
        next.active = (page + 1) * PAGE_SIZE < choices.size();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = page * PAGE_SIZE + i;
            var entry = entries[i];
            entry.visible = index < choices.size();
            entry.active = entry.visible && canSelect(choices.get(index));
            if (!entry.visible) continue;
            var mode = choices.get(index);
            var exchange = mode.exchange();
            var name = mode.kind() == UniversalMagicResourceBlockEntity.ProductionKind.COMMON_POWER ? text("power_label")
                    : exchange == null ? Component.translatable(mode.titleKey())
                    : UniversalMagicResources.name(fromMagic ? exchange.output() : exchange.input());
            if (mode.kind() == UniversalMagicResourceBlockEntity.ProductionKind.ESSENCE) {
                name = text("mode.essence", UniversalMagicResources.name(mode.output()));
            }
            if (mode.kind() == UniversalMagicResourceBlockEntity.ProductionKind.AURA_BOTTLE) {
                name = text("mode.aura_bottle", name);
            }
            entry.setMessage(name);
            entry.setTooltip(Tooltip.create(exchange == null ? name : text("mode.exchange",
                    UniversalMagicResources.name(exchange.input()), UniversalMagicResources.name(exchange.output()))));
        }
    }

    private void changePage(int delta) {
        int nextPage = Math.clamp(page + delta, 0, Math.max(0, (choices.size() - 1) / PAGE_SIZE));
        if (nextPage != page) {
            page = nextPage;
            refresh();
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!isMouseOver(x, y) || vertical == 0 || choices.size() <= PAGE_SIZE) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        changePage(vertical < 0 ? 1 : -1);
        return true;
    }

    @Override public void tick() {
        super.tick();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = page * PAGE_SIZE + i;
            entries[i].active = index < choices.size() && canSelect(choices.get(index));
        }
    }

    private boolean canSelect(ProductionMode mode) {
        var tile = screen.getMenu().getTileEntity();
        return !tile.isProductionEnabled() || !mode.equals(tile.getSelectedProduction());
    }

    private static boolean fromMagic(ProductionMode mode) {
        return mode.kind() == UniversalMagicResourceBlockEntity.ProductionKind.LUMEN_FILL
                || mode.kind() == UniversalMagicResourceBlockEntity.ProductionKind.ESSENCE
                || mode.exchange() != null && UniversalMagicResources.COMMON.equals(mode.exchange().input());
    }
}
