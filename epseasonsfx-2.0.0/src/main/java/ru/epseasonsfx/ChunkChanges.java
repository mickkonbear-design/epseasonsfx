package ru.epseasonsfx;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;

public class ChunkChanges {
    public record Change(long pos, BlockState was, BlockState now) {
        static final Codec<Change> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("pos").forGetter(Change::pos),
                BlockState.CODEC.fieldOf("was").forGetter(Change::was),
                BlockState.CODEC.fieldOf("now").forGetter(Change::now)).apply(i, Change::new));
    }

    static final Codec<ChunkChanges> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("season").forGetter(c -> c.season),
            Change.CODEC.listOf().fieldOf("changes").forGetter(c -> c.list)).apply(i, ChunkChanges::new));

    int season = -1;
    final List<Change> list = new ArrayList<>();

    ChunkChanges() {
    }

    private ChunkChanges(int season, List<Change> changes) {
        this.season = season;
        this.list.addAll(changes);
    }
}
