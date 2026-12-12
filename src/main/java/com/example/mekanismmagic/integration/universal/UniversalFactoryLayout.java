package com.example.mekanismmagic.integration.universal;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/** Slot positions shared by the factory block entity, menu and screen. */
public record UniversalFactoryLayout(UniversalMachineProfile profile, int lanes) {
    public static final int PAGE_SIZE = 9;
    static final int MAX_LANES = 17;
    public static final int HEIGHT = UniversalPanelLayout.FACTORY.height;
    public static final int CHARGER_X = 9;
    public static final int CHARGER_Y = 108;
    public static final int TOOLBAR_Y = 20;
    public static final int TOOLBAR_HEIGHT = 14;
    public static final int SETUP_WIDTH = 28;
    public static final int ACTION_WIDTH = 45;

    public UniversalFactoryLayout {
        if (profile != UniversalMachineProfile.CONVERSION && profile != UniversalMachineProfile.ASSEMBLY) {
            throw new IllegalArgumentException("Unsupported universal factory profile " + profile);
        }
        if (lanes < 3 || lanes > MAX_LANES || lanes % 2 == 0) {
            throw new IllegalArgumentException("Unsupported factory lane count " + lanes);
        }
    }

    public static UniversalFactoryLayout from(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        int separator = path.indexOf("_universal_");
        if (separator < 0) throw new IllegalArgumentException("Missing factory tier in " + path);
        UniversalMachineProfile profile = switch (path.substring(separator + "_universal_".length())) {
            case "conversion_factory" -> UniversalMachineProfile.CONVERSION;
            case "assembly_factory" -> UniversalMachineProfile.ASSEMBLY;
            default -> throw new IllegalArgumentException("Unknown universal factory " + path);
        };
        int lanes = switch (path.substring(0, separator)) {
            case "basic" -> 3;
            case "advanced" -> 5;
            case "elite" -> 7;
            case "ultimate" -> 9;
            case "absolute" -> 11;
            case "supreme" -> 13;
            case "cosmic" -> 15;
            case "infinite" -> 17;
            default -> throw new IllegalArgumentException("Unknown universal factory tier " + path);
        };
        return new UniversalFactoryLayout(profile, lanes);
    }

    public int width() { return UniversalPanelLayout.FACTORY.width; }
    public int height() { return HEIGHT; }
    public int setupX() { return width() - 18 - SETUP_WIDTH; }
    public int toolbarActionX() { return setupX() - 4 - ACTION_WIDTH; }
    public int pageCount() { return Math.ceilDiv(lanes, PAGE_SIZE); }
    public int firstLane(int page) { return page * PAGE_SIZE; }
    public int visibleLanes(int page) { return Math.min(PAGE_SIZE, lanes - firstLane(page)); }

    /** Returns -1 for the empty cells of the last page and for out-of-range requests. */
    public int laneAt(int page, int column) {
        if (page < 0 || page >= pageCount() || column < 0 || column >= visibleLanes(page)) return -1;
        return firstLane(page) + column;
    }

    /** Left edge of the visible 18px lane border on its own page. */
    public int laneX(int lane) {
        int visible = visibleLanes(lane / PAGE_SIZE);
        int rowWidth = (visible - 1) * 19 + 18;
        return (width() - 18 - rowWidth) / 2 + 5 + (lane % PAGE_SIZE) * 19;
    }

    private int detailOffset() { return (width() - 176) / 2; }

    public int inputX(int lane, int index) {
        return profile == UniversalMachineProfile.CONVERSION ? laneX(lane) + 1 : detailOffset() + 39 + index % 3 * 20;
    }

    public int inputY(int lane, int index) {
        return profile == UniversalMachineProfile.CONVERSION ? 39 + index * 19 : 54 + index / 3 * 19;
    }

    public int outputX(int lane) {
        return profile == UniversalMachineProfile.CONVERSION ? laneX(lane) + 1 : detailOffset() + 140;
    }

    public int outputY(int lane) { return profile == UniversalMachineProfile.CONVERSION ? 88 : 72; }
    public int returnX(int lane) { return outputX(lane); }
    public int returnY(int lane) { return profile == UniversalMachineProfile.CONVERSION ? 88 : 92; }
}
