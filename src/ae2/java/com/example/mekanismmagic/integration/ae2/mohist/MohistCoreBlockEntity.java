package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.GridFlags;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The provider and both pending-output ledgers belong to the controller. */
public final class MohistCoreBlockEntity extends AENetworkedBlockEntity implements ICraftingProvider {
    static final int PATTERN_COLUMNS = 15;
    static final int PATTERN_ROWS = 6;
    public static final int PATTERN_SLOTS = PATTERN_COLUMNS * PATTERN_ROWS;
    private static final int MAX_PENDING_KEYS = 128;
    private static final long MAX_PENDING_PER_KEY = 16_777_216;
    private static final int MAX_ORDERS_PER_TICK = 64;

    private final List<SimpleContainer> vaults = java.util.stream.IntStream.range(0, MohistStructure.vaultSockets().size())
            .mapToObj(index -> new SimpleContainer(PATTERN_SLOTS)).toList();
    final SimpleContainer patterns = vaults.getFirst();
    private final int[] validByVault = new int[vaults.size()];
    private int installedVaults;
    private List<RecipeHolder<UniversalProcessRecipe>> cachedCatalog = List.of();
    private Map<AEItemKey, Optional<MohistCrafting.Route>> cachedPatterns = Map.of();
    private MohistStructure.Probe structure;
    final MohistResources resources = new MohistResources();
    private final Map<AEKey, Long> output = new LinkedHashMap<>();
    private List<IPatternDetails> announced = List.of();
    private boolean patternsDirty = true;
    private boolean formed;
    private boolean needsBearingRefresh = true;
    private int missing = -1;
    private long ordersAt = Long.MIN_VALUE;
    private int orders;
    private boolean delivering;

    public MohistCoreBlockEntity(BlockPos position, BlockState state) {
        super(MohistContent.CORE_TILE.get(), position, state);
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(1)
                .setVisualRepresentation(MohistContent.CORE_BLOCK.get()).addService(ICraftingProvider.class, this);
        for (var vault : vaults) {
            vault.addListener(inventory -> {
                patternsDirty = true;
                setChanged();
            });
        }
    }

