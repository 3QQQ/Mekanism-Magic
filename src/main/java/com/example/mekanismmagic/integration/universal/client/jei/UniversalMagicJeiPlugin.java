package com.example.mekanismmagic.integration.universal.client.jei;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.integration.universal.client.UniversalCollectorScreen;
import com.example.mekanismmagic.integration.universal.client.UniversalResourceScreen;
import mezz.jei.api.gui.handlers.IGuiProperties;
import net.minecraft.client.gui.screens.Screen;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.arsnouveau.client.ArsNouveauJeiIntegration;
import com.example.mekanismmagic.integration.universal.UniversalMachineContentModule;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalMachineRegistries;
import com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay;
import com.example.mekanismmagic.integration.universal.UniversalRepair;
import com.example.mekanismmagic.integration.universal.client.UniversalRecipeViewerTypes;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JEI owns this class. Machine screens and dedicated servers can load without its API. */
@JeiPlugin
public final class UniversalMagicJeiPlugin implements IModPlugin {
    public static final String FOCUSED_INPUT = "mekanism_magic_focused_input";
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "universal_machines");
    private static final Map<UniversalMachineProfile, RecipeType<UniversalRecipeDisplay>> TYPES = createTypes();

    public static RecipeType<UniversalRecipeDisplay> recipeType(UniversalMachineProfile profile) {
        return TYPES.get(profile);
    }

    private final Map<UniversalMachineProfile, List<UniversalRecipeDisplay>> displayed =
            new EnumMap<>(UniversalMachineProfile.class);
    private IJeiRuntime runtime;
    private RecipeManager displayedManager;
    private RegistryAccess displayedRegistries;
    private ResourceKey<Level> displayedDimension;
    private boolean listening;

    @Override
    public ResourceLocation getPluginUid() {
        return ID;
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        if (ModCompatibility.malumIntegrationEnabled() || ModCompatibility.goetyIntegrationEnabled()) {
            registration.addTypedRecipeManagerPlugin(TYPES.get(UniversalMachineProfile.CONVERSION), new RepairUses());
        }
    }

    /** Most repairable tools have no static example in JEI. Find them by their actual components on U. */
    private final class RepairUses implements ISimpleRecipeManagerPlugin<UniversalRecipeDisplay> {
        @Override public boolean isHandledInput(ITypedIngredient<?> input) {
            return input.getItemStack().isPresent() && Minecraft.getInstance().level != null;
        }

        @Override public List<UniversalRecipeDisplay> getRecipesForInput(ITypedIngredient<?> input) {
            var level = Minecraft.getInstance().level;
            var stack = input.getItemStack().orElse(ItemStack.EMPTY);
            if (level == null || stack.isEmpty()) return List.of();
            var target = stack.copyWithCount(1);
            return displayed.getOrDefault(UniversalMachineProfile.CONVERSION, List.of()).stream()
                    .filter(UniversalRecipeDisplay::dynamic)
                    .filter(row -> UniversalRepair.find(level, row.profile(), row.id())
                            .flatMap(repair -> repair.result(target)).isPresent())
                    .filter(row -> row.slots().getFirst().variants().stream().noneMatch(sample -> sample.is(target.getItem())))
                    .toList();
        }

        @Override public boolean isHandledOutput(ITypedIngredient<?> output) { return false; }
        @Override public List<UniversalRecipeDisplay> getRecipesForOutput(ITypedIngredient<?> output) { return List.of(); }
        @Override public List<UniversalRecipeDisplay> getAllRecipes() { return List.of(); }
    }

    @Override
    public void registerRecipeTransferHandlers(mezz.jei.api.registration.IRecipeTransferRegistration registration) {
        registerLock(registration, com.example.mekanismmagic.integration.universal.UniversalMagicMachineContainer.class,
                UniversalMachineProfile.CONVERSION);
        registerLock(registration, com.example.mekanismmagic.integration.universal.UniversalMagicAssemblyContainer.class,
                UniversalMachineProfile.ASSEMBLY);
        registerLock(registration, com.example.mekanismmagic.integration.universal.UniversalMagicRitualContainer.class,
                UniversalMachineProfile.RITUAL);
        registerLock(registration, com.example.mekanismmagic.integration.universal.UniversalFactoryContainer.class, UniversalMachineProfile.ASSEMBLY);
        registerLock(registration, com.example.mekanismmagic.integration.universal.UniversalFactoryContainer.class, UniversalMachineProfile.CONVERSION);
    }

    private static <C extends mekanism.common.inventory.container.tile.MekanismTileContainer<?>> void registerLock(
            mezz.jei.api.registration.IRecipeTransferRegistration registration, Class<C> type, UniversalMachineProfile profile) {
        var category = TYPES.get(profile);
        registration.addRecipeTransferHandler(new mezz.jei.api.recipe.transfer.IRecipeTransferHandler<C, UniversalRecipeDisplay>() {
            @Override public Class<? extends C> getContainerClass() { return type; }
            @Override public java.util.Optional<net.minecraft.world.inventory.MenuType<C>> getMenuType() { return java.util.Optional.empty(); }
            @Override public RecipeType<UniversalRecipeDisplay> getRecipeType() { return category; }
            @Override public mezz.jei.api.recipe.transfer.IRecipeTransferError transferRecipe(C menu, UniversalRecipeDisplay recipe,
                    mezz.jei.api.gui.ingredient.IRecipeSlotsView slots, net.minecraft.world.entity.player.Player player,
                    boolean maxTransfer, boolean doTransfer) {
                if (!(menu.getTileEntity() instanceof com.example.mekanismmagic.integration.universal.UniversalOrderHost host)
                        || host.orderProfile() != recipe.profile()) return registration.getTransferHelper().createUserErrorWithTooltip(
                                net.minecraft.network.chat.Component.translatable("gui.mekanism_magic.universal.lock_wrong_profile"));
                if (!UniversalRecipeCatalog.canLock(player.level(), recipe)) return registration.getTransferHelper().createUserErrorWithTooltip(
                        net.minecraft.network.chat.Component.translatable("gui.mekanism_magic.universal.dynamic_pattern"));
                if (doTransfer) sendLock(menu, recipe.id());
                return null;
            }
        }, category);
    }

    private static void sendLock(mekanism.common.inventory.container.tile.MekanismTileContainer<?> menu, ResourceLocation id) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var branch = com.example.mekanismmagic.integration.universal.UniversalProcessRecipe.find(level, id)
                .map(com.example.mekanismmagic.integration.universal.UniversalProcessRecipe::branch)
                .orElse(com.example.mekanismmagic.integration.universal.UniversalProcessRecipe.DEFAULT_BRANCH);
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new com.example.mekanismmagic.integration.universal.UniversalRecipeLockPacket(menu.getTileEntity().getBlockPos(), id, branch));
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void registerGuiHandlers(mezz.jei.api.registration.IGuiHandlerRegistration registration) {
        registerBounds(registration, (Class) com.example.mekanismmagic.integration.universal.client.UniversalMachineScreen.class);
        registerBounds(registration, com.example.mekanismmagic.integration.universal.client.UniversalFactoryScreen.class);
        registerBounds(registration, UniversalCollectorScreen.class);
        registerBounds(registration, UniversalResourceScreen.class);
        registerGhost(registration, (Class) com.example.mekanismmagic.integration.universal.client.UniversalMachineScreen.class);
        registerGhost(registration, com.example.mekanismmagic.integration.universal.client.UniversalFactoryScreen.class);
    }


    private static <S extends NativeMagicMachineScreen<?, ?>> void registerBounds(
            mezz.jei.api.registration.IGuiHandlerRegistration registration, Class<S> screen) {
        registration.addGuiScreenHandler(screen, gui -> {
            if (!gui.hasInlineMachineSettings() || gui.width <= 1 || gui.height <= 1) return null;
            var bounds = com.example.mekanismmagic.integration.universal.client.WorkshopSidebars.occupiedBounds(gui);
            return new ScreenBounds(gui.getClass(), bounds.getX(), bounds.getY(), bounds.getWidth(), bounds.getHeight(),
                    gui.width, gui.height);
        });
        registration.addGuiContainerHandler(screen, new mezz.jei.api.gui.handlers.IGuiContainerHandler<S>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(S gui) {
                return mekanism.client.recipe_viewer.GuiElementHandler.getGuiExtraAreas(gui);
            }
        });
    }

    private record ScreenBounds(Class<? extends Screen> screenClass, int guiLeft, int guiTop, int guiXSize, int guiYSize,
                                int screenWidth, int screenHeight) implements IGuiProperties { }

    private static <S extends com.example.mekanismmagic.client.screen.NativeMagicMachineScreen<?, ?>> void registerGhost(
            mezz.jei.api.registration.IGuiHandlerRegistration registration, Class<S> screen) {
        registration.addGhostIngredientHandler(screen, new mezz.jei.api.gui.handlers.IGhostIngredientHandler<S>() {
            @Override public <I> List<Target<I>> getTargetsTyped(S gui, mezz.jei.api.ingredients.ITypedIngredient<I> typed, boolean start) {
                if (!(gui.getMenu().getTileEntity() instanceof com.example.mekanismmagic.integration.universal.UniversalOrderHost host)
                        || host.orderProfile() == UniversalMachineProfile.MATRIX || !(typed.getIngredient() instanceof ItemStack item)) return List.of();
                var eligible = UniversalRecipeCatalog.read(Minecraft.getInstance().level).stream()
                        .filter(row -> !row.dynamic() && row.profile() == host.orderProfile() && ItemStack.isSameItemSameComponents(item, row.output()))
                        .map(UniversalRecipeDisplay::id).distinct().toList();
                if (eligible.size() != 1) return List.of();
                var panel = gui instanceof com.example.mekanismmagic.integration.universal.client.UniversalFactoryScreen
                        ? com.example.mekanismmagic.integration.universal.UniversalPanelLayout.FACTORY : host.orderProfile().panel();
                var box = panel.selector();
                return List.of(new Target<>() {
                    @Override public net.minecraft.client.renderer.Rect2i getArea() {
                        return new net.minecraft.client.renderer.Rect2i(gui.getGuiLeft() + box.x(), gui.getGuiTop() + box.y(), box.width(), box.height());
                    }
                    @Override public void accept(I ingredient) { sendLock(gui.getMenu(), eligible.getFirst()); }
                });
            }
            @Override public void onComplete() {}
        });
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        for (var profile : UniversalMachineProfile.values()) {
            if (enabled(profile)) {
                registration.addRecipeCategories(new UniversalMagicJeiCategory(gui, TYPES.get(profile), profile));
            }
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var profile : UniversalMachineProfile.values()) {
            if (enabled(profile)) {
                registration.addRecipeCatalysts(TYPES.get(profile), UniversalRecipeViewerTypes.type(profile).iconStack());
            }
        }
        if (ModCompatibility.arsNouveauMachineContentEnabled()) {
            // Focus-dependent apparatus output uses the existing exact JEI implementation.
            registration.addRecipeCatalysts(ArsNouveauJeiIntegration.APPARATUS_RECIPE_TYPE,
                    UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK,
                    UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_BLOCK);
        }
        if (ModCompatibility.occultismLoaded()) {
            registration.addRecipeCatalyst(UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK,
                    com.example.mekanismmagic.integration.jei.SpiritJeiRecipeTypes.all());
            registration.addRecipeCatalyst(UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_BLOCK,
                    com.example.mekanismmagic.integration.jei.MekanismMagicJeiPlugin.MINI_RITUAL_TYPE);
        }
        for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals("mekanism_magic")) continue;
            if (id.getPath().endsWith("_universal_conversion_factory")) {
                registration.addRecipeCatalyst(block, TYPES.get(UniversalMachineProfile.CONVERSION));
                if (ModCompatibility.occultismLoaded()) {
                    registration.addRecipeCatalyst(block, com.example.mekanismmagic.integration.jei.SpiritJeiRecipeTypes.all());
                }
                if (ModCompatibility.naturesAuraLoaded()) {
                    registration.addRecipeCatalyst(block,
                            com.example.mekanismmagic.integration.naturesaura.client.NaturesAuraJeiIntegration.OFFERING_TYPE);
                }
            } else if (id.getPath().endsWith("_universal_assembly_factory")) {
                registration.addRecipeCatalyst(block, TYPES.get(UniversalMachineProfile.ASSEMBLY));
                if (ModCompatibility.arsNouveauMachineContentEnabled()) {
                    registration.addRecipeCatalyst(block, ArsNouveauJeiIntegration.APPARATUS_RECIPE_TYPE);
                }
            }
        }
    }

    @Override
    public synchronized void registerRecipes(IRecipeRegistration registration) {
        ClientLevel level = Minecraft.getInstance().level;
        displayed.clear();
        displayed.putAll(read(level));
        displayed.forEach((profile, rows) -> registration.addRecipes(TYPES.get(profile), rows));
        remember(level);
    }

    @Override
    public synchronized void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        if (UniversalMachineContentModule.INSTANCE.isLoaded() && !listening) {
            NeoForge.EVENT_BUS.register(this);
            listening = true;
        }
        scheduleRefresh(null, null);
    }

    @Override
    public synchronized void onRuntimeUnavailable() {
        if (listening) {
            NeoForge.EVENT_BUS.unregister(this);
            listening = false;
        }
        clearWorld();
    }

    @SubscribeEvent
    public synchronized void onRecipesUpdated(RecipesUpdatedEvent event) {
        com.example.mekanismmagic.integration.universal.UniversalProcessRecipe.invalidate(event.getRecipeManager());
        scheduleRefresh(null, event.getRecipeManager());
    }

    @SubscribeEvent
    public synchronized void onClientLoggedIn(ClientPlayerNetworkEvent.LoggingIn event) {
        if (event.getPlayer().level() instanceof ClientLevel level) scheduleRefresh(level, null);
    }

    @SubscribeEvent
    public synchronized void onClientPlayerCloned(ClientPlayerNetworkEvent.Clone event) {
        if (event.getPlayer().level() instanceof ClientLevel level) scheduleRefresh(level, null);
    }

    @SubscribeEvent
    public synchronized void onClientDisconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        clearWorld();
    }

    private void scheduleRefresh(ClientLevel context, RecipeManager synchronizedManager) {
        IJeiRuntime target = runtime;
        if (target == null || !UniversalMachineContentModule.INSTANCE.isLoaded()) return;
        Minecraft.getInstance().execute(() -> refresh(target, context, synchronizedManager));
    }

    private synchronized void refresh(IJeiRuntime target, ClientLevel context, RecipeManager synchronizedManager) {
        if (runtime != target) return;
        ClientLevel level = context == null ? Minecraft.getInstance().level : context;
        if (level == null || synchronizedManager != null && synchronizedManager != level.getRecipeManager()) return;
        if (synchronizedManager == null && displayedManager == level.getRecipeManager()
                && displayedRegistries == level.registryAccess() && level.dimension().equals(displayedDimension)) return;

        IRecipeManager recipes = target.getRecipeManager();
        boolean reuse = displayedRegistries == level.registryAccess();
        read(level).forEach((profile, fresh) -> displayed.put(profile,
                reconcile(recipes, TYPES.get(profile), displayed.getOrDefault(profile, List.of()), fresh, reuse)));
        remember(level);
    }

    private void remember(ClientLevel level) {
        displayedManager = level == null ? null : level.getRecipeManager();
        displayedRegistries = level == null ? null : level.registryAccess();
        displayedDimension = level == null ? null : level.dimension();
    }

    private void clearWorld() {
        runtime = null;
        displayed.clear();
        remember(null);
    }

    private static Map<UniversalMachineProfile, List<UniversalRecipeDisplay>> read(ClientLevel level) {
        var rows = new EnumMap<UniversalMachineProfile, List<UniversalRecipeDisplay>>(UniversalMachineProfile.class);
        for (var profile : UniversalMachineProfile.values()) {
            if (enabled(profile)) rows.put(profile, new ArrayList<>());
        }
        if (level != null && !rows.isEmpty()) {
            for (var recipe : UniversalRecipeCatalog.read(level)) {
                add(rows, recipe.profile(), recipe);
                if (recipe.matrixCompatible() && recipe.profile() != UniversalMachineProfile.MATRIX) {
                    add(rows, UniversalMachineProfile.MATRIX, recipe);
                }
            }
        }
        return rows;
    }

    private static void add(Map<UniversalMachineProfile, List<UniversalRecipeDisplay>> rows,
                            UniversalMachineProfile profile, UniversalRecipeDisplay recipe) {
        List<UniversalRecipeDisplay> recipes = rows.get(profile);
        if (recipes != null) recipes.add(recipe);
    }

    private static List<UniversalRecipeDisplay> reconcile(IRecipeManager manager, RecipeType<UniversalRecipeDisplay> type,
                                                          List<UniversalRecipeDisplay> previous,
                                                          List<UniversalRecipeDisplay> fresh, boolean reuse) {
        Map<ResourceLocation, UniversalRecipeDisplay> remaining = new LinkedHashMap<>();
        for (var row : previous) remaining.put(row.id(), row);
        List<UniversalRecipeDisplay> registered = new ArrayList<>();
        List<UniversalRecipeDisplay> added = new ArrayList<>();
        List<UniversalRecipeDisplay> obsolete = new ArrayList<>();
        for (var row : fresh) {
            var old = remaining.remove(row.id());
            if (reuse && old != null && old.matches(row)) {
                registered.add(old);
            } else {
                if (old != null) obsolete.add(old);
                registered.add(row);
                added.add(row);
            }
        }
        obsolete.addAll(remaining.values());
        if (!obsolete.isEmpty()) manager.hideRecipes(type, obsolete);
        if (!added.isEmpty()) {
            manager.addRecipes(type, added);
            manager.unhideRecipes(type, added);
        }
        return List.copyOf(registered);
    }

    private static boolean enabled(UniversalMachineProfile profile) {
        return switch (profile) {
            case CONVERSION -> UniversalMachineContentModule.isConversionEnabled();
            case ASSEMBLY -> UniversalMachineContentModule.isAssemblyEnabled();
            case RITUAL -> UniversalMachineContentModule.isRitualEnabled();
            case MATRIX -> UniversalMachineContentModule.isMatrixEnabled();
        };
    }

    private static Map<UniversalMachineProfile, RecipeType<UniversalRecipeDisplay>> createTypes() {
        var types = new EnumMap<UniversalMachineProfile, RecipeType<UniversalRecipeDisplay>>(UniversalMachineProfile.class);
        for (var profile : UniversalMachineProfile.values()) {
            ResourceLocation id = UniversalRecipeViewerTypes.type(profile).id();
            types.put(profile, RecipeType.create(id.getNamespace(), id.getPath(), UniversalRecipeDisplay.class));
        }
        return Map.copyOf(types);
    }
}
