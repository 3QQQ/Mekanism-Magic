package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.integration.astralsorcery.client.AstralSorceryJeiRegistration;
import com.example.mekanismmagic.integration.jade.MachineJadeData;
import com.example.mekanismmagic.integration.jade.MagicMachineJadeProvider;
import com.example.mekanismmagic.integration.universal.UniversalFactoryBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalProductionRegistries;
import com.example.mekanismmagic.integration.universal.client.UniversalProductionRecipeViewerTypes;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.impl.Tooltip;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class DevelopmentAuxiliaryChecks {
    static final boolean ENABLED = Boolean.getBoolean("mekanism_magic.development_auxiliary");
    private static final Map<BlockPos, CompoundTag> JADE_PAYLOADS = new ConcurrentHashMap<>();
    private static final Map<String, Object> JADE_LINES = new LinkedHashMap<>();

    private DevelopmentAuxiliaryChecks() { }

    static Map<String, Object> verifyJei(IJeiRuntime runtime) {
        var recipes = runtime.getRecipeManager();
        var type = AstralSorceryJeiRegistration.CONDENSATION_TYPE;
        var entries = recipes.createRecipeLookup(type).get().toList();
        var catalysts = recipes.createRecipeCatalystLookup(type).getItemStack();
        check(catalysts.noneMatch(stack -> stack.is(UniversalProductionRegistries.RESOURCE_BLOCK.asItem())),
                "Universal resource machine advertised a disabled Lightwell route in JEI");
        var helper = runtime.getJeiHelpers().getFocusFactory();
        long waterAndLava = 0;
        for (var entry : entries) {
            var fluid = entry.recipe().getGeneratedFluid();
            if (fluid != Fluids.WATER && fluid != Fluids.LAVA) continue;
            var layout = recipes.createRecipeLayoutDrawable(recipes.getRecipeCategory(type), entry, helper.getEmptyFocusGroup())
                    .orElseThrow();
            var declared = layout.getRecipeSlotsView().findSlotByName("generated_fluid").orElseThrow()
                    .getIngredients(NeoForgeTypes.FLUID_STACK).findFirst().orElseThrow();
            check(declared.getFluid() == fluid, "JEI rendered the wrong Lightwell fluid");
            waterAndLava++;
        }
        check(waterAndLava == 5, "JEI omitted a native water or lava sample");
        var power = recipes.getRecipeType(UniversalProductionRecipeViewerTypes.POWER).orElseThrow();
        check(recipes.createRecipeCatalystLookup(power).getItemStack()
                        .anyMatch(stack -> stack.is(UniversalProductionRegistries.RESOURCE_BLOCK.asItem())),
                "The resource machine lost its ordinary production category");
        return Map.of("lightwellRecipes", entries.size(), "waterAndLavaRecipes", waterAndLava, "resourceMachineLightwellCatalyst", false);
    }

    static void captureJade(ServerPlayer player, BlockEntity tile) {
        if (tile instanceof UniversalMagicResourceBlockEntity resource) {
            resource.restoreGeneratedLightwellFluid(UniversalMagicResources.WATER, 73);
        } else if (tile instanceof UniversalFactoryBlockEntity factory) {
            factory.fluids().sync(0, new FluidStack(Fluids.WATER, 123));
        } else {
            return;
        }
        var data = new CompoundTag();
        var accessor = accessor(tile, player, player.serverLevel(), data, false);
        check(MagicMachineJadeProvider.INSTANCE.shouldRequestData(accessor), "Jade did not request a universal machine");
        MagicMachineJadeProvider.INSTANCE.appendServerData(data, accessor);
        var snapshot = data.getCompound(MachineJadeData.KEY);
        check(snapshot.contains("magicCapacity", Tag.TAG_INT) && snapshot.getList("tanks", Tag.TAG_COMPOUND).size() > 0,
                "Jade did not publish the actual magic balance and fluid stock");
        JADE_PAYLOADS.put(tile.getBlockPos().immutable(), data);
    }

    static void verifyJade(Minecraft mc, BlockPos pos, String id) {
        var data = JADE_PAYLOADS.remove(pos);
        if (data == null) return;
        var tile = mc.level.getBlockEntity(pos);
        check(tile != null, "No client block entity for Jade at " + pos);
        var compact = new Tooltip();
        MagicMachineJadeProvider.INSTANCE.appendTooltip(compact, accessor(tile, mc.player, mc.level, data, false), null);
        var snapshot = data.getCompound(MachineJadeData.KEY);
        int lanes = snapshot.getList("laneStatus", Tag.TAG_COMPOUND).size();
        check(compact.size() >= 3 && compact.getMessage().contains("mB"), "Jade lost the fluid tooltip line");
        int detailedLines = compact.size();
        if (lanes > 0) {
            var detailed = new Tooltip();
            MagicMachineJadeProvider.INSTANCE.appendTooltip(detailed, accessor(tile, mc.player, mc.level, data, true), null);
            detailedLines = detailed.size();
            check(detailedLines - compact.size() == lanes - 1,
                    "Jade details did not contain all lanes: compact=" + compact.size() + ", details=" + detailedLines + ", lanes=" + lanes);
        }
        JADE_LINES.put(id, Map.of("compactLines", compact.size(), "detailedLines", detailedLines, "detailedLanes", lanes));
    }

    static Map<String, Object> jadeResults() {
        return Map.copyOf(JADE_LINES);
    }

    private static BlockAccessor accessor(BlockEntity tile, Player player, Level level, CompoundTag data, boolean details) {
        return (BlockAccessor) Proxy.newProxyInstance(DevelopmentAuxiliaryChecks.class.getClassLoader(),
                new Class<?>[] {BlockAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockEntity" -> tile;
                    case "getPlayer" -> player;
                    case "getLevel" -> level;
                    case "getServerData" -> data;
                    case "showDetails" -> details;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
