package com.example.mekanismmagic.uitest;

import com.example.mekanismmagic.MekanismMagic;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Real client model/atlas acceptance, compiled only in the development-startup test source set. */
public final class ExtendedMachineModelAcceptance {
    private static final List<Direction> FACINGS = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    private static final float EPSILON = 0.00002F;
    private static boolean inspected;
    private static List<String> inspectedIds = List.of();

    private ExtendedMachineModelAcceptance() { }

    /** The manifest is the native-export validation.json; javaPath may override its sibling id.json reference. */
    public static Map<String, Object> inspect(Minecraft mc, Path validationManifest) throws IOException {
        inspected = false;
        requireNoWorld(mc);
        Path manifestPath = validationManifest.toAbsolutePath().normalize();
        byte[] manifestBytes = Files.readAllBytes(manifestPath);
        JsonObject manifest = json(manifestBytes);
        require(manifest.has("status") && "PASS".equals(manifest.get("status").getAsString()),
                "Model source validation did not pass");
        require(manifest.has("models") && !manifest.getAsJsonArray("models").isEmpty(),
                "Model manifest must describe the approved machines");
        Map<String, JsonObject> entries = new LinkedHashMap<>();
        for (var element : manifest.getAsJsonArray("models")) {
            JsonObject entry = element.getAsJsonObject();
            String id = entry.get("id").getAsString();
            require(id.matches("[a-z0-9_]+") && entries.putIfAbsent(id, entry) == null,
                    "Invalid or duplicate model manifest ID: " + id);
        }
        require(entries.size() == manifest.getAsJsonArray("models").size(), "Incomplete model manifest");

        List<Map<String, Object>> models = new ArrayList<>();
        Set<String> allSprites = new LinkedHashSet<>();
        int stateCount = 0;
        for (String id : entries.keySet()) {
            JsonObject entry = entries.get(id);
            String expectedHash = entry.has("javaSha256") ? entry.get("javaSha256").getAsString()
                    : entry.get("javaSha").getAsString();
            require(expectedHash.matches("(?i)[0-9a-f]{64}"), "Invalid Java-export hash for " + id);
            Path reference = entry.has("javaPath") ? Path.of(entry.get("javaPath").getAsString())
                    : Path.of(id + ".json");
            if (!reference.isAbsolute()) reference = manifestPath.getParent().resolve(reference);
            reference = reference.toAbsolutePath().normalize();
            byte[] sourceBytes = Files.readAllBytes(reference);
            require(sha256(sourceBytes).equalsIgnoreCase(expectedHash), "Native JSON changed after its validation: " + reference);
            int expectedFaces = faceCount(json(sourceBytes), id);
            ResourceLocation modelFile = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,
                    "models/block/" + id + ".json");
            var resource = mc.getResourceManager().getResource(modelFile)
                    .orElseThrow(() -> new AssertionError("Client ResourceManager omitted " + modelFile));
            byte[] loadedBytes;
            try (var stream = resource.open()) { loadedBytes = stream.readAllBytes(); }
            String actualHash = sha256(loadedBytes);
            require(actualHash.equalsIgnoreCase(expectedHash),
                    "Client selected a stale or overridden model: " + modelFile + " from " + resource.sourcePackId());

            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id))
                    .orElseThrow(() -> new AssertionError("Unregistered model acceptance machine " + id));
            BlockState base = block.defaultBlockState();
            DirectionProperty facing = (DirectionProperty) base.getProperties().stream()
                    .filter(property -> property instanceof DirectionProperty && property.getName().equals("facing"))
                    .findFirst().orElseThrow(() -> new AssertionError("No machine facing property: " + id));
            BooleanProperty active = (BooleanProperty) base.getProperties().stream()
                    .filter(property -> property instanceof BooleanProperty && property.getName().equals("active"))
                    .findFirst().orElseThrow(() -> new AssertionError("No machine active property: " + id));
            require(new LinkedHashSet<>(facing.getPossibleValues()).equals(new LinkedHashSet<>(FACINGS)),
                    "Machine must expose exactly the four horizontal facings: " + id);
            List<Map<String, Object>> states = new ArrayList<>();
            for (Direction direction : FACINGS) for (boolean running : new boolean[]{false, true}) {
                BlockState state = base.setValue(facing, direction).setValue(active, running);
                BakedModel baked = mc.getBlockRenderer().getBlockModel(state);
                require(baked != null && baked != mc.getModelManager().getMissingModel(), "Missing baked block model: " + state);
                QuadAudit audit = inspectQuads(baked, state, id + "/" + direction + "/active=" + running);
                require(audit.quads() == expectedFaces, "Baked face count differs from native JSON for " + state
                        + ": expected " + expectedFaces + ", got " + audit.quads());
                allSprites.addAll(audit.sprites());
                states.add(Map.of("facing", direction.getName(), "active", running,
                        "quads", audit.quads(), "textureCount", audit.sprites().size(), "particle", audit.particle()));
                stateCount++;
            }

            ItemStack item = new ItemStack(block);
            require(!item.isEmpty(), "Machine has no real block item: " + id);
            BakedModel itemModel = mc.getItemRenderer().getModel(item, null, null, 0);
            require(itemModel != null && itemModel != mc.getModelManager().getMissingModel()
                            && !itemModel.isCustomRenderer(), "Missing or unexpected custom item model: " + id);
            int itemFaces = 0;
            Set<String> itemSprites = new LinkedHashSet<>();
            List<BakedModel> passes = itemModel.getRenderPasses(item, false);
            require(!passes.isEmpty(), "ItemRenderer returned no render passes for " + id);
            for (BakedModel pass : passes) {
                require(pass != mc.getModelManager().getMissingModel(), "Missing ItemRenderer pass for " + id);
                QuadAudit audit = inspectQuads(pass, null, id + "/item");
                itemFaces += audit.quads();
                itemSprites.addAll(audit.sprites());
            }
            require(itemFaces == expectedFaces, "ItemRenderer did not inherit the full approved block geometry: " + id
                    + ": expected " + expectedFaces + ", got " + itemFaces);
            allSprites.addAll(itemSprites);
            Map<String, Object> model = new LinkedHashMap<>();
            model.put("id", id);
            model.put("sourceJson", reference.toString());
            model.put("loadedResource", modelFile.toString());
            model.put("sourcePack", resource.sourcePackId());
            model.put("javaSha256", actualHash);
            model.put("expectedFaces", expectedFaces);
            model.put("states", states);
            model.put("itemQuads", itemFaces);
            model.put("itemTextures", List.copyOf(itemSprites));
            model.put("status", "PASS");
            models.add(model);
        }
        requireNoWorld(mc);
        require(stateCount == 8 * entries.size() && models.size() == entries.size(), "Incomplete native model acceptance");
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("status", "PASS");
        report.put("validationManifest", manifestPath.toString());
        report.put("validationManifestSha256", sha256(manifestBytes));
        report.put("worldOpened", false);
        report.put("blockStates", stateCount);
        report.put("itemModels", models.size());
        report.put("textureCount", allSprites.size());
        report.put("textures", List.copyOf(allSprites));
        report.put("models", models);
        inspectedIds = List.copyOf(entries.keySet());
        inspected = true;
        return report;
    }

    private static QuadAudit inspectQuads(BakedModel model, BlockState state, String label) {
        Set<String> sprites = new LinkedHashSet<>();
        String particle = inspectSprite(model.getParticleIcon(ModelData.EMPTY), label + "/particle");
        sprites.add(particle);
        int count = 0;
        for (int side = -1; side < Direction.values().length; side++) {
            Direction direction = side < 0 ? null : Direction.values()[side];
            List<BakedQuad> quads = model.getQuads(state, direction, RandomSource.create(42L), ModelData.EMPTY, null);
            require(quads != null, "Null baked quad list: " + label + "/" + direction);
            for (BakedQuad quad : quads) {
                TextureAtlasSprite sprite = quad.getSprite();
                sprites.add(inspectSprite(sprite, label + "/face"));
                int[] vertices = quad.getVertices();
                require(vertices != null && vertices.length % 4 == 0 && vertices.length / 4 >= 6,
                        "Invalid baked vertex format: " + label);
                int stride = vertices.length / 4;
                for (int vertex = 0; vertex < 4; vertex++) {
                    int start = vertex * stride;
                    for (int axis = 0; axis < 3; axis++) {
                        float position = Float.intBitsToFloat(vertices[start + axis]);
                        require(Float.isFinite(position) && position >= -EPSILON && position <= 1 + EPSILON,
                                "Non-finite or out-of-block baked vertex: " + label + " / " + position);
                    }
                    float u = Float.intBitsToFloat(vertices[start + 4]);
                    float v = Float.intBitsToFloat(vertices[start + 5]);
                    require(Float.isFinite(u) && Float.isFinite(v)
                                    && u >= sprite.getU0() - EPSILON && u <= sprite.getU1() + EPSILON
                                    && v >= sprite.getV0() - EPSILON && v <= sprite.getV1() + EPSILON,
                            "Baked UV escaped its resolved atlas sprite: " + label);
                }
                count++;
            }
        }
        require(count > 0, "Empty baked model: " + label);
        return new QuadAudit(count, List.copyOf(sprites), particle);
    }

    private static String inspectSprite(TextureAtlasSprite sprite, String label) {
        require(sprite != null && sprite.contents() != null
                        && !MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name())
                        && sprite.contents().width() > 0 && sprite.contents().height() > 0,
                "Missing/pink texture atlas sprite: " + label);
        return sprite.contents().name().toString();
    }

    private static int faceCount(JsonObject model, String id) {
        require(model.has("elements") && !model.getAsJsonArray("elements").isEmpty(), "Native JSON has no geometry: " + id);
        int count = 0;
        for (var element : model.getAsJsonArray("elements")) {
            JsonObject cube = element.getAsJsonObject();
            require(cube.has("faces"), "Native cube has no faces: " + id);
            for (var face : cube.getAsJsonObject("faces").entrySet()) {
                if (!face.getValue().isJsonNull() && face.getValue().getAsJsonObject().has("texture")) count++;
            }
        }
        require(count > 0, "Native JSON has no textured faces: " + id);
        return count;
    }

    /** Opens only an isolated test board, after successful inspection and a genuine main-menu arrival. */
    public static void capture(Minecraft mc, Consumer<Map<String, Object>> success, Consumer<Throwable> failure) {
        try {
            require(inspected, "Inspect approved models before requesting a native item-board screenshot");
            requireNoWorld(mc);
            require(mc.screen instanceof TitleScreen && mc.getOverlay() == null,
                    "Native item-board capture must start at the genuine unobscured title screen");
            mc.setScreen(new NativeItemBoard(mc, inspectedIds, success, failure));
        } catch (Throwable problem) { failure.accept(problem); }
    }

    private static final class NativeItemBoard extends Screen {
        private final Minecraft client;
        private final List<String> ids;
        private final Consumer<Map<String, Object>> success;
        private final Consumer<Throwable> failure;
        private int frames;
        private boolean submitted;

        private NativeItemBoard(Minecraft client, List<String> ids, Consumer<Map<String, Object>> success, Consumer<Throwable> failure) {
            super(Component.literal("Native machine model acceptance"));
            this.client = client;
            this.ids = List.copyOf(ids);
            this.success = success;
            this.failure = failure;
        }

        @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (submitted) return;
            try {
                requireNoWorld(client);
                graphics.fill(0, 0, width, height, 0xFF151B23);
                graphics.drawCenteredString(font, "Mekanism Magic / native Minecraft item models", width / 2, 10, 0xFFE4EAF2);
                int columns = ids.size() > 15 ? 5 : 3;
                int cellWidth = Math.max(1, (width - 20) / columns);
                int rows = (ids.size() + columns - 1) / columns;
                int cellHeight = Math.max(1, (height - 42) / rows);
                for (int index = 0; index < ids.size(); index++) {
                    int x = 10 + index % columns * cellWidth, y = 30 + index / columns * cellHeight;
                    graphics.fill(x + 2, y + 2, x + cellWidth - 2, y + cellHeight - 2, 0xFF242D38);
                    var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, ids.get(index)));
                    ItemStack item = new ItemStack(block);
                    float scale = Math.max(1, Math.min(3.5F, (cellHeight - 21) / 16F));
                    graphics.pose().pushPose();
                    try {
                        graphics.pose().translate(x + (cellWidth - 16 * scale) / 2, y + 4, 20);
                        graphics.pose().scale(scale, scale, 1);
                        graphics.renderItem(item, 0, 0);
                    } finally { graphics.pose().popPose(); }
                    String label = font.plainSubstrByWidth(item.getHoverName().getString(), Math.max(1, cellWidth - 10));
                    graphics.drawCenteredString(font, label, x + cellWidth / 2, y + cellHeight - 14, 0xFFD5DFEB);
                }
                graphics.flush();
                if (++frames >= 5) {
                    submitted = true;
                    String name = "extended-native-machine-items-" + UUID.randomUUID() + ".png";
                    Path screenshot = client.gameDirectory.toPath().resolve("screenshots").resolve(name).toAbsolutePath().normalize();
                    require(!Files.exists(screenshot), "Refusing to replace an existing acceptance screenshot");
                    Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(), message -> client.execute(() -> {
                        try {
                            requireNoWorld(client);
                            require(Files.isRegularFile(screenshot) && Files.size(screenshot) > 100,
                                    "Screenshot was canceled or failed: " + message.getString());
                            success.accept(Map.of("status", "PASS", "screenshot", screenshot.toString(),
                                    "renderedItems", ids.size(), "renderedFrames", frames,
                                    "renderer", "GuiGraphics.renderItem", "worldOpened", false));
                        } catch (Throwable problem) { failure.accept(problem); }
                    }));
                }
            } catch (Throwable problem) {
                submitted = true;
                failure.accept(problem);
            }
        }

        @Override public boolean shouldCloseOnEsc() { return false; }
        @Override public boolean isPauseScreen() { return false; }
    }

    private static JsonObject json(byte[] bytes) {
        String value = new String(bytes, StandardCharsets.UTF_8);
        return JsonParser.parseString(value.startsWith("\uFEFF") ? value.substring(1) : value).getAsJsonObject();
    }

    private static String sha256(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static void requireNoWorld(Minecraft mc) {
        require(mc.level == null && mc.player == null && mc.getSingleplayerServer() == null,
                "Model acceptance must not open or depend on a world");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private record QuadAudit(int quads, List<String> sprites, String particle) { }
}
