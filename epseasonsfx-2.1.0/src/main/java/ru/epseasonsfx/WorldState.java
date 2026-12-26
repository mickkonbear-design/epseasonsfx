package ru.epseasonsfx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;

public class WorldState extends SavedData {
    int season = -1;
    final Map<Long, List<ChunkChanges.Change>> old = new HashMap<>();

    static WorldState get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(WorldState::new, WorldState::load), "epseasonsfx");
    }

    private static WorldState load(CompoundTag tag, HolderLookup.Provider reg) {
        WorldState s = new WorldState();
        s.season = tag.contains("season") ? tag.getInt("season") : -1;
        HolderGetter<Block> blocks = reg.lookupOrThrow(Registries.BLOCK);
        ListTag list = tag.getList("changes", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            ChunkChanges.Change c = new ChunkChanges.Change(e.getLong("pos"),
                    NbtUtils.readBlockState(blocks, e.getCompound("was")),
                    NbtUtils.readBlockState(blocks, e.getCompound("now")));
            long key = new ChunkPos(BlockPos.of(c.pos())).toLong();
            s.old.computeIfAbsent(key, k -> new ArrayList<>()).add(c);
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        tag.putInt("season", season);
        ListTag list = new ListTag();
        for (List<ChunkChanges.Change> changes : old.values()) {
            for (ChunkChanges.Change c : changes) {
                CompoundTag e = new CompoundTag();
                e.putLong("pos", c.pos());
                e.put("was", NbtUtils.writeBlockState(c.was()));
                e.put("now", NbtUtils.writeBlockState(c.now()));
                list.add(e);
            }
        }
        tag.put("changes", list);
        return tag;
    }
}
