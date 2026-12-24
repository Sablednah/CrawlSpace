package com.sablednah.crawlspace.neoforge;

import java.util.HashSet;
import java.util.Set;

import com.sablednah.crawlspace.plan.Role;
import com.sablednah.crawlspace.plan.Room;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Enemy;

/**
 * Shrines (Diablo's; Pixel Dungeon's wells): a shrine room's altar, used,
 * gives that shrine's gift once to each player, and says what it is: "Shrine
 * of Sight". Which shrine it is comes from the dungeon's dice, so the same
 * room is always the same shrine. One in eight is cursed.
 */
public final class Shrines {

    private enum Kind {
        SIGHT("Shrine of Sight", "every monster near you glows, even through walls", 3),
        VIGOUR("Shrine of Vigour", "your wounds close", 3),
        SWIFTNESS("Shrine of Swiftness", "your feet and hands are quick", 3),
        WARDING("Shrine of Warding", "a ward settles on you", 3),
        FORTUNE("Shrine of Fortune", "luck is with you, and something falls at your feet", 2),
        CURSED("A cursed shrine", "the dead answer", 2);

        final String name;
        final String gift;
        final int weight;

        Kind(String name, String gift, int weight) {
            this.name = name;
            this.gift = gift;
            this.weight = weight;
        }
    }

    private static final Set<String> USED = new HashSet<>();

    private Shrines() {
    }

