package com.sablednah.crawlspace.neoforge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.sablednah.crawlspace.CrawlSpace;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import com.sablednah.crawlspace.fabric.event.EntityJoinLevelEvent;
import com.sablednah.crawlspace.fabric.event.LivingDeathEvent;
import com.sablednah.crawlspace.fabric.event.LivingDropsEvent;
import com.sablednah.crawlspace.fabric.event.LivingIncomingDamageEvent;

/**
 * What makes a dungeon monster more than a vanilla one: an elite's affixes,
 * named in its nameplate, and a boss's powers and its enrage at half health.
 * The pattern is ZombieMod's (abilities that run beside a mob's own AI, kept
 * on the mob and rebuilt when it rejoins the level), not its code: CrawlSpace
 * works without it.
 *
 * <p>Everything a mob has is in its tags, so a restart or a chunk reload loses
 * nothing: {@link #onJoin} picks it back up. The running state (cooldowns) is
 * memory only, and starts fresh.</p>
 */
public final class Powers {

    /** An elite's affix: its prefix, and what it does. */
    public enum Affix {
        VENOMOUS("Venomous", ChatFormatting.DARK_GREEN),
        FRENZIED("Frenzied", ChatFormatting.RED),
        ARMOURED("Armoured", ChatFormatting.GRAY),
        HULKING("Hulking", ChatFormatting.GOLD),
        BLINKING("Blinking", ChatFormatting.DARK_PURPLE),
        BURNING("Burning", ChatFormatting.GOLD),
        SPLITTING("Splitting", ChatFormatting.AQUA),
        VAMPIRIC("Vampiric", ChatFormatting.DARK_RED);

        final String prefix;
        final ChatFormatting colour;

        Affix(String prefix, ChatFormatting colour) {
            this.prefix = prefix;
            this.colour = colour;
        }

