package ru.epseasonsfx;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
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
    private static final int RADIUS = 10;
    private static final int CHUNKS_PER_TICK = 4;
    private int ticks;

    public SeasonsFx(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("2")
                .playToClient(SeasonSync.TYPE, SeasonSync.CODEC, (p, ctx) -> SeasonSync.client = p.season()));
        NeoForge.EVENT_BUS.addListener(this::tick);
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
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (!handled(level) || level.players().isEmpty()) continue;
            WorldState state = WorldState.get(level);
            // сезон проверяется раз в 5 секунд, без обязательного сна
            if (state.season < 100 || ticks % 100 == 0) {
                int now = 100 + SeasonHelper.getSeasonState(level).getSubSeason().ordinal();
                if (now != state.season) {
                    state.season = now;
                    state.setDirty();
                    level.players().forEach(SeasonsFx::sync);
                }
            }
            if ((state.season - 100) / 3 == 3 && ticks % 200 == 0) {
                event.getServer().overworld().setWeatherParameters(0, 6000, true, false);
            }
            paintNearPlayers(level, state);
        }
    }

    private void paintNearPlayers(ServerLevel level, WorldState state) {
        int left = CHUNKS_PER_TICK;
        for (ServerPlayer p : level.players()) {
            for (int r = 0; r <= RADIUS; r++) {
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
