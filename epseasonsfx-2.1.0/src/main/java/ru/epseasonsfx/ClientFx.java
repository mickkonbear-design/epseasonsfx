package ru.epseasonsfx;

import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "epseasonsfx", dist = Dist.CLIENT)
public class ClientFx {
    private static final int[] AUTUMN = {0xF2C14F, 0xE8761A, 0xC0322C, 0xA8641E};
    // по под-сезонам: весна, лето (0 = цвет биома), осень, зима
    private static final int[] GRASS = {0x8E9A55, 0x7FB84A, 0, 0, 0, 0, 0xA3A847, 0xB59A45, 0xA07E45, 0x948a66, 0x8C8A78, 0x8E8766};
    private int shown = -1;

    public ClientFx(IEventBus modBus) {
        modBus.addListener(EventPriority.LOWEST, this::colors);
        modBus.addListener(this::models);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Ambience.tick(sub() < 0 ? -1 : sub() / 3);
            if (shown != SeasonSync.client && Minecraft.getInstance().level != null) {
                shown = SeasonSync.client;
                Minecraft.getInstance().levelRenderer.allChanged();
            }
        });
    }

    private static int sub() {
        return SeasonSync.client - 100; // < 0: сезоны не действуют
    }

    private void colors(RegisterColorHandlersEvent.Block event) {
        event.register((state, view, pos, tint) -> {
            if (view == null || pos == null) return FoliageColor.getDefaultColor();
            int s = sub();
            if (s >= 6 && s < 9) {
                int i = Math.floorMod(Math.floorDiv(pos.getX(), 6) * 31 + Math.floorDiv(pos.getZ(), 6) * 17, 4);
                // ранняя осень: часть крон ещё зелёная
                if (s > 6 || i % 2 == 0) return AUTUMN[i];
            }
            return state.is(Blocks.BIRCH_LEAVES) ? FoliageColor.getBirchColor()
                    : BiomeColors.getAverageFoliageColor(view, pos);
        }, Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.JUNGLE_LEAVES,
                Blocks.ACACIA_LEAVES, Blocks.MANGROVE_LEAVES);

        event.register((state, view, pos, tint) -> {
            if (view == null || pos == null) return GrassColor.getDefaultColor();
            int s = sub();
            if (s >= 0 && GRASS[s] != 0) return GRASS[s];
            boolean upper = state.hasProperty(DoublePlantBlock.HALF) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
            return BiomeColors.getAverageGrassColor(view, upper ? pos.below() : pos);
        }, Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN, Blocks.LARGE_FERN);
    }

    private static final Set<String> EVERGREEN = Set.of("spruce", "pine", "fir", "jungle", "azalea", "palm", "cedar", "redwood", "cypress");

    /** Все листопадные листья, включая модовые. */
    private static boolean deciduous(Block block) {
        if (!(block instanceof LeavesBlock)) return false;
        for (String part : BuiltInRegistries.BLOCK.getKey(block).getPath().split("_")) {
            if (EVERGREEN.contains(part)) return false;
        }
        return true;
    }

    private void models(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((key, model) ->
                !key.variant().equals("inventory") && deciduous(BuiltInRegistries.BLOCK.get(key.id()))
                        ? new Leaves(model) : model);
    }

    private static final class Leaves extends BakedModelWrapper<BakedModel> {
        private static final ModelProperty<Boolean> IN_TREE = new ModelProperty<>();

        Leaves(BakedModel model) {
            super(model);
        }

        /** «Вечные» листья считаем деревом, если рядом есть бревно: живые изгороди остаются. */
        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            ModelData base = super.getModelData(level, pos, state, data);
            if (sub() < 9 || !state.getValue(LeavesBlock.PERSISTENT)) return base;
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -5, -3), pos.offset(3, 2, 3))) {
                if (level.getBlockState(p).is(BlockTags.LOGS)) return base.derive().with(IN_TREE, true).build();
            }
            return base;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
            if (sub() >= 9 && state != null && (!state.getValue(LeavesBlock.PERSISTENT) || data.has(IN_TREE))) return List.of();
            return super.getQuads(state, side, random, data, type);
        }
    }
}
