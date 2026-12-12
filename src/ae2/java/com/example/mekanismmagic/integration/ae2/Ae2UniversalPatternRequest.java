package com.example.mekanismmagic.integration.ae2;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.helpers.IPatternTerminalMenuHost;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.FakeSlot;
import appeng.parts.encoding.EncodingMode;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Compute component-sensitive products against the server's live recipes. Only the active terminal's filters change. */
record Ae2UniversalPatternRequest(int menuId, int profile, ResourceLocation recipe, ResourceLocation branch,
                                 List<ItemStack> items, List<FluidStack> fluids) implements CustomPacketPayload {
    private static final Type<Ae2UniversalPatternRequest> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "universal_pattern_preview"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Ae2UniversalPatternRequest> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Ae2UniversalPatternRequest::menuId,
            ByteBufCodecs.VAR_INT, Ae2UniversalPatternRequest::profile,
            ResourceLocation.STREAM_CODEC, Ae2UniversalPatternRequest::recipe,
            ResourceLocation.STREAM_CODEC, Ae2UniversalPatternRequest::branch,
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(16)), Ae2UniversalPatternRequest::items,
            FluidStack.STREAM_CODEC.apply(ByteBufCodecs.list(2)), Ae2UniversalPatternRequest::fluids,
            Ae2UniversalPatternRequest::new);

    @Override public Type<Ae2UniversalPatternRequest> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        }));
    }

    static boolean supports(UniversalProcessRecipe declaration) {
        return declaration.supportsComponentPattern() && declaration.hasExactPatternFluids();
    }

    record Preview(List<ItemStack> products, String failure) {
        static Preview failed(String key) { return new Preview(List.of(), key); }
        static Preview exact(List<ItemStack> products) { return new Preview(products, null); }
        static Preview stale() { return failed("stale_output"); }
    }

    private Preview resolve(ServerPlayer player, IPatternTerminalMenuHost host, UniversalProcessRecipe declaration) {
        ServerLevel level = player.serverLevel();
        if (profile < 0 || profile >= UniversalMachineProfile.values().length || items.isEmpty()
                || items.stream().anyMatch(stack -> stack.isEmpty() || stack.getCount() > 64 || GenericStack.isWrapped(stack))) {
            return Preview.stale();
        }
        var machine = UniversalMachineProfile.values()[profile];
        if (declaration == null) {
            if (!fluids.isEmpty() || !UniversalProcessRecipe.DEFAULT_BRANCH.equals(branch)) return Preview.stale();
            return UniversalRecipeCatalog.exactDynamicPreview(level, machine, recipe, items)
                    .map(plan -> Preview.exact(List.of(plan.output()))).orElseGet(Preview::stale);
        }
        if (declaration.profile() != machine || !declaration.branch().equals(branch) || !supports(declaration)) {
            return Preview.stale();
        }
        if (declaration.patternUsesInstalledMedia()) {
            return Ae2InstalledMediaPreview.resolve(player, host, recipe, declaration, items, fluids);
        }
        return declaration.exactPatternItems(level, items, fluids).map(Preview::exact).orElseGet(Preview::stale);
    }

    void apply(ServerPlayer player) {
        if (!(player.containerMenu instanceof PatternEncodingTermMenu menu) || menu.containerId != menuId
                || !(menu.getHost() instanceof IPatternTerminalMenuHost host)
                || player.isSpectator() || !menu.stillValid(player)) return;
        var declaration = UniversalProcessRecipe.find(player.serverLevel(), recipe).orElse(null);
        var resolved = resolve(player, host, declaration);
        if (resolved.failure() != null) {
            player.displayClientMessage(Component.translatable("jei.mekanism_magic.dynamic_recipe." + resolved.failure()), true);
            return;
        }
        var outputs = new ArrayList<GenericStack>();
        for (var product : resolved.products()) outputs.add(GenericStack.fromItemStack(product));
        if (declaration != null && !declaration.fluidResult().isEmpty()) {
            outputs.add(GenericStack.fromFluidStack(declaration.fluidResult()));
        }
        var inputs = new ArrayList<GenericStack>();
        for (var item : items) inputs.add(GenericStack.fromItemStack(item));
        // Resolve against the full requirements, but leave a reusable bath in the machine between orders.
        if (declaration == null || !declaration.retainsPatternFluid()) {
            for (var fluid : fluids) inputs.add(GenericStack.fromFluidStack(fluid));
        }
        var inputSlots = menu.getProcessingInputSlots();
        var outputSlots = menu.getProcessingOutputSlots();
        var in = filters(inputSlots, inputs);
        var out = filters(outputSlots, outputs);
        if (in.isEmpty() || out.isEmpty()) {
            player.displayClientMessage(Component.translatable("jei.mekanism_magic.dynamic_recipe.terminal_too_small"), true);
            return;
        }
        // AE2 refreshes the menu's mode from the persistent terminal logic on every broadcast.
        host.getLogic().setMode(EncodingMode.PROCESSING);
        menu.setMode(EncodingMode.PROCESSING);
        for (int i = 0; i < inputSlots.length; i++) inputSlots[i].set(in.get(i));
        for (int i = 0; i < outputSlots.length; i++) outputSlots[i].set(out.get(i));
        menu.broadcastChanges();
    }

    private static List<ItemStack> filters(FakeSlot[] slots, List<GenericStack> stacks) {
        Map<AEKey, Long> amounts = new LinkedHashMap<>();
        for (var stack : stacks) {
            if (stack == null || stack.amount() <= 0) return List.of();
            amounts.merge(stack.what(), stack.amount(), Math::addExact);
        }
        if (amounts.isEmpty() || amounts.size() > slots.length) return List.of();
        var filters = new ArrayList<ItemStack>(slots.length);
        amounts.forEach((key, amount) -> filters.add(GenericStack.wrapInItemStack(key, amount)));
        while (filters.size() < slots.length) filters.add(ItemStack.EMPTY);
        for (int i = 0; i < slots.length; i++) if (!slots[i].canSetFilterTo(filters.get(i))) return List.of();
        return filters;
    }
}
