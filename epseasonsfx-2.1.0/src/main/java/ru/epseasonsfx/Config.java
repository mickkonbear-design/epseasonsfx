package ru.epseasonsfx;

import net.neoforged.neoforge.common.ModConfigSpec;

final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    static final ModConfigSpec.DoubleValue LITTER = B.comment("Густота осеннего опада, 0 = выключен")
            .defineInRange("litterDensity", 1.0, 0.0, 2.0);
    static final ModConfigSpec.IntValue SNOW_MAX = B.comment("Максимальная высота сугроба в слоях")
            .defineInRange("snowMaxLayers", 4, 1, 8);
    static final ModConfigSpec.IntValue RADIUS = B.comment("Радиус перекраски в чанках")
            .defineInRange("radius", 10, 2, 16);
    static final ModConfigSpec.IntValue CHUNKS_PER_TICK = B.comment("Чанков за тик (после сна втрое+ больше)")
            .defineInRange("chunksPerTick", 4, 1, 20);
    static final ModConfigSpec.BooleanValue WEATHER = B.comment("Мод управляет погодой по сезону")
            .define("controlWeather", true);
    static final ModConfigSpec SPEC = B.build();
}
