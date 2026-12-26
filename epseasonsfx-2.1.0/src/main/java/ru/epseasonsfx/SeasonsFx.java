package ru.epseasonsfx;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import sereneseasons.api.season.SeasonHelper;
import sereneseasons.init.ModConfig;

@Mod("epseasonsfx")
public class SeasonsFx {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "epseasonsfx");
    private static final Supplier<AttachmentType<ChunkChanges>> CHANGES = ATTACHMENTS.register("changes",
            () -> AttachmentType.builder(() -> new ChunkChanges()).serialize(ChunkChanges.CODEC).build());
    private static final int WAKE_BURST = 30; // чанков за тик сразу после сна
    private int ticks;
    private int afterSleep = -1;
    private int burst;

    public SeasonsFx(IEventBus modBus, ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, Config.SPEC);
        ATTACHMENTS.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("2")
                .playToClient(SeasonSync.TYPE, SeasonSync.CODEC, (p, ctx) -> SeasonSync.client = p.season()));
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener((SleepFinishedTimeEvent e) -> afterSleep = 2);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> sync((ServerPlayer) e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> sync((ServerPlayer) e.getEntity()));
    }

    private static boolean handled(ServerLevel level) {
        return ModConfig.seasons.isDimensionWhitelisted(level.dimension())
                || level.dimension().location().getNamespace().equals("earthplatform");
    }

    private static void sync(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int season = handled(level) ? WorldState.get(level).season : -1;
        PacketDistributor.sendToPlayer(p, new SeasonSync(season));
    }

    private void tick(ServerTickEvent.Post event) {
        ticks++;
        boolean woke = afterSleep == 0;
        if (afterSleep >= 0) afterSleep--;
        if (woke) burst = 10;
        else if (burst > 0) burst--;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (!handled(level)) continue;
            WorldState state = WorldState.get(level);
            // мир меняется только после сна (и при первом запуске)
            if (woke || state.season < 100) {
                int now = 100 + SeasonHelper.getSeasonState(level).getSubSeason().ordinal();
                if (now != state.season) {
                    int before = state.season;
                    state.season = now;
                    if (before >= 100 && (before - 100) / 3 != (now - 100) / 3) {
                        String text = new String[]{"Снег тает: пришла весна", "Наступило лето",
                                "Листья желтеют: пришла осень", "За ночь пришла зима"}[(now - 100) / 3];
                        level.players().forEach(p -> p.displayClientMessage(Component.literal(text), true));
                    }
                    state.setDirty();
                    level.players().forEach(SeasonsFx::sync);
                }
            }
            if (level.players().isEmpty()) continue;
            if (Config.WEATHER.get() && (woke || ticks % 12000 == 1)) {
                weather(event.getServer().overworld(), (state.season - 100) / 3);
            }
            paintNearPlayers(level, state);
            if (ticks % 20 == 0) slowInSnow(level);
        }
    }

    /** Весна, лето, осень, зима: шанс осадков на ближайшие полдня. */
    private static void weather(ServerLevel world, int season) {
        double chance = new double[]{0.3, 0.15, 0.55, 0.6}[season];
        boolean wet = world.random.nextDouble() < chance;
        boolean thunder = wet && season == 1 && world.random.nextDouble() < 0.5;
        world.setWeatherParameters(wet ? 0 : 12000, wet ? 12000 : 0, wet, thunder);
    }

    /** Сугроб от 3 слоёв замедляет. */
    private static void slowInSnow(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            BlockState at = p.getInBlockState();
            if (at.is(Blocks.SNOW) && at.getValue(SnowLayerBlock.LAYERS) >= 3) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false, false));
            }
        }
    }

    private void paintNearPlayers(ServerLevel level, WorldState state) {
        int left = burst > 0 ? WAKE_BURST : Config.CHUNKS_PER_TICK.get();
        int radius = Config.RADIUS.get();
        for (ServerPlayer p : level.players()) {
            for (int r = 0; r <= radius; r++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                        LevelChunk chunk = level.getChunkSource().getChunkNow(p.chunkPosition().x + dx, p.chunkPosition().z + dz);
                        if (chunk == null) continue;
                        List<ChunkChanges.Change> old = state.old.remove(chunk.getPos().toLong());
                        ChunkChanges data = chunk.getData(CHANGES.get());
                        if (old != null) {
                            data.list.addAll(old);
                            data.season = -1;
                            state.setDirty();
                        }
                        if (data.season == state.season) continue;
                        Painter.paint(level, chunk, data, state.season);
                        if (--left == 0) return;
                    }
                }
            }
        }
    }
}
