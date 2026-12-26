package ru.epseasonsfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Клиент: пар изо рта, падающие листья, сезонные звуки. */
final class Ambience {
    private static int ticks;

    static void tick(int season) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (season < 0 || level == null || p == null || mc.isPaused()) return;
        ticks++;
        RandomSource r = level.random;

        if (season == 3 && ticks % 70 < 6 && !p.isUnderWater() && !p.isSpectator()) {
            Vec3 look = p.getLookAngle();
            Vec3 m = p.getEyePosition().add(look.scale(0.45)).add(0, -0.15, 0);
            level.addParticle(ParticleTypes.WHITE_SMOKE, m.x, m.y, m.z, look.x * 0.02, 0.005, look.z * 0.02);
        }

        if (season == 2) {
            for (int i = 0; i < 80; i++) {
                BlockPos pos = p.blockPosition().offset(r.nextInt(33) - 16, r.nextInt(17) - 4, r.nextInt(33) - 16);
                var state = level.getBlockState(pos);
                if (state.is(BlockTags.LEAVES) && level.getBlockState(pos.below()).isAir() && r.nextInt(4) == 0) {
                    level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, state),
                            pos.getX() + r.nextDouble(), pos.getY() - 0.05, pos.getZ() + r.nextDouble(), 0, 0, 0);
                }
            }
        }

        if (ticks % 200 != 0 || !level.canSeeSky(p.blockPosition())) return;
        long time = level.getDayTime() % 24000;
        if (season == 0 && time < 12000) play(level, p, SoundEvents.PARROT_AMBIENT, 0.25F, 1.5F + r.nextFloat() * 0.4F);
        if (season == 1 && time > 12500) play(level, p, SoundEvents.FROG_AMBIENT, 0.3F, 0.9F + r.nextFloat() * 0.3F);
        if (season == 3) play(level, p, SoundEvents.ELYTRA_FLYING, 0.12F, 0.7F);
    }

    private static void play(ClientLevel level, LocalPlayer p, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(p.getX() + level.random.nextInt(17) - 8, p.getY() + 3,
                p.getZ() + level.random.nextInt(17) - 8, sound, SoundSource.AMBIENT, volume, pitch, false);
    }
}