    public Direction front() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }

    int missing() { return missing; }
    boolean online() { return getMainNode().isActive(); }
    SimpleContainer vault(int bank) { return vaults.get(bank); }

    int patternCapacity() { return Integer.bitCount(installedVaults) * PATTERN_SLOTS; }

    int occupiedPatterns(int bank) {
        int count = 0;
        if (bank >= 0) {
            var inventory = vault(bank);
            for (int slot = 0; slot < PATTERN_SLOTS; slot++) if (!inventory.getItem(slot).isEmpty()) count++;
            return count;
        }
        for (int index = 0; index < vaults.size(); index++) {
            if ((installedVaults & 1 << index) != 0) count += occupiedPatterns(index);
        }
        return count;
    }

    int validPatterns(int bank) { return bank < 0 ? publishedCount() : validByVault[bank]; }

    void refreshVaults() {
        if (!(level instanceof ServerLevel server)) return;
        int current = MohistStructure.installedVaults(server, this);
        if (current != installedVaults) {
            installedVaults = current;
            patternsDirty = true;
        }
    }

    void releaseVault(int bank, BlockPos position) {
        if (!(level instanceof ServerLevel server)) return;
        if (!server.restoringBlockSnapshots) {
            var inventory = vault(bank);
            net.minecraft.world.Containers.dropContents(server, position, inventory);
            inventory.clearContent();
        }
        refreshVaults();
    }
    int publishedCount() { return announced.size(); }
    boolean hasPending() { return !output.isEmpty(); }

    MEStorage storage() {
        var network = getMainNode().getGrid();
        return online() && network != null ? network.getStorageService().getInventory() : null;
    }

    public void open(ServerPlayer player, int page) {
        open(player, page, 0, worldPosition);
    }

    void openVault(ServerPlayer player, int bank, BlockPos access) {
        open(player, MohistMenu.PATTERNS, bank, access);
    }

    private void open(ServerPlayer player, int page, int bank, BlockPos access) {
        var piece = page == MohistMenu.PATTERNS ? "mohist_pattern_vault" : "mohist_core";
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> new MohistMenu(id, inventory, this, page, bank, access),
                        Component.translatable("container.mekanism_magic." + piece)),
                buffer -> {
                    buffer.writeBlockPos(worldPosition);
                    buffer.writeVarInt(page);
                    buffer.writeVarInt(bank);
                });
    }

    static void tick(Level level, BlockPos pos, BlockState state, MohistCoreBlockEntity core) {
        if (level instanceof ServerLevel server) core.serverTick(server);
    }

    private void serverTick(ServerLevel server) {
        if (server.getGameTime() % 10 == 0 || patternsDirty) {
            missing = structure().missing(server);
            refreshVaults();
            boolean nowFormed = missing == 0;
            if (formed != nowFormed) {
                formed = nowFormed;
                patternsDirty = true;
            }
            boolean active = nowFormed && online();
            var state = getBlockState();
            var visible = state.setValue(MohistCoreBlock.FORMED, nowFormed).setValue(MohistCoreBlock.ACTIVE, active);
            if (state != visible) server.setBlock(worldPosition, visible, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            if (nowFormed != state.getValue(MohistCoreBlock.FORMED) || nowFormed && needsBearingRefresh) {
                MohistStructure.fitBearings(server, worldPosition, front(), nowFormed);
                needsBearingRefresh = false;
            }
        }
        if (patternsDirty || server.getGameTime() % 40 == 0) publish(server);
        if (!formed) return;
        var storage = storage();
        if (storage == null) return;
        flush(storage);
        var grid = getMainNode().getGrid();
        if (grid != null && resources.advance(server.getGameTime(), storage, grid.getEnergyService(), IActionSource.ofMachine(this))) setChanged();
    }

    private void publish(ServerLevel server) {
        patternsDirty = false;
        var available = new java.util.LinkedHashSet<IPatternDetails>();
        java.util.Arrays.fill(validByVault, 0);
        if (formed && installedVaults != 0) {
            var recipes = UniversalProcessRecipe.all(server);
            if (recipes != cachedCatalog) {
                cachedCatalog = recipes;
                cachedPatterns = Map.of();
            }
            var current = new LinkedHashMap<AEItemKey, Optional<MohistCrafting.Route>>();
            for (int bank = 0; bank < vaults.size(); bank++) {
                if ((installedVaults & 1 << bank) == 0) continue;
                var inventory = vault(bank);
                for (int slot = 0; slot < PATTERN_SLOTS; slot++) {
                    var key = AEItemKey.of(inventory.getItem(slot));
                    if (key == null) continue;
                    var pattern = current.computeIfAbsent(key, item -> {
                        var cached = cachedPatterns.get(item);
                        return cached == null ? resolvePattern(server, item) : cached;
                    });
                    if (pattern.isPresent()) {
                        available.add(pattern.get().pattern());
                        validByVault[bank]++;
                    }
                }
            }
            cachedPatterns = current;
        } else {
            cachedCatalog = List.of();
            cachedPatterns = Map.of();
        }
        var next = List.copyOf(available);
        if (!next.equals(announced)) {
            announced = next;
            ICraftingProvider.requestUpdate(getMainNode());
        }
    }

    private MohistStructure.Probe structure() {
        if (structure == null || structure.front() != front()) structure = MohistStructure.probe(worldPosition, front());
        return structure;
    }

    private static Optional<MohistCrafting.Route> resolvePattern(ServerLevel server, AEItemKey key) {
        try {
            var pattern = PatternDetailsHelper.decodePattern(key, server);
            if (pattern != null) return MohistCrafting.route(server, pattern);
        } catch (ArithmeticException | IllegalArgumentException invalid) {
            // The installed item remains available to remove even if its pattern is invalid.
        }
        return Optional.empty();
    }

    @Override public List<IPatternDetails> getAvailablePatterns() { return announced; }

    @Override public boolean isBusy() {
        return !formed || !online() || delivering || output.size() >= MAX_PENDING_KEYS
                || level != null && ordersAt == level.getGameTime() && orders >= MAX_ORDERS_PER_TICK;
    }

    @Override public boolean pushPattern(IPatternDetails pattern, KeyCounter[] supplied) {
        if (!(level instanceof ServerLevel server) || !server.getServer().isSameThread() || isRemoved()
                || pattern == null || isBusy() || structure().missing(server) != 0) return false;
        if (patternsDirty || cachedCatalog != UniversalProcessRecipe.all(server)) publish(server);
        try {
            var route = cachedPatterns.getOrDefault(pattern.getDefinition(), Optional.empty()).orElse(null);
            if (route == null || !route.pattern().equals(pattern) || !MohistCrafting.acceptsDelivery(route.pattern(), supplied)) return false;
            var products = route.recheck(server);
            if (products.isEmpty()) return false;
            int keys = output.size();
            for (var resource : products.entrySet()) {
                long current = output.getOrDefault(resource.getKey(), 0L);
                if (current == 0 && ++keys > MAX_PENDING_KEYS) return false;
                long total = Math.addExact(current, resource.getValue());
                if (total > MAX_PENDING_PER_KEY) return false;
            }
            // The CPU retains input ownership until this call returns true.
            products.forEach((key, amount) -> output.merge(key, amount, Long::sum));
            if (ordersAt != server.getGameTime()) {
                ordersAt = server.getGameTime();
                orders = 0;
            }
            orders++;
            setChanged();
            return true;
        } catch (ArithmeticException | IllegalArgumentException invalid) {
            return false;
        }
    }

    private void flush(MEStorage network) {
        if (output.isEmpty() || delivering) return;
        delivering = true;
        try {
            var source = IActionSource.ofMachine(this);
            var iterator = output.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                long amount = entry.getValue();
                long accepted = network.insert(entry.getKey(), amount, Actionable.MODULATE, source);
                if (accepted <= 0) continue;
                if (accepted >= amount) iterator.remove();
                else entry.setValue(amount - accepted);
                setChanged();
            }
        } finally {
            delivering = false;
        }
    }

    CompoundTag portableState(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.put("patterns", savePatterns(registries, patterns));
        var additions = new CompoundTag();
        for (int bank = 1; bank < vaults.size(); bank++) {
            var contents = savePatterns(registries, vault(bank));
            if (!contents.isEmpty()) additions.put(Integer.toString(bank), contents);
        }
        if (!additions.isEmpty()) tag.put("extra_vaults", additions);
        tag.put("pending", saveKeys(registries, output));
        tag.put("resources", resources.save(registries));
        return tag;
    }

    private static ListTag savePatterns(HolderLookup.Provider registries, SimpleContainer inventory) {
        var list = new ListTag();
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            var stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            var slot = new CompoundTag();
            slot.putInt("slot", i);
            slot.put("item", stack.save(registries));
            list.add(slot);
        }
        return list;
    }

    private static void loadPatterns(HolderLookup.Provider registries, ListTag list, SimpleContainer inventory) {
        inventory.clearContent();
        for (int i = 0; i < list.size(); i++) {
            var data = list.getCompound(i);
            int index = data.getInt("slot");
            if (index >= 0 && index < PATTERN_SLOTS) inventory.setItem(index, ItemStack.parseOptional(registries, data.getCompound("item")));
        }
    }

    @Override public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.merge(portableState(registries));
    }

    @Override public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        loadPatterns(registries, tag.getList("patterns", Tag.TAG_COMPOUND), patterns);
        var additions = tag.getCompound("extra_vaults");
        for (int bank = 1; bank < vaults.size(); bank++) {
            loadPatterns(registries, additions.getList(Integer.toString(bank), Tag.TAG_COMPOUND), vault(bank));
        }
        loadKeys(registries, tag.getList("pending", Tag.TAG_COMPOUND), output);
        if (tag.contains("resources", Tag.TAG_LIST)) resources.migratePrograms(registries, tag.getList("resources", Tag.TAG_COMPOUND));
        else resources.load(registries, tag.getCompound("resources"));
        patternsDirty = true;
    }

    static ListTag saveKeys(HolderLookup.Provider registries, Map<AEKey, Long> tracked) {
        var tag = new ListTag();
        tracked.forEach((key, amount) -> tag.add(GenericStack.writeTag(registries, new GenericStack(key, amount))));
        return tag;
    }

    static void loadKeys(HolderLookup.Provider registries, ListTag list, Map<AEKey, Long> target) {
        target.clear();
        for (int i = 0; i < list.size(); i++) {
            var stack = GenericStack.readTag(registries, list.getCompound(i));
            if (stack != null && stack.amount() > 0) target.put(stack.what(), stack.amount());
        }
    }
}