        String tag() {
            return AFFIX + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    static final String AFFIX = "crawlspace_affix_";
    /** How many monsters a dungeon spawner has made, in its block entity's persistent data; a restock clears it. */
    static final String SPAWNS_KEY = "crawlspace_spawns";
    /** ZombieMod's genus key in a mob's persistent data (its ZombieModApi.genusOf reads the same). */
    static final String GENUS_KEY = "zombiemod:genus";
    static final String ELITE = "crawlspace_elite";
    /** Its dungeon depth, for its loot: "crawlspace_depth_3". */
    static final String DEPTH = "crawlspace_depth_";
    /** A boss's powers: "crawlspace_power_blink", "crawlspace_power_summon". */
    static final String POWER = "crawlspace_power_";
    /** What a summoner calls up: "crawlspace_minion_minecraft:silverfish". */
    static final String MINION = "crawlspace_minion_";
    /** A boss's minions' ZombieMod genus: "crawlspace_mgenus_zombiemod:breaker". Not under MINION, which names a type. */
    static final String MINION_GENUS = "crawlspace_mgenus_";
    static final String ENRAGED = "crawlspace_enraged";
    /**
     * Left alone by mods that roll their own variant on to a mob as it spawns:
     * ZombieMod's generic opt-out tag, which it asked us to use (any mod may).
     * Bosses, their packs and summoned minions carry it; they also skip the
     * spawn event entirely, by calling {@code finalizeSpawn} directly.
     */
    public static final String NOROLL = "zombiemod.noroll";
    /** Made small or large by us: sonic booms are scaled by size. */
    static final String SCALED = "crawlspace_scaled";
    /** A numbered monster: "crawlspace_order_<group>" and "crawlspace_num_<n>"; the group is its trigger's position. */
    static final String ORDER = "crawlspace_order_";
    static final String NUM = "crawlspace_num_";
    /** A strict numbered group: one wrong kill and every one already killed rises again (Sable, 2026-10-12). */
    static final String STRICT = "crawlspace_strict";
    /** Killed out of order: no experience and no drops, or a wrong kill could be farmed (Sable, 2026-10-12). */
    static final String NOXP = "crawlspace_noxp";
    /** A strict group's fallen, by group: {type, number, x, y, z}, to raise again on a wrong kill. */
    private static final java.util.Map<Long, java.util.List<Object[]>> FALLEN = new java.util.HashMap<>();
    /** A hunted level's hunter: it stalks, room by room, toward whoever is on its level. */
    static final String HUNTER = "crawlspace_hunter";
    /** A summoned minion: it carries no loot and its summoner counts it. */
    static final String SPAWN = "crawlspace_spawn";

    private static final class State {
        final ServerLevel level;
        final UUID id;
        long nextBlink;
        long nextSummon;
        long nextStalk;
        final List<UUID> minions = new ArrayList<>();

        State(ServerLevel level, UUID id) {
            this.level = level;
            this.id = id;
        }
    }

    private static final Map<UUID, State> TRACKED = new HashMap<>();

    private Powers() {
    }

    // ---- making them ----

    /** How likely a room's monster is to be an elite at this depth, and to carry a second affix. */
    static double eliteChance(int depth) {
        return Math.min(0.3, 0.05 + 0.035 * depth);
    }

    /**
     * Makes {@code mob} an elite with one affix, or two from the fourth level
     * down: attributes now, name and tags for what runs later. A mob some other
     * mod named is left as it is, except a ZombieMod genus: its affixes go on top
     * of the genus and their prefixes on its name ("Frenzied Harvester"), asked
     * for by ZARP so a dungeon of genera still has elites.
     */
    static boolean elite(Mob mob, int depth, RandomSource random) {
        return elite(mob, depth, random, depth >= 3 && random.nextDouble() < 0.35 ? 2 : 1);
    }

    /** ...with exactly {@code count} affixes: a hunted level's hunter has two. */
    static boolean elite(Mob mob, int depth, RandomSource random, int count) {
        boolean genus = com.sablednah.crawlspace.fabric.Persist.of(mob).getString(GENUS_KEY).isPresent();
        if (mob.hasCustomName() && !genus) {
            return false;
        }
        List<Affix> pool = new ArrayList<>(List.of(Affix.values()));
        if (genus) {
            // A genus already big or fast is not made bigger or faster: a Hulking colossus fills a corridor,
            // and a Frenzied Charger outruns a horse.
            if (mob.getAttributeValue(Attributes.SCALE) >= 1.3) {
                pool.remove(Affix.HULKING);
            }
            if (mob.getAttributeValue(Attributes.MOVEMENT_SPEED) >= 0.3) {
                pool.remove(Affix.FRENZIED);
            }
        }
        List<Affix> got = new ArrayList<>();
        for (int k = 0; k < count && !pool.isEmpty(); k++) {
            got.add(pool.remove(random.nextInt(pool.size())));
        }
        StringBuilder name = new StringBuilder();
        for (Affix a : got) {
            mob.addTag(a.tag());
            name.append(a.prefix).append(' ');
            switch (a) {
                case FRENZIED -> modify(mob, Attributes.MOVEMENT_SPEED, "elite_speed", 0.35, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                case ARMOURED -> {
                    modify(mob, Attributes.ARMOR, "elite_armour", 8, AttributeModifier.Operation.ADD_VALUE);
                    modify(mob, Attributes.KNOCKBACK_RESISTANCE, "elite_knockback", 0.5, AttributeModifier.Operation.ADD_VALUE);
                }
                case HULKING -> {
                    modify(mob, Attributes.SCALE, "elite_scale", 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                    modify(mob, Attributes.MAX_HEALTH, "elite_health", 0.75, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                    modify(mob, Attributes.ATTACK_DAMAGE, "elite_damage", 2, AttributeModifier.Operation.ADD_VALUE);
                }
                case BURNING -> mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
                default -> {
                }
            }
        }
        modify(mob, Attributes.MAX_HEALTH, "elite_toughness", 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        mob.setHealth(mob.getMaxHealth());
        if (genus && mob.getCustomName() != null) {
            // Each prefix in its affix's colour, then the genus's own name as ZombieMod styled it.
            net.minecraft.network.chat.MutableComponent named = Component.empty();
            for (Affix a : got) {
                named.append(Component.literal(a.prefix + " ").withStyle(a.colour));
            }
            mob.setCustomName(named.append(mob.getCustomName().copy()));
        } else {
            name.append(mob.getType().getDescription().getString());
            mob.setCustomName(Component.literal(name.toString()).withStyle(got.size() > 1 ? ChatFormatting.LIGHT_PURPLE : got.get(0).colour));
        }
        mob.setCustomNameVisible(true);
        mob.addTag(ELITE);
        mob.addTag(DEPTH + depth);
        return true;
    }

    /** Named only by its ZombieMod genus: not an elite, a sentry or anything else of ours yet. */
    static boolean genusOnly(Mob mob) {
        return com.sablednah.crawlspace.fabric.Persist.of(mob).getString(GENUS_KEY).isPresent() && mob.getCustomName() != null
                && !mob.entityTags().contains(ELITE) && !mob.entityTags().contains(Sentries.TAG);
    }

    /** Starts tracking a mob that has something to run: a blinker, a summoner, any boss (for its enrage). */
    static void track(ServerLevel level, Mob mob) {
        if (needsTicking(mob)) {
            TRACKED.putIfAbsent(mob.getUUID(), new State(level, mob.getUUID()));
        }
    }

    private static boolean needsTicking(Mob mob) {
        for (String t : mob.entityTags()) {
            if (t.startsWith(POWER) || t.equals(Affix.BLINKING.tag()) || t.equals(Bosses.TAG) || t.equals(HUNTER)) {
                return true;
            }
        }
        return false;
    }

    public static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel() instanceof ServerLevel level && e.getEntity() instanceof Mob mob && mob.entityTags().contains(Bestiary.KIN)) {
            track(level, mob);
            Heroic.strengthen(level, mob);
        }
    }

    // ---- running them ----

    public static void tick(long gameTime) {
        if (gameTime % 5 != 0 || TRACKED.isEmpty()) {
            return;
        }
        // A copy: a summoning power spawns monsters that are tracked as they join, mid-loop (see Crumbles.tick).
        for (State s : new java.util.ArrayList<>(TRACKED.values())) {
            Entity e = s.level.getEntity(s.id);
            if (!(e instanceof Mob mob) || !mob.isAlive()) {
                TRACKED.remove(s.id);
                continue;
            }
            long now = s.level.getGameTime();
            LivingEntity target = mob.getTarget();
            java.util.Set<String> tags = mob.entityTags();
            if ((tags.contains(Affix.BLINKING.tag()) || tags.contains(POWER + "blink")) && target != null && now >= s.nextBlink
                    && mob.distanceToSqr(target) > 16) {
                blink(s.level, mob, target);
                s.nextBlink = now + 100 + mob.getRandom().nextInt(80);
            }
            if (tags.contains(POWER + "summon") && target != null && now >= s.nextSummon) {
                summon(s.level, mob, s, 2 + mob.getRandom().nextInt(2));
                s.nextSummon = now + (tags.contains(ENRAGED) ? 100 : 160);
            }
            if (tags.contains(Bosses.TAG) && !tags.contains(ENRAGED) && mob.getHealth() <= mob.getMaxHealth() / 2) {
                enrage(s.level, mob, s);
            }
            if (tags.contains(HUNTER) && now >= s.nextStalk) {
                s.nextStalk = now + 400;
                stalk(s.level, mob);
            }
            if (mob.getType() == EntityTypes.WARDEN) {
                // A warden calm for long enough digs back into the ground and is gone; ours live here.
                mob.getBrain().setMemoryWithExpiry(net.minecraft.world.entity.ai.memory.MemoryModuleType.DIG_COOLDOWN,
                        net.minecraft.util.Unit.INSTANCE, 1200L);
            }
        }
    }

    /**
     * A hunter more than 32 blocks from anyone on its level moves, out of
     * sight, into a room nearer them, and growls there, so it is heard coming
     * and from which way. Measured on the rig: left to its own pathfinding, a
     * hunter 81 blocks off through winding corridors never closed the gap.
     * Within 32, its own AI does the rest.
     */
    private static void stalk(ServerLevel level, Mob mob) {
        Site site = Dungeons.at(level, mob.blockPosition()).orElse(null);
        if (site == null) {
            return;
        }
        int li = Arrivals.levelAt(site, mob.blockPosition());
        if (li < 0) {
            return;
        }
        ServerPlayer prey = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            if (p.isCreative() || p.isSpectator() || Arrivals.levelAt(site, p.blockPosition()) != li || !site.contains(p.blockPosition())) {
                continue;
            }
            double d = p.distanceToSqr(mob);
            if (d < best) {
                best = d;
                prey = p;
            }
        }
        if (prey == null) {
            return;
        }
        mob.setTarget(prey);
        double now = Math.sqrt(best);
        if (now <= 32) {
            return;
        }
        com.sablednah.crawlspace.plan.LevelPlan lp = site.built().plan().levels().get(li);
        net.minecraft.core.BlockPos o = site.origin();
        net.minecraft.core.BlockPos to = null;
        double toD = Double.MAX_VALUE;
        for (com.sablednah.crawlspace.plan.Room r : lp.rooms) {
            if (r.role == com.sablednah.crawlspace.plan.Role.PUZZLE || r.role == com.sablednah.crawlspace.plan.Role.SECRET) {
                continue;
            }
            int y = o.getY() + com.sablednah.crawlspace.build.Blueprinter.floorY(site.built().plan(), li) + lp.height(r.centerX(), r.centerZ());
            net.minecraft.core.BlockPos c = new net.minecraft.core.BlockPos(o.getX() + r.centerX(), y, o.getZ() + r.centerZ());
            double d = Math.sqrt(prey.distanceToSqr(c.getX() + 0.5, c.getY(), c.getZ() + 0.5));
            if (d >= 14 && d <= now - 16 && d < toD
                    && level.noCollision(mob, mob.getBoundingBox().move(c.getX() + 0.5 - mob.getX(), c.getY() - mob.getY(), c.getZ() + 0.5 - mob.getZ()))) {
                toD = d;
                to = c;
            }
        }
        if (to == null) {
            return;
        }
        mob.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        level.playSound(null, to, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2.5f, 0.6f);
    }

    /** To just behind its target, in a puff of portal: the way an enderman goes. */
    private static void blink(ServerLevel level, Mob mob, LivingEntity target) {
        net.minecraft.world.phys.Vec3 back = target.getLookAngle().multiply(-1, 0, -1).normalize();
        for (int k = 0; k < 8; k++) {
            double x = target.getX() + back.x * (1.5 + k * 0.25) + (mob.getRandom().nextDouble() - 0.5);
            double z = target.getZ() + back.z * (1.5 + k * 0.25) + (mob.getRandom().nextDouble() - 0.5);
            double y = target.getY();
            if (level.noCollision(mob, mob.getBoundingBox().move(x - mob.getX(), y - mob.getY(), z - mob.getZ()))) {
                level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY() + 1, mob.getZ(), 20, 0.3, 0.6, 0.3, 0.3);
                mob.teleportTo(x, y, z);
                level.playSound(null, mob.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8f, 1.2f);
                return;
            }
        }
    }

    /** A summoner calls up its minions round it, never more than eight alive at once. */
    private static void summon(ServerLevel level, Mob mob, State s, int count) {
        s.minions.removeIf(id -> !(level.getEntity(id) instanceof LivingEntity m) || !m.isAlive());
        EntityType<?> type = minionOf(mob);
        if (type == null) {
            return;
        }
        for (int k = 0; k < count && s.minions.size() < 8; k++) {
            Entity e = Bestiary.make(level, type, minionGenus(mob), EntitySpawnReason.MOB_SUMMONED, "boss " + mob.getName().getString());
            if (!(e instanceof Mob minion)) {
                return;
            }
            double a = mob.getRandom().nextDouble() * Math.PI * 2;
            double r = mob.getBbWidth() / 2 + 1;
            minion.snapTo(mob.getX() + Math.cos(a) * r, mob.getY(), mob.getZ() + Math.sin(a) * r, mob.getRandom().nextFloat() * 360, 0);
            minion.addTag(NOROLL);
            minion.finalizeSpawn(level, level.getCurrentDifficultyAt(minion.blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
            minion.addTag(Bestiary.KIN);
            minion.addTag(SPAWN);
            if (mob.getTarget() != null) {
                minion.setTarget(mob.getTarget());
            }
            level.addFreshEntity(minion);
            s.minions.add(minion.getUUID());
            level.sendParticles(ParticleTypes.POOF, minion.getX(), minion.getY() + 0.3, minion.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
        }
        level.playSound(null, mob.blockPosition(), SoundEvents.SILVERFISH_AMBIENT, SoundSource.HOSTILE, 1.2f, 0.5f);
    }

    private static Identifier minionGenus(Mob mob) {
        for (String t : mob.entityTags()) {
            if (t.startsWith(MINION_GENUS)) {
                return Identifier.tryParse(t.substring(MINION_GENUS.length()));
            }
        }
        return null;
    }

    private static EntityType<?> minionOf(Mob mob) {
        for (String t : mob.entityTags()) {
            if (t.startsWith(MINION)) {
                return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                        .getOptional(Identifier.tryParse(t.substring(MINION.length()))).orElse(null);
            }
        }
        return null;
    }

    /** At half health a boss turns faster and harder, says so, and a summoner calls a burst at once. */
    private static void enrage(ServerLevel level, Mob mob, State s) {
        mob.addTag(ENRAGED);
        modify(mob, Attributes.MOVEMENT_SPEED, "enraged_speed", 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modify(mob, Attributes.ATTACK_DAMAGE, "enraged_damage", 2, AttributeModifier.Operation.ADD_VALUE);
        level.sendParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + mob.getBbHeight(), mob.getZ(), 8, 0.6, 0.3, 0.6, 0);
        level.playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5f, 0.8f);
        if (mob.entityTags().contains(POWER + "summon")) {
            summon(level, mob, s, 4);
        }
        Component name = mob.getDisplayName();
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(mob) < 40 * 40) {
                p.sendOverlayMessage(Component.empty().append(name).append(Component.literal(" is enraged!"))
                        .withStyle(ChatFormatting.RED));
            }
        }
    }

    // ---- what they do when they hit, are hit, and die ----

    /** Venom, fire and thirst on a hit; and a small warden's sonic boom made small with it. */
    public static void onHurt(LivingIncomingDamageEvent e) {
        if (!(e.getSource().getEntity() instanceof Mob attacker) || !(attacker.level() instanceof ServerLevel)) {
            return;
        }
        java.util.Set<String> tags = attacker.entityTags();
        if (tags.contains(SCALED) && e.getSource().is(DamageTypes.SONIC_BOOM)) {
            // Its sonic boom does the same whatever its size: a Wardling would hit as hard as a warden.
            double scale = attacker.getAttributeValue(Attributes.SCALE);
            e.setAmount((float) (e.getAmount() * Math.min(1, scale * scale)));
        }
        if (e.getSource().getDirectEntity() != attacker) {
            return; // the rest are melee: not an arrow, not a boom from across the room
        }
        LivingEntity victim = e.getEntity();
        if (tags.contains(Affix.VENOMOUS.tag())) {
            victim.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0), attacker);
        }
        if (tags.contains(Affix.BURNING.tag())) {
            victim.igniteForSeconds(4);
        }
        if (tags.contains(Affix.VAMPIRIC.tag())) {
            attacker.heal(e.getAmount() * 0.5f);
            ((ServerLevel) attacker.level()).sendParticles(ParticleTypes.DAMAGE_INDICATOR, attacker.getX(), attacker.getY() + 1,
                    attacker.getZ(), 4, 0.3, 0.3, 0.3, 0);
        }
    }