    /** Using a block: if it is a shrine room's altar, its gift. Returns whether it was one. */
    static boolean use(ServerLevel level, ServerPlayer player, Site site, BlockPos pos) {
        BlockPos o = site.origin();
        int code = site.built().blueprint().get(pos.getX() - o.getX(), pos.getY() - o.getY(), pos.getZ() - o.getZ());
        if (code == 0 || com.sablednah.crawlspace.build.Blueprint.part(code) != com.sablednah.crawlspace.build.Part.ALTAR) {
            return false;
        }
        int li = Arrivals.levelAt(site, pos);
        if (li < 0) {
            return false;
        }
        com.sablednah.crawlspace.plan.LevelPlan lp = site.built().plan().levels().get(li);
        Room r = lp.room(lp.region(pos.getX() - o.getX(), pos.getZ() - o.getZ()));
        if (r == null || r.role != Role.SHRINE) {
            return false;
        }
        Kind kind = kindOf(site, li, r);
        if (!USED.add(player.getUUID() + "@" + pos.asLong())) {
            Triggers.tell(player, kind.name + " is quiet. It has given you what it had.");
            return true;
        }
        switch (kind) {
            case SIGHT -> {
                for (net.minecraft.world.entity.Mob m : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                        player.getBoundingBox().inflate(40), m -> m instanceof Enemy)) {
                    m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 90 * 20, 0));
                }
            }
            case VIGOUR -> {
                player.heal(player.getMaxHealth());
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120 * 20, 1));
            }
            case SWIFTNESS -> {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 180 * 20, 1));
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 180 * 20, 0));
            }
            case WARDING -> {
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 180 * 20, 0));
                player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 180 * 20, 0));
            }
            case FORTUNE -> {
                player.addEffect(new MobEffectInstance(MobEffects.LUCK, 300 * 20, 0));
                Bestiary.glint(level, player, li);
            }
            case CURSED -> {
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 10 * 20, 0));
                Bestiary.ambush(level, site, li, player);
            }
        }
        boolean bad = kind == Kind.CURSED;
        level.sendParticles(bad ? ParticleTypes.SOUL : ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                30, 0.4, 0.6, 0.4, 0.2);
        level.playSound(null, pos, bad ? SoundEvents.SOUL_ESCAPE.value() : SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1f, bad ? 0.6f : 1.4f);
        player.displayClientMessage(Component.literal(kind.name + ": " + kind.gift + ".")
                .withStyle(bad ? ChatFormatting.DARK_RED : ChatFormatting.AQUA), true);
        return true;
    }

    /**
     * From Triggers' tick, once a second: every shrine altar within twelve of a
     * player who has not used it draws enchanting glyphs into it, the way a
     * table draws them from its books, so it reads as something to use (Sable,
     * 2026-10-12). Used, it goes quiet, which also marks the ones still to try.
     * A cursed shrine shimmers like the rest: telling them apart is the omen's job.
     */
    static void shimmer(ServerLevel level, ServerPlayer player, Site site) {
        BlockPos o = site.origin();
        BlockPos feet = player.blockPosition();
        com.sablednah.crawlspace.build.Blueprint bp = site.built().blueprint();
        net.minecraft.util.RandomSource rng = level.getRandom();
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                for (int dy = -3; dy <= 2; dy++) {
                    BlockPos p = feet.offset(dx, dy, dz);
                    int code = bp.get(p.getX() - o.getX(), p.getY() - o.getY(), p.getZ() - o.getZ());
                    if (code == 0 || com.sablednah.crawlspace.build.Blueprint.part(code) != com.sablednah.crawlspace.build.Part.ALTAR
                            || USED.contains(player.getUUID() + "@" + p.asLong())) {
                        continue;
                    }
                    int li = com.sablednah.crawlspace.build.Blueprint.level(code);
                    com.sablednah.crawlspace.plan.LevelPlan lp = site.built().plan().levels().get(li);
                    Room r = lp.room(lp.region(p.getX() - o.getX(), p.getZ() - o.getZ()));
                    if (r == null || r.role != Role.SHRINE) {
                        continue;
                    }
                    // With a count of 0 the "spread" is the glyph's start, relative to where it ends: each one
                    // flies in from up to two blocks out and above, and lands on the altar's top.
                    for (int n = 0; n < 10; n++) {
                        level.sendParticles(ParticleTypes.ENCHANT, p.getX() + 0.5, p.getY() + 1.1, p.getZ() + 0.5, 0,
                                rng.nextGaussian() * 1.2, 0.6 + rng.nextDouble() * 1.4, rng.nextGaussian() * 1.2, 1.0);
                    }
                    level.sendParticles(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 1.3, p.getZ() + 0.5, 1, 0.2, 0.1, 0.2, 0.01);
                }
            }
        }
    }

    /** Per player: shrines and tells they have been asked about this session. */
    private static final java.util.Map<java.util.UUID, java.util.Set<Long>> ASKED = new java.util.HashMap<>();

    private static final String[] OMENS = {
            "It would show you every monster near you, even through walls.",
            "It would close your wounds.",
            "It would quicken your feet and hands.",
            "It would set a ward on you.",
            "It would bring you luck.",
            "It is cursed. Leave it be."};

    /**
     * From Triggers' tick, with a perception registered (LegendQuest's WIS): a
     * shrine's omen read as you come within five of its altar, and a trap's
     * tell as you come within four. Once each, per player, per session.
     */
    static void notice(ServerLevel level, ServerPlayer player, Site site) {
        var perception = com.sablednah.crawlspace.api.CrawlSpaceApi.perception().orElse(null);
        if (perception == null) {
            return;
        }
        BlockPos o = site.origin();
        BlockPos feet = player.blockPosition();
        java.util.Set<Long> asked = ASKED.computeIfAbsent(player.getUUID(), k -> new java.util.HashSet<>());
        com.sablednah.crawlspace.build.Blueprint bp = site.built().blueprint();
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos p = feet.offset(dx, dy, dz);
                    int code = bp.get(p.getX() - o.getX(), p.getY() - o.getY(), p.getZ() - o.getZ());
                    if (code == 0) {
                        continue;
                    }
                    com.sablednah.crawlspace.build.Part part = com.sablednah.crawlspace.build.Blueprint.part(code);
                    int li = com.sablednah.crawlspace.build.Blueprint.level(code);
                    if (part == com.sablednah.crawlspace.build.Part.ALTAR && asked.add(p.asLong())) {
                        com.sablednah.crawlspace.plan.LevelPlan lp = site.built().plan().levels().get(li);
                        Room r = lp.room(lp.region(p.getX() - o.getX(), p.getZ() - o.getZ()));
                        if (r != null && r.role == Role.SHRINE && perception.readsOmen(player, li)) {
                            Kind k = kindOf(site, li, r);
                            Triggers.tell(player, "An omen: this is " + (k == Kind.CURSED ? "a cursed shrine" : "the " + k.name) + ". "
                                    + OMENS[k.ordinal()]);
                        }
                    } else if (part.name().startsWith("TELL_") && Math.abs(dx) <= 4 && Math.abs(dz) <= 4 && asked.add(p.asLong())
                            && perception.readsTell(player, li)) {
                        Triggers.tell(player, switch (part) {
                            case TELL_PEBBLE -> "Pebbles, fresh from the ceiling: a rockfall trap close by.";
                            case TELL_FROST -> "Frost on warm stone: a frost trap close by.";
                            case TELL_SCORCH -> "A scorch mark: a fire trap close by.";
                            case TELL_SCULK -> "Sculk, creeping where nothing lives: something is summoned here.";
                            default -> "Everything near here is dead: a gas trap close by.";
                        });
                    }
                }
            }
        }
    }

    private static Kind kindOf(Site site, int li, Room r) {
        if (com.sablednah.crawlspace.plan.Showcase.on(site.seed())) {
            return Kind.values()[(li + r.id) % Kind.values().length];
        }
        com.sablednah.crawlspace.plan.Dice dice = com.sablednah.crawlspace.plan.Dice.of(site.seed(), li, r.id, 0x5A1L);
        int total = 0;
        for (Kind k : Kind.values()) {
            total += k.weight;
        }
        int roll = dice.nextInt(total);
        for (Kind k : Kind.values()) {
            roll -= k.weight;
            if (roll < 0) {
                return k;
            }
        }
        return Kind.SIGHT;
    }

    public static void clear() {
        ASKED.clear();
        USED.clear();
    }
}
