package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.container.MachinePanelLayout.Box;

/** Machine controls above the unchanged player inventory. */
public enum UniversalPanelLayout {
    A1(176, 208, 2, 2, 2, 2, 19, 125, 37, 88, 58, 66, 116),
    CONVERSION(176, 208, 3, 2, 2, 2, 11, 129, 37, 88, 69, 77, 120),
    A2(204, 224, 3, 3, 2, 3, 18, 148, 39, 103, 75, 83, 139),
    RITUAL(216, 224, 4, 4, 2, 3, 16, 159, 28, 103, 97, 106, 145),
    FACTORY(236, 224, 3, 3, 3, 3, 20, 159, 39, 103, 78, 86, 150),
    RESOURCE(176, 206, 0, 0, 0, 0, 0, 0, 0, 91, 0, 0, 160);

    public static final int RESOURCE_PICKER_PAGE_SIZE = 12;

    public final int width, height, inputColumns, inputRows, outputColumns, outputRows;
    private final int inputX, outputX, slotsY, supportY, fluidA, fluidB, fluidOutput;

    UniversalPanelLayout(int width, int height, int inputColumns, int inputRows, int outputColumns, int outputRows,
                         int inputX, int outputX, int slotsY, int supportY, int fluidA, int fluidB, int fluidOutput) {
        this.width = width;
        this.height = height;
        this.inputColumns = inputColumns;
        this.inputRows = inputRows;
        this.outputColumns = outputColumns;
        this.outputRows = outputRows;
        this.inputX = inputX;
        this.outputX = outputX;
        this.slotsY = slotsY;
        this.supportY = supportY;
        this.fluidA = fluidA;
        this.fluidB = fluidB;
        this.fluidOutput = fluidOutput;
    }

    public Box input(int index) { return slot(inputX, slotsY, index, inputColumns); }
    public Box output(int index) { return slot(outputX, this == RITUAL ? slotsY + 9 : slotsY, index, outputColumns); }
    public Box medium(int index) { return slot(8, supportY, index, 4); }
    public Box selector() { return new Box(width - 42, 19, 14, 14); }
    public static Box settings(int panelWidth) { return new Box(panelWidth - 34, 2, 13, 13); }
    public Box settings() { return settings(width); }
    public Box collectorBanner() { return new Box(19, 19, width - 38, 14); }
    public Box cancel() { return new Box(width - 24, 19, 14, 14); }

    public Box charger(UniversalMachineProfile profile) {
        int x = switch (this) {
            case A1, CONVERSION -> 84;
            case A2 -> 108;
            case RITUAL -> 144;
            case FACTORY -> profile == UniversalMachineProfile.ASSEMBLY ? 106 : 84;
            case RESOURCE -> 23;
        };
        return new Box(x, this == RESOURCE ? 72 : supportY, 18, 18);
    }

    public Box ritualMedium(int index) { return slot(83, supportY, index, 3); }

    public Box power(UniversalMachineProfile profile) {
        int x = this == RESOURCE ? 46 : charger(profile).x() + 22;
        return new Box(x, supportY, width - x - 8, 8);
    }

    public Box magic(UniversalMachineProfile profile) {
        var power = power(profile);
        return new Box(power.x(), power.y() + 10, power.width(), 8);
    }

    public Box liquid(int id) {
        if (this == RESOURCE) return new Box(fluidOutput, 47, 8, 38);
        return new Box(id == 0 ? fluidA : id == 1 ? fluidB : fluidOutput,
                slotsY + (inputRows * 18 - 26) / 2, 6, 26);
    }

    public Box arrow() {
        int x = switch (this) {
            case A1 -> 81;
            case CONVERSION -> 91;
            case FACTORY -> 108;
            case RITUAL -> 118;
            default -> 103;
        };
        return new Box(x, slotsY + (inputRows * 18 - 15) / 2, 20, 15);
    }

    public Box resourceInput() { return new Box(19, 38, 55, 31); }
    public Box resourceOutput() { return new Box(101, 38, 55, 31); }
    public Box resourceArrow() { return new Box(77, 45, 22, 15); }
    public Box resourcePicker() { return new Box(5, 16, 166, 72); }
    public Box resourcePickerChoice(int index) {
        return new Box(5 + index % 3 * 52, 18 + index / 3 * 13, 50, 12);
    }

    public Box workerSummary() { return new Box(8, 19, 76, 14); }
    public Box workerPicker() { return new Box(8, 35, 128, 66); }

    static Box slot(int x, int y, int index, int columns) {
        return new Box(x + index % columns * 18, y + index / columns * 18, 18, 18);
    }
}