    /** A splitting elite bursts into two or three smaller copies of itself; elites and bosses give extra experience. */
    public static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        java.util.Set<String> tags = mob.entityTags();
        ordered(level, mob, e.getSource());
        Mimics.died(level, mob);
        Altars.died(level, mob);
        Forbidden.died(level, mob);
        Decoys.died(level, mob);
        Cubes.died(level, mob);
        Tokens.died(level, mob);
        Seals.died(level, mob);
        ObjectiveRooms.died(level, mob);
        Heroic.died(level, mob);
        if (tags.contains(Affix.SPLITTING.tag())) {
            int n = 2 + mob.getRandom().nextInt(2);
            for (int k = 0; k < n; k++) {
                Entity c = mob.getType().create(level, EntitySpawnReason.MOB_SUMMONED);
                if (!(c instanceof Mob copy)) {
                    break;
                }
                copy.snapTo(mob.getX() + (mob.getRandom().nextDouble() - 0.5), mob.getY(), mob.getZ() + (mob.getRandom().nextDouble() - 0.5),
                        mob.getRandom().nextFloat() * 360, 0);
                copy.addTag(NOROLL);
                copy.finalizeSpawn(level, level.getCurrentDifficultyAt(copy.blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
                modify(copy, Attributes.SCALE, "split_scale", -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                modify(copy, Attributes.MAX_HEALTH, "split_health", -0.6, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                copy.setHealth(copy.getMaxHealth());
                copy.addTag(Bestiary.KIN);
                copy.addTag(SPAWN);
                if (mob.getTarget() != null) {
                    copy.setTarget(mob.getTarget());
                }
                level.addFreshEntity(copy);
            }
            level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.5, mob.getZ(), 12, 0.4, 0.4, 0.4, 0.05);
        }
        int xp = tags.contains(Bosses.TAG) ? 60 : tags.contains(ELITE) ? 12 : 0;
        if (xp > 0) {
            net.minecraft.world.entity.ExperienceOrb.award(level, mob.position(), xp);
        }
    }

    /** An elite drops something from the loot of its depth, as a boss does from its hoard. */
    public static void onDrops(LivingDropsEvent e) {
        if (e.getEntity().entityTags().contains(NOXP)) {
            e.setCanceled(true);
            return;
        }
        if (!(e.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level) || !mob.entityTags().contains(ELITE)) {
            return;
        }
        int depth = 0;
        for (String t : mob.entityTags()) {
            if (t.startsWith(DEPTH)) {
                try {
                    depth = Integer.parseInt(t.substring(DEPTH.length()));
                } catch (NumberFormatException ignored) {
                    // not ours
                }
            }
        }
        int tier = Math.min(5, 1 + depth / 2);
        var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(CrawlSpace.MODID, "chests/tier" + tier)));
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, mob.position())
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        List<net.minecraft.world.item.ItemStack> items = new ArrayList<>(table.getRandomItems(params));
        java.util.Collections.shuffle(items, new java.util.Random(mob.getRandom().nextLong()));
        BlockPos at = mob.blockPosition();
        for (int k = 0; k < Math.min(2, items.size()); k++) {
            e.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(level, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, items.get(k)));
        }
    }

    /**
     * A dungeon's own monsters never change blocks: a silverfish merges into
     * stone and leaves infested stone in its place, which is how a five-times
     * Brood Queen would vanish into a wall, and every merge would swap a
     * protected wall block for one protection does not know. Creepers still
     * explode; that is the explosion filter's to handle.
     */
    public static void onGrief(com.sablednah.crawlspace.fabric.event.EntityMobGriefingEvent e) {
        if (e.getEntity().entityTags().contains(Bestiary.KIN) && !(e.getEntity() instanceof net.minecraft.world.entity.monster.Creeper)) {
            e.setCanGrief(false);
        }
    }

    /**
     * A dungeon's spawners ignore light (Sable, 2026-10-12): lighting a spawner
     * room should not switch it off, since it burns out anyway. A spawner asks
     * twice: the monster type's placement rule, then the monster's own spawn rule,
     * and both refuse a monster in light. Each is answered for a spawner spawning
     * inside a dungeon. Room to stand is still required; nothing else is changed.
     * A position inside a dungeon is enough to know it is one of ours: the event
     * does not say which spawner asked.
     */
    public static void onSpawnPlacement(com.sablednah.crawlspace.fabric.event.MobSpawnEvent.SpawnPlacementCheck e) {
        if (e.getSpawnType() == net.minecraft.world.entity.EntitySpawnReason.SPAWNER && CrawlConfig.spawnersIgnoreLight()
                && Dungeons.at(e.getLevel().getLevel(), e.getPos()).isPresent()) {
            e.setResult(com.sablednah.crawlspace.fabric.event.MobSpawnEvent.SpawnPlacementCheck.Result.SUCCEED);
        }
    }

    public static void onSpawnPosition(com.sablednah.crawlspace.fabric.event.MobSpawnEvent.PositionCheck e) {
        if (e.getSpawnType() == net.minecraft.world.entity.EntitySpawnReason.SPAWNER && e.getSpawner() != null
                && CrawlConfig.spawnersIgnoreLight()
                && Dungeons.at(e.getLevel().getLevel(), e.getEntity().blockPosition()).isPresent()) {
            e.setResult(e.getEntity().checkSpawnObstruction(e.getLevel())
                    ? com.sablednah.crawlspace.fabric.event.MobSpawnEvent.PositionCheck.Result.SUCCEED
                    : com.sablednah.crawlspace.fabric.event.MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    /**
     * A dungeon's spawner counts what it makes, on its block entity, and burns
     * out at {@code play.spawnerUses}: a spawner left running is a farm, and a
     * farmed dungeon is abandoned (the most common complaint about Roguelike
     * Dungeons). What it makes are the dungeon's own, so they leave each other
     * alone like the rest.
     */
    public static void onSpawnerSpawn(com.sablednah.crawlspace.fabric.event.FinalizeSpawnEvent e) {
        if (e.getSpawner() == null || e.getSpawner().left().isEmpty()
                || !(e.getSpawner().left().get() instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner)
                || !(spawner.getLevel() instanceof ServerLevel level)) {
            return;
        }
        net.minecraft.core.BlockPos pos = spawner.getBlockPos();
        if (Dungeons.at(level, pos).isEmpty()) {
            return;
        }
        e.getEntity().addTag(Bestiary.KIN);
        int cap = CrawlConfig.spawnerUses();
        if (cap <= 0) {
            return;
        }
        net.minecraft.nbt.CompoundTag data = com.sablednah.crawlspace.fabric.Persist.of(spawner);
        int made = data.getIntOr(SPAWNS_KEY, 0) + 1;
        data.putInt(SPAWNS_KEY, made);
        spawner.setChanged();
        if (made >= cap) {
            Crumbles.later(level, 1, () -> {
                if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.SPAWNER)) {
                    level.setBlock(pos, net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 3);
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.02);
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.2f, 0.6f);
                    for (ServerPlayer p : level.players()) {
                        if (p.blockPosition().closerThan(pos, 16)) {
                            p.sendOverlayMessage(Component.literal("The spawner sputters and burns out.").withStyle(ChatFormatting.GOLD));
                        }
                    }
                }
            });
        }
    }

    static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    /** Numbers a monster of an ordered group: its numeral in its name, its group and number in its tags. */
    static void number(Mob mob, net.minecraft.core.BlockPos group, int n, int of, boolean strict) {
        if (strict) {
            mob.addTag(STRICT);
        }
        mob.addTag(ORDER + group.asLong());
        mob.addTag(NUM + n);
        mob.setCustomName(Component.literal(roman(n) + ": " + mob.getType().getDescription().getString()).withStyle(ChatFormatting.GOLD));
        mob.setCustomNameVisible(true);
    }

    private static long tagged(Mob mob, String prefix) {
        for (String t : mob.entityTags()) {
            if (t.startsWith(prefix)) {
                try {
                    return Long.parseLong(t.substring(prefix.length()));
                } catch (NumberFormatException ignored) {
                    // not ours
                }
            }
        }
        return Long.MIN_VALUE;
    }

    /**
     * A numbered monster dies: in order (the lowest number left), and the group
     * moves on, its last opening a chest at the room's middle with a blessing;
     * out of order, and it rises again where it fell, saying so.
     */
    private static void ordered(ServerLevel level, Mob mob, net.minecraft.world.damagesource.DamageSource source) {
        long group = tagged(mob, ORDER);
        long n = tagged(mob, NUM);
        if (group == Long.MIN_VALUE || n == Long.MIN_VALUE) {
            return;
        }
        long lowest = Long.MAX_VALUE;
        int left = 0;
        for (Mob m : level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(48), m -> m != mob && m.isAlive()
                && m.entityTags().contains(ORDER + group))) {
            lowest = Math.min(lowest, tagged(m, NUM));
            left++;
        }
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer p ? p : null;
        boolean strict = mob.entityTags().contains(STRICT);
        if (left > 0 && n > lowest) {
            mob.addTag(NOXP);
            rise(level, mob.getType(), group, (int) n, mob.getX(), mob.getY(), mob.getZ(), strict, false, killer);
            java.util.List<Object[]> fallen = FALLEN.remove(group);
            if (strict && fallen != null) {
                for (Object[] f : fallen) {
                    // Paid for once already: raised again, they give nothing a second time.
                    rise(level, (EntityType<?>) f[0], group, (Integer) f[1], (Double) f[2], (Double) f[3], (Double) f[4], true, true, killer);
                }
            }
            if (killer != null) {
                Triggers.tell(killer, strict && fallen != null
                        ? "Out of order! They all rise again. Start from I."
                        : "Out of order! " + roman((int) n) + " rises again. Kill " + roman((int) lowest) + " first.");
            }
            return;
        }
        if (strict && left > 0) {
            FALLEN.computeIfAbsent(group, g -> new java.util.ArrayList<>()).add(new Object[] {mob.getType(), (int) n, mob.getX(), mob.getY(), mob.getZ()});
        } else {
            FALLEN.remove(group);
        }
        if (left == 0) {
            net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.of(group).below();
            CrawlState state = CrawlState.of(level);
            if (state.hasFired(at.above(300))) {
                return;
            }
            state.fire(at.above(300));
            if (!level.getBlockState(at).isAir()) {
                at = at.above();
            }
            level.setBlock(at, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
            CrawlSpace.LOGGER.info("CrawlSpace: a numbered group cleared in order; its chest is at {}", at);
            int depth = (int) Math.max(0, tagged(mob, DEPTH));
            net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), at,
                    net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                            Identifier.fromNamespaceAndPath(CrawlSpace.MODID, "chests/tier" + Math.min(5, 2 + depth / 2))));
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 30, 0.4, 0.6, 0.4, 0.2);
            level.playSound(null, at, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1f, 1f);
            if (killer != null) {
                Triggers.tell(killer, "All in order! A chest appears in the middle of the room.");
                bless(level, killer, at);
            }
        }
    }

    /** A numbered monster rising again where it fell, its number on its brow. */
    private static void rise(ServerLevel level, EntityType<?> type, long group, int n, double x, double y, double z, boolean strict,
            boolean paid, ServerPlayer killer) {
        Entity e = type.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (!(e instanceof Mob again)) {
            return;
        }
        again.snapTo(x, y, z, 0, 0);
        again.addTag(NOROLL);
        again.finalizeSpawn(level, level.getCurrentDifficultyAt(again.blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
        number(again, net.minecraft.core.BlockPos.of(group), n, 0, strict);
        again.addTag(Bestiary.KIN);
        if (paid) {
            again.addTag(NOXP);
        }
        again.setPersistenceRequired();
        level.addFreshEntity(again);
        if (killer != null) {
            again.setTarget(killer);
        }
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y + 1, z, 20, 0.3, 0.6, 0.3, 0.02);
    }

    /** The blessings a solved puzzle can give: one, for six minutes. */
    private static final List<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> BLESSINGS = List.of(
            MobEffects.STRENGTH, MobEffects.REGENERATION, MobEffects.HASTE, MobEffects.SPEED, MobEffects.RESISTANCE, MobEffects.JUMP_BOOST);
    private static final java.util.Set<String> BLESSED = new java.util.HashSet<>();

    /**
     * Opening a puzzle room's hoard blesses whoever solved it (Hypixel's
     * Catacombs): a buff for six minutes, named as it is given, once per
     * player per room. The puzzle pays at once, not only in what the chest holds.
     */
    static void bless(ServerLevel level, ServerPlayer player, net.minecraft.core.BlockPos chest) {
        if (!BLESSED.add(player.getUUID() + "@" + chest.asLong())) {
            return;
        }
        net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect = BLESSINGS.get(level.getRandom().nextInt(BLESSINGS.size()));
        // A replay tablet's blessing boon doubles it.
        boolean twice = Heroic.has(level, player.blockPosition(), Tablets.Boon.BLESSED);
        player.addEffect(new MobEffectInstance(effect, (twice ? 12 : 6) * 60 * 20, 0));
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1, player.getZ(), 16, 0.5, 0.6, 0.5, 0);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        player.sendOverlayMessage(Component.literal("The maze rewards you: ")
                .append(Component.translatable(effect.value().getDescriptionId())).append(Component.literal(twice ? " for twelve minutes." : " for six minutes."))
                .withStyle(ChatFormatting.AQUA));
    }

    public static void clear() {
        TRACKED.clear();
        FALLEN.clear();
    }

    static void modify(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, String id, double amount,
            AttributeModifier.Operation op) {
        AttributeInstance inst = mob.getAttribute(attr);
        Identifier key = Identifier.fromNamespaceAndPath(CrawlSpace.MODID, id);
        if (inst != null && amount != 0 && !inst.hasModifier(key)) {
            inst.addPermanentModifier(new AttributeModifier(key, amount, op));
        }
    }
}
