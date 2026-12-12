package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.core.definitions.AEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public final class MohistMenu extends AbstractContainerMenu {
    static final int OVERVIEW = 0, PATTERNS = 1, RESOURCES = 2, STRUCTURE = 3;
    static final int ENABLE = 11, INTERVAL = 13, RATE = 14, LIMIT = 15, BUILD = 16;
    private static final int PATTERNS_END = MohistCoreBlockEntity.PATTERN_SLOTS;
    static final int VAULT_WIDTH = 316;
    static final int VAULT_HEIGHT = 233;
    static final int VAULT_LEFT = 40, VAULT_TOP = 36;
    static final int INVENTORY_LEFT = (VAULT_WIDTH - 162) / 2 + 1, INVENTORY_TOP = 156;
    private final MohistCoreBlockEntity core;
    private final BlockPos position;
    private final BlockPos access;
    private final int bank;
    private int page;
    MohistStructureBuilder.Status buildStatus = MohistStructureBuilder.Status.NONE;
    int buildDetail, buildAmount;
    int missing = -1, online, occupied, available, capacity, pending, enabled, interval, rate, limit, resourceStatus;

    static MohistMenu client(int id, Inventory inventory, RegistryFriendlyByteBuf payload) {
        var pos = payload.readBlockPos();
        int page = payload.readVarInt();
        int bank = payload.isReadable() ? Math.clamp(payload.readVarInt(), 0, MohistStructure.vaultSockets().size() - 1) : 0;
        return new MohistMenu(id, inventory, null, pos, page, bank, pos);
    }

    MohistMenu(int id, Inventory inventory, MohistCoreBlockEntity core, int page) {
        this(id, inventory, core, page, 0, core.getBlockPos());
    }

    MohistMenu(int id, Inventory inventory, MohistCoreBlockEntity core, int page, int bank, BlockPos access) {
        this(id, inventory, core, core.getBlockPos(), page, bank, access);
    }

    private MohistMenu(int id, Inventory inventory, MohistCoreBlockEntity core, BlockPos position, int page, int bank, BlockPos access) {
        super(MohistContent.MENU.get(), id);
        this.core = core;
        this.position = position;
        this.bank = bank;
        this.access = access;
        this.page = Math.clamp(page, OVERVIEW, STRUCTURE);
        var patterns = core == null ? new SimpleContainer(PATTERNS_END) : core.vault(bank);
        for (int index = 0; index < PATTERNS_END; index++) {
            addSlot(new Slot(patterns, index, VAULT_LEFT + 18 * (index % MohistCoreBlockEntity.PATTERN_COLUMNS),
                    VAULT_TOP + 18 * (index / MohistCoreBlockEntity.PATTERN_COLUMNS)) {
                @Override public boolean mayPlace(ItemStack item) { return item.is(AEItems.PROCESSING_PATTERN.asItem()); }
                @Override public boolean isActive() { return MohistMenu.this.page == PATTERNS; }
                @Override public boolean mayPickup(Player player) { return isActive(); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(playerSlot(inventory, 9 + row * 9 + column, INVENTORY_LEFT + column * 18, INVENTORY_TOP + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) addSlot(playerSlot(inventory, column, INVENTORY_LEFT + column * 18, INVENTORY_TOP + 58));
        data(() -> this.page, value -> this.page = value);
        data(() -> core == null ? missing : core.missing(), value -> missing = value);
        data(() -> core == null ? online : core.online() ? 1 : 0, value -> online = value);
        data(() -> core == null ? occupied : core.occupiedPatterns(this.page == PATTERNS ? this.bank : -1), value -> occupied = value);
        data(() -> core == null ? available : core.validPatterns(this.page == PATTERNS ? this.bank : -1), value -> available = value);
        data(() -> core == null ? capacity : core.patternCapacity(), value -> capacity = value);
        data(() -> core == null ? pending : core.hasPending() ? 1 : 0, value -> pending = value);
        data(() -> core == null ? enabled : core.resources.enabled ? 1 : 0, value -> enabled = value);
        data(() -> core == null ? interval : core.resources.interval, value -> interval = value);
        data(() -> core == null ? rate : core.resources.rate, value -> rate = value);
        data(() -> core == null ? limit : core.resources.limit, value -> limit = value);
        data(() -> core == null ? resourceStatus : currentResourceStatus(), value -> resourceStatus = value);
        data(() -> buildStatus.ordinal(), value -> buildStatus = MohistStructureBuilder.Status.values()[value]);
        data(() -> buildDetail, value -> buildDetail = value);
        data(() -> buildAmount, value -> buildAmount = value);
    }

    private Slot playerSlot(Inventory inventory, int id, int x, int y) {
        return new Slot(inventory, id, x, y) {
            @Override public boolean isActive() { return page == PATTERNS; }
            @Override public boolean mayPlace(ItemStack stack) { return isActive() && super.mayPlace(stack); }
            @Override public boolean mayPickup(Player player) { return isActive(); }
        };
    }

    private void data(IntSupplier read, IntConsumer write) {
        addDataSlot(new DataSlot() {
            @Override public int get() { return read.getAsInt(); }
            @Override public void set(int value) { write.accept(value); }
        });
    }

    int page() { return page; }
    int vaultNumber() { return bank + 1; }
    BlockPos position() { return position; }
    private int currentResourceStatus() {
        if (!core.resources.enabled) return MohistResources.Status.PAUSED.ordinal();
        if (!core.online() || core.missing() != 0) return MohistResources.Status.OFFLINE.ordinal();
        return core.resources.status.ordinal();
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (core == null || !stillValid(player)) return false;
        if (id >= OVERVIEW && id <= STRUCTURE) {
            page = id;
            return true;
        }
        if (page == STRUCTURE && id == BUILD && player instanceof ServerPlayer server) {
            var result = MohistStructureBuilder.build(server, core);
            buildStatus = result.status();
            buildDetail = result.detail();
            buildAmount = result.amount();
            return true;
        }
        if (page != RESOURCES) return false;
        var producer = core.resources;
        switch (id) {
            case ENABLE -> producer.enabled = !producer.enabled;
            case INTERVAL -> producer.interval = (producer.interval + 1) % MohistResources.INTERVALS.length;
            case RATE -> producer.rate = (producer.rate + 1) % MohistResources.RATES.length;
            case LIMIT -> producer.limit = (producer.limit + 1) % MohistResources.LIMITS.length;
            default -> { return false; }
        }
        core.setChanged();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (page != PATTERNS || index < 0 || index >= PATTERNS_END + 36) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var old = stack.copy();
        boolean moved = index < PATTERNS_END ? moveItemStackTo(stack, PATTERNS_END, PATTERNS_END + 36, true)
                : moveItemStackTo(stack, 0, PATTERNS_END, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return old;
    }

    @Override public boolean stillValid(Player player) {
        if (core == null) return true;
        var level = player.level();
        if (core.isRemoved() || !level.hasChunkAt(position) || level.getBlockEntity(position) != core
                || player.distanceToSqr(access.getCenter()) > 64) return false;
        if (access.equals(position)) return true;
        if (!level.getBlockState(access).is(MohistContent.VAULT_BLOCK.get())) return false;
        var link = MohistStructure.vaultLink(level, access);
        return link != null && link.core() == core && link.bank() == bank;
    }
}
