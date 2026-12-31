package com.sablednah.crawlspace.neoforge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;
import com.sablednah.crawlspace.CrawlSpace;
import com.sablednah.crawlspace.build.Blueprint;
import com.sablednah.crawlspace.build.Part;
import com.sablednah.crawlspace.build.Trigger;
import com.sablednah.crawlspace.fabric.Persist;
import com.sablednah.crawlspace.fabric.event.ChunkEvent;
import com.sablednah.crawlspace.fabric.event.EntityJoinLevelEvent;
import com.sablednah.crawlspace.fabric.event.PlayerEvent;

import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * FABRIC LINE ONLY. A headless test of every hook the Fabric build has to make for itself.
 * {@code ./gradlew runSelfTest} runs it on a production server with the jar that ships: a mixin that misses, or hits
 * a name that exists only in development, shows there and not in the unit tests.
 *
 * <p><b>Never part of that jar.</b> It stops the server when it is done, and nothing we ship may be able to. It is a
 * mod of its own, {@code crawlspace_selftest}, which only that task loads. Same package, so it still sees CrawlSpace's
 * package-private parts: Fabric loads every mod with one class loader.</p>
 *
 * <p>Nothing here calls a handler or posts an event. Each check does what a player, a mob or a block would do,
 * through vanilla, and looks at the world afterwards; and each refusal has a partner showing that the same act goes
 * through where CrawlSpace has no say, so that a hook that refused everything would fail too.</p>
 */
public final class SelfTest {

    private record Step(String name, int timeout, BooleanSupplier done) {
    }

    private final Deque<Step> steps = new ArrayDeque<>();
    private final List<String> failures = new ArrayList<>();
    private final AtomicInteger newChunks = new AtomicInteger();
    private final AtomicInteger joins = new AtomicInteger();
    private final AtomicInteger logouts = new AtomicInteger();
    private int checks;
    private int waited;
    private MinecraftServer server;
    private ServerLevel level;
    private ServerPlayer player;
    private Connection connection;
    private boolean ticking = true;
    private Site site;
    private Blueprint bp;
    private BlockPos o;
    /** A stone platform in the sky, outside any dungeon. */
    private BlockPos lab;

    private SelfTest() {
    }

    /** The mod's entry point (src/selftest/resources/fabric.mod.json). */
    public static void register() {
        SelfTest t = new SelfTest();
        ChunkEvent.Load.BUS.addListener(e -> t.newChunks.incrementAndGet());
        EntityJoinLevelEvent.BUS.addListener(e -> t.joins.incrementAndGet());
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(e -> t.logouts.incrementAndGet());
        ServerLifecycleEvents.SERVER_STARTED.register(t::plan);
        ServerTickEvents.END_SERVER_TICK.register(s -> t.tick());
    }

    // ---- running ----

    private void tick() {
        if (player != null && ticking) {
            player.setHealth(player.getMaxHealth());
            player.setOnGround(true);
            player.doTick();
        }
        Step s = steps.peek();
        if (s == null) {
            return;
        }
        boolean over = true;
        try {
            over = s.done().getAsBoolean();
            if (!over && ++waited > s.timeout()) {
                check(s.name() + ": not within " + s.timeout() + " ticks", false);
                over = true;
            }
        } catch (Throwable e) {
            CrawlSpace.LOGGER.error("self-test: {}", s.name(), e);
            check(s.name() + ": " + e, false);
            over = true;
        }
        if (over) {
            steps.poll();
            waited = 0;
            if (steps.isEmpty()) {
                finish();
            }
        }
    }

    private void finish() {
        if (failures.isEmpty()) {
            CrawlSpace.LOGGER.info("=== CrawlSpace self-test PASSED ({} checks) ===", checks);
        } else {
            CrawlSpace.LOGGER.error("=== CrawlSpace self-test FAILED: {} of {} checks ===", failures.size(), checks);
            failures.forEach(f -> CrawlSpace.LOGGER.error("  FAIL {}", f));
        }
        server.halt(false);
    }

    private void check(String what, boolean ok) {
        checks++;
        CrawlSpace.LOGGER.info("self-test {} {}", ok ? "PASS" : "FAIL", what);
        if (!ok) {
            failures.add(what);
        }
    }

    private void step(String name, Runnable run) {
        steps.add(new Step(name, 0, () -> {
            run.run();
            return true;
        }));
    }

    private void until(String name, int timeout, BooleanSupplier done) {
        steps.add(new Step(name, timeout, done));
    }

    private void pause(int ticks) {
        steps.add(new Step("pause", ticks + 5, () -> waited >= ticks));
    }

    // ---- the plan ----

    private void plan(MinecraftServer s) {
        server = s;
        level = s.overworld();
        s.setDifficulty(Difficulty.NORMAL, true);
        step("setting", this::setting);
        generated();
        built();
        step("blocks", this::blocks);
        mining();
        step("placing", this::placing);
        blast();
        pistons();
        triggers();
        step("the End", this::travel);
        pause(12);
        step("the End, after", this::travelled);
        mobs();
        spawner();
        step("logging out", this::logout);
    }

    private BlockPos found;

    private void setting() {
        check("config read, with its defaults", CrawlConfig.spawnerUses() == 24 && CrawlConfig.protect());
        check("structure in the registry", structure() != null);
        check("a datapack's dungeon types are read", DungeonTypes.type("mansion") != null);
        player = player();
        check("player in the world", level.players().contains(player));
    }

    private Holder<Structure> structure() {
        return level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(ResourceKey.create(Registries.STRUCTURE, id("dungeon")));
    }

    /** A dungeon made by the world: found by /locate's own search, generated, and standing as planned. */
    private void generated() {
        step("locate", () -> {
            var pair = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(structure()), BlockPos.ZERO, 100, false);
            check("locate finds a dungeon", pair != null);
            found = pair.getFirst();
            move(new BlockPos(found.getX() + 8, 150, found.getZ() + 8));
        });
        until("generated dungeon", 1200, () -> {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (!level.hasChunk((found.getX() >> 4) + dx, (found.getZ() >> 4) + dz)) {
                        return false;
                    }
                }
            }
            return true;
        });
        // Its neighbours' ores and springs spill in as they generate; Restamp puts each chunk right once they have.
        until("generated dungeon settles", 600, () -> waited > 20 && wrong()[1] == 0);
        step("generated dungeon audit", () -> {
            int[] n = wrong();
            CrawlSpace.LOGGER.info("self-test: {} shell blocks of a generated dungeon checked, {} wrong", n[0], n[1]);
            check("generated dungeon stands as planned", n[0] > 1000 && n[1] == 0);
            check("new chunks announced", newChunks.get() > 0);
        });
    }

    /** Shell blocks looked at round the generated tower, and how many are not what the plan says. */
    private int[] wrong() {
        Site g = null;
        for (int y = level.getMaxY(); y > level.getMinY() && g == null; y -= 4) {
            g = Dungeons.generatedAt(level, new BlockPos(found.getX() + 8, y, found.getZ() + 8)).orElse(null);
        }
        int[] n = new int[2];
        if (g == null) {
            return new int[] {0, 1};
        }
        Site s = g;
        Site.Built b = s.built();
        b.blueprint().forEachColumn(col -> {
            if (Math.abs(col.x()) > 24 || Math.abs(col.z()) > 24) {
                return;
            }
            for (int i = 0; i < col.codes().length; i++) {
                int code = col.codes()[i];
                if (code == 0 || !Blueprint.part(code).shell() || Blueprint.part(code).mayBeMissing()) {
                    continue;
                }
                BlockPos p = s.origin().offset(col.x(), col.y0() + i, col.z());
                n[0]++;
                if (level.getBlockState(p).getBlock() != s.state(b, code, p).getBlock()) {
                    n[1]++;
                }
            }
        });
        return n;
    }

    /** /crawlspace showcase, where no other dungeon is and the ground is dry. */
    private void built() {
        step("a place to build", () -> {
            BlockPos at = null;
            for (int k = 0; k < 24 && at == null; k++) {
                int x = found.getX() + 320 + 48 * (k % 6);
                int z = found.getZ() + 320 + 48 * (k / 6);
                level.getChunk(x >> 4, z >> 4);
                int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                if (y > level.getSeaLevel() + 1 && y < 110 && Dungeons.any(level, new BlockPos(x, 0, z)).isEmpty()) {
                    at = new BlockPos(x, y, z);
                }
            }
            check("dry ground to build on", at != null);
            move(at);
            command("crawlspace showcase 6 1 classic");
        });
        until("the showcase builds", 3600, () -> !CrawlState.of(level).built().isEmpty());
        step("the showcase, built", () -> {
            check("a command builds", true);
            site = CrawlState.of(level).built().get(0);
            bp = site.built().blueprint();
            o = site.origin();
            lab = new BlockPos(o.getX(), Math.min(level.getMaxY() - 30, o.getY() + 90), o.getZ() + 20);
            fill(lab.offset(-12, -1, -12), lab.offset(12, -1, 12), Blocks.STONE.defaultBlockState());
            check("the lab is outside any dungeon", Dungeons.any(level, lab).isEmpty());
        });
    }

    /** Clicking and breaking. */
    private void blocks() {
        Trigger secret = bp.triggers(Trigger.Kind.SECRET).get(0);
        BlockPos p = at(secret);
        check("a secret wall stands", !level.getBlockState(p).isAir());
        click(p, ItemStack.EMPTY);
        check("a secret wall gives way when used", level.getBlockState(p).isAir());

        BlockPos wall = wall();
        player.gameMode.destroyBlock(wall);
        check("breaking the shell is refused", !level.getBlockState(wall).isAir());
        level.setBlock(lab, Blocks.DIRT.defaultBlockState(), 3);
        player.gameMode.destroyBlock(lab);
        check("breaking dirt outside is not", level.getBlockState(lab).isAir());
    }

    private BlockPos stand;
    private BlockPos dirt;

    /** The hold on mining, and the server's own digging under it: left clicks and the player's tick. */
    private void mining() {
        step("mining", () -> {
            stand = open(1);
            move(stand);
        });
        pause(50); // Triggers looks for the dungeon again every 40 ticks
        step("mining, held", () -> {
            check("a player in a dungeon is held from mining", player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) == 0);
            clearMobs();
            dirt = stand.above(2);
            level.setBlock(dirt, Blocks.DIRT.defaultBlockState(), 3);
            dig(dirt, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        });
        until("a player's own dirt is mined by the server", 60, () -> {
            clearMobs(); // the room has woken, and they push
            return level.getBlockState(dirt).isAir();
        });
        step("mining, given up", () -> {
            check("a player's own dirt is mined by the server", level.getBlockState(dirt).isAir());
            level.setBlock(dirt, Blocks.DIRT.defaultBlockState(), 3);
            dig(dirt, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            dig(dirt, ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK);
        });
        pause(40);
        step("mining, given up, after", () -> {
            check("mining given up stops", level.getBlockState(dirt).is(Blocks.DIRT));
            level.removeBlock(dirt, false);
            move(lab);
        });
        pause(50);
        step("mining, let go", () -> check("the hold comes off outside", player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) == 1));
    }

    private void placing() {
        BlockPos v = part(Part.VOID, p -> level.getBlockState(p.above()).isAir());
        check("the showcase has a void", v != null);
        click(v, new ItemStack(Items.DIRT));
        check("bridging the void is refused", level.getBlockState(v.above()).isAir());
        move(lab.offset(-10, 0, -10)); // out of its way
        click(lab.below(), new ItemStack(Items.DIRT));
        check("placing dirt outside is not", level.getBlockState(lab).is(Blocks.DIRT));
        level.removeBlock(lab, false);
    }

    private BlockPos face;
    private Direction out;

    /** A shell wall of the tower with open air beyond it, cleared to make room. */
    private void outside() {
        for (int y = 1; y < 6; y++) {
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    int code = bp.get(x, y, z);
                    BlockPos p = o.offset(x, y, z);
                    if (code == 0 || !Blueprint.part(code).shell() || !level.getBlockState(p).isCollisionShapeFullBlock(level, p)) {
                        continue;
                    }
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        boolean clear = true;
                        for (int i = 1; i <= 6 && clear; i++) {
                            clear = bp.get(x + d.getStepX() * i, y, z + d.getStepZ() * i) == 0;
                        }
                        if (clear && PistonBaseBlock.isPushable(level.getBlockState(p), level, p, d, false, d)) {
                            face = p;
                            out = d;
                            return;
                        }
                    }
                }
            }
        }
        throw new IllegalStateException("no outer wall found on the tower");
    }

    private void clearOutside() {
        for (int i = 1; i <= 6; i++) {
            level.setBlock(face.relative(out, i), Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private void blast() {
        step("blast", () -> {
            outside();
            clearOutside();
            level.setBlock(face.relative(out, 2), Blocks.DIRT.defaultBlockState(), 3);
            BlockPos c = face.relative(out);
            level.explode(null, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 4f, Level.ExplosionInteraction.TNT);
            check("a blast breaks what is not the dungeon's", level.getBlockState(face.relative(out, 2)).isAir());
            check("a blast spares the shell", !level.getBlockState(face).isAir());
            clearOutside();
        });
    }

    private void pistons() {
        // Away from the dungeon first: the same two machines on dirt, which move it.
        for (boolean ours : new boolean[] {false, true}) {
            String who = ours ? "shell" : "dirt";
            step("piston pushes " + who, () -> {
                if (!ours) {
                    level.setBlock(lab, Blocks.DIRT.defaultBlockState(), 3);
                }
                BlockPos w = ours ? face : lab;
                Direction d = ours ? out : Direction.EAST;
                level.setBlock(w.relative(d), piston(Blocks.PISTON, d.getOpposite()), 3);
                level.setBlock(w.relative(d, 2), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            });
            pause(8);
            step("piston pushes " + who + ", after", () -> {
                BlockPos w = ours ? face : lab;
                Direction d = ours ? out : Direction.EAST;
                boolean extended = level.getBlockState(w.relative(d)).getValue(BlockStateProperties.EXTENDED);
                check(ours ? "a piston may not push the shell" : "a piston pushes dirt", extended != ours);
                for (int i = ours ? 1 : -2; i <= 4; i++) {
                    level.setBlock(w.relative(d, i), Blocks.AIR.defaultBlockState(), 3);
                }
                // A sticky piston two away, so that its head comes to touch the block.
                if (!ours) {
                    level.setBlock(w, Blocks.DIRT.defaultBlockState(), 3);
                }
                level.setBlock(w.relative(d, 2), piston(Blocks.STICKY_PISTON, d.getOpposite()), 3);
                level.setBlock(w.relative(d, 3), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            });
            pause(8);
            step("piston pulls " + who, () -> {
                BlockPos w = ours ? face : lab;
                Direction d = ours ? out : Direction.EAST;
                check("a sticky piston reaches " + who, level.getBlockState(w.relative(d)).is(Blocks.PISTON_HEAD));
                level.removeBlock(w.relative(d, 3), false);
            });
            pause(8);
            step("piston pulls " + who + ", after", () -> {
                BlockPos w = ours ? face : lab;
                Direction d = ours ? out : Direction.EAST;
                check(ours ? "a piston may not pull the shell" : "a piston pulls dirt", level.getBlockState(w).isAir() != ours);
                for (int i = ours ? 1 : -1; i <= 4; i++) {
                    level.setBlock(w.relative(d, i), Blocks.AIR.defaultBlockState(), 3);
                }
            });
        }
    }

    private Trigger trap;
    private Trigger room;

    /** Feet on a trap, and a room that wakes: the player's tick again, and mobs made by the room. */
    private void triggers() {
        step("a trap", () -> {
            trap = bp.triggers(Trigger.Kind.DARTS).get(0);
            check("the trap is set", !CrawlState.of(level).hasFired(at(trap)));
            move(at(trap));
        });
        until("a trap springs underfoot", 80, () -> CrawlState.of(level).hasFired(at(trap)));
        step("a room", () -> {
            check("a trap springs underfoot", CrawlState.of(level).hasFired(at(trap)));
            room = bp.triggers(Trigger.Kind.ENCOUNTER).stream().filter(t -> !CrawlState.of(level).hasFired(at(t))).findFirst().orElseThrow();
            move(at(room));
        });
        until("a room wakes", 100, () -> CrawlState.of(level).hasFired(at(room)));
        step("a room, awake", () -> {
            List<Mob> made = level.getEntitiesOfClass(Mob.class, new AABB(at(room)).inflate(20), m -> m.entityTags().contains(Bestiary.KIN));
            check("a room's monsters appear", !made.isEmpty());
            check("their joining is announced", joins.get() >= made.size());
            move(lab);
            clearMobs();
        });
        step("a mimic", this::mimic);
        step("a tablet", () -> {
            move(stand);
            ItemStack tablet = Tablets.make(level.getRandom());
            player.setItemInHand(InteractionHand.MAIN_HAND, tablet);
            player.gameMode.useItem(player, level, tablet, InteractionHand.MAIN_HAND);
            check("a replay tablet is read", Heroic.traits(level, site) != null && player.getMainHandItem().isEmpty());
            CrawlState.of(level).put("traits:" + o.asLong(), "");
            clearMobs();
        });
        step("a prisoner", () -> {
            Mob villager = mob(EntityTypes.VILLAGER, stand.above(0), Prisoners.TAG);
            villager.hurtServer(level, level.damageSources().generic(), 5);
            check("a prisoner takes no harm", villager.getHealth() == villager.getMaxHealth());
            interact(villager);
            check("a prisoner is freed when used", !villager.entityTags().contains(Prisoners.TAG));
            clearMobs();
        });
    }

    private void mimic() {
        BlockPos chest = part(Part.CHEST, p -> Mimics.kind(site, p) == 1 && level.getBlockState(p).is(Blocks.CHEST));
        check("the showcase has a mimic", chest != null);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click(chest, ItemStack.EMPTY);
        List<Mob> m = level.getEntitiesOfClass(Mob.class, new AABB(chest).inflate(4), e -> e.entityTags().contains(Mimics.TAG));
        check("a mimic bites when opened", m.size() == 1 && !level.getBlockState(chest).is(Blocks.CHEST));
        Mob mimic = m.get(0);
        String table = Persist.of(mimic).getStringOr(Mimics.LOOT, "");
        check("a mimic carries its chest's loot", table.contains("chests/"));
        check("what a mob carries is saved with it", saved(mimic).toString().contains(table));
        mimic.hurtServer(level, level.damageSources().playerAttack(player), 10000);
        check("a mimic spills its loot", items(chest, 5).size() >= 2);
        clearMobs();
    }

    private ItemEntity inside;
    private ItemEntity beyond;

    private void travel() {
        BlockPos v = part(Part.VOID, p -> level.getBlockState(p).is(Blocks.END_PORTAL));
        check("the void is an end portal", v != null);
        move(stand);
        inside = item(v);
        BlockPos p = lab.offset(6, 0, 6);
        level.setBlock(p, Blocks.END_PORTAL.defaultBlockState(), 3);
        beyond = item(p);
        ServerLevel end = server.getLevel(Level.END);
        check("a player in a dungeon is not sent to the End", player.teleport(to(end)) == null && player.level() == level);
        check("a player in a dungeon may still be moved", player.teleport(to(level)) != null);
    }

    private void travelled() {
        check("an item in the void stays", inside.isAlive() && inside.level() == level);
        check("an item in another end portal goes", beyond.isRemoved() || beyond.level() != level);
        level.removeBlock(lab.offset(6, 0, 6), false);
        move(lab.offset(-10, 0, -10));
    }

    // ---- mobs ----

    private void mobs() {
        step("kin", () -> {
            Mob a = mob(EntityTypes.ZOMBIE, lab, Bestiary.KIN);
            Mob b = mob(EntityTypes.ZOMBIE, lab.offset(2, 0, 0), Bestiary.KIN);
            Mob c = mob(EntityTypes.ZOMBIE, lab.offset(4, 0, 0));
            check("a dungeon's monsters do not hurt each other", !b.hurtServer(level, level.damageSources().mobAttack(a), 4));
            check("others do", c.hurtServer(level, level.damageSources().mobAttack(a), 4));
            a.setTarget(b);
            check("nor turn on each other", a.getTarget() == null);
            a.setTarget(c);
            check("only on others", a.getTarget() == c);
            Piglin p = (Piglin) mob(EntityTypes.PIGLIN, lab.offset(0, 0, 3), Bestiary.KIN);
            check("nor do those with brains", !brain(p, b));
            check("only on others, too", brain(p, c));

            Mob boomer = mob(EntityTypes.ZOMBIE, lab.offset(0, 0, -3), Powers.SCALED);
            boomer.getAttribute(Attributes.SCALE).setBaseValue(0.5);
            Mob hit = mob(EntityTypes.IRON_GOLEM, lab.offset(6, 0, 0));
            float before = hit.getHealth();
            hit.hurtServer(level, level.damageSources().sonicBoom(boomer), 20);
            check("a small warden's boom is small: " + (before - hit.getHealth()), Math.abs(before - hit.getHealth() - 5) < 0.01);
            clearMobs();
        });
        step("deaths", () -> {
            move(lab.offset(-10, 0, -10));
            BlockPos group = lab.offset(0, 1, 8);
            Mob one = mob(EntityTypes.ZOMBIE, lab.offset(-2, 0, 8));
            Mob two = mob(EntityTypes.ZOMBIE, lab.offset(2, 0, 8));
            Powers.number(one, group, 1, 2, false);
            Powers.number(two, group, 2, 2, false);
            kill(two);
            List<Mob> left = numbered(group);
            check("a monster killed out of order rises again", left.size() == 2 && !left.contains(two));
            check("and leaves nothing", items(lab, 12).isEmpty() && xp() == 0);
            kill(one);
            kill(numbered(group).get(0));
            check("the last in order opens a chest", level.getBlockState(group.below()).is(Blocks.CHEST));
            level.removeBlock(group.below(), false);
            clearMobs();

            int loot = 0;
            for (int k = 0; k < 6; k++) {
                kill(mob(EntityTypes.VEX, lab, Powers.ELITE, Powers.DEPTH + 2)); // a vex drops nothing of its own
                loot += items(lab, 12).size();
                clearMobs();
            }
            check("an elite drops something: " + loot, loot > 0);
            kill(mob(EntityTypes.VEX, lab));
            check("another does not", items(lab, 12).isEmpty());
            clearMobs();
        });
        step("experience", () -> {
            int plain = 0;
            for (int k = 0; k < 20 && plain != 5; k++) { // five comes as 3, 1 and 1, and vanilla may merge the ones: xp() then sees 4
                clearMobs();
                kill(mob(EntityTypes.ZOMBIE, stand, Bestiary.KIN));
                plain = xp();
            }
            clearMobs();
            CrawlState.of(level).put("traits:" + o.asLong(), "XP:TOUGH");
            kill(mob(EntityTypes.ZOMBIE, stand, Bestiary.KIN));
            int twice = xp();
            CrawlState.of(level).put("traits:" + o.asLong(), "");
            clearMobs();
            check("a heroic run doubles experience: " + plain + " to " + twice, plain == 5 && twice == 10);
        });
        step("slimes", () -> {
            check("a cube does not split", split(Cubes.TAG) == 0);
            check("a slime does", split("nothing") > 0);
            clearMobs();
        });
        griefing(true);
        griefing(false);
        step("natural spawns", () -> {
            BlockPos p = stand;
            check("no natural monsters in a dungeon", !SpawnPlacements.checkSpawnRules(EntityTypes.ZOMBIE, level, EntitySpawnReason.NATURAL, p, level.getRandom()));
            level.setBlock(p.above(2), Blocks.GLOWSTONE.defaultBlockState(), 3);
        });
        pause(5);
        step("spawners and light", () -> {
            check("its spawners ignore light", SpawnPlacements.checkSpawnRules(EntityTypes.ZOMBIE, level, EntitySpawnReason.SPAWNER, stand, level.getRandom()));
            level.setBlock(lab.above(2), Blocks.GLOWSTONE.defaultBlockState(), 3);
        });
        pause(5);
        step("spawners and light, outside", () -> {
            check("others do not", !SpawnPlacements.checkSpawnRules(EntityTypes.ZOMBIE, level, EntitySpawnReason.SPAWNER, lab, level.getRandom()));
            level.removeBlock(lab.above(2), false);
            level.removeBlock(stand.above(2), false);
        });
    }

    private Mob shooter;
    private boolean burned;

    /** A blaze's fireball, flown and landed by the world's own tick: it lights a fire only where mobs may grief. */
    private void griefing(boolean ours) {
        step("fireball", () -> {
            burned = false;
            shooter = ours ? mob(EntityTypes.BLAZE, lab.offset(8, 8, 8), Bestiary.KIN) : mob(EntityTypes.BLAZE, lab.offset(8, 8, 8));
            shooter.setNoAi(true);
            SmallFireball ball = new SmallFireball(level, shooter, new Vec3(0, -1, 0));
            ball.setPos(lab.getX() + 0.5, lab.getY() + 3, lab.getZ() + 0.5);
            level.addFreshEntity(ball);
        });
        until("fireball lands", 80, () -> {
            burned |= level.getBlockState(lab).is(Blocks.FIRE);
            return waited > 5 && level.getEntitiesOfClass(SmallFireball.class, new AABB(lab).inflate(12)).isEmpty();
        });
        step("fireball, after", () -> {
            burned |= level.getBlockState(lab).is(Blocks.FIRE);
            check(ours ? "a dungeon's monster changes no blocks" : "another's fireball lights a fire", burned != ours);
            level.removeBlock(lab, false);
            clearMobs();
        });
    }

    private BlockPos cage;

    private void spawner() {
        step("spawner", () -> {
            cage = open(4);
            for (BlockPos p : BlockPos.betweenClosed(cage.offset(-4, 0, -4), cage.offset(4, 3, 4))) {
                if (level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.LIGHT.defaultBlockState(), 2);
                }
            }
            command("setblock " + cage.getX() + " " + cage.getY() + " " + cage.getZ() + " minecraft:spawner{Delay:10s,MinSpawnDelay:10s,"
                    + "MaxSpawnDelay:20s,SpawnCount:4s,MaxNearbyEntities:40s,RequiredPlayerRange:32s,SpawnRange:4s,SpawnData:{entity:{id:\"minecraft:zombie\"}}}");
            BlockEntity be = level.getBlockEntity(cage);
            Persist.of(be).putInt(Powers.SPAWNS_KEY, CrawlConfig.spawnerUses() - 3);
            CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
            BlockEntity again = BlockEntity.loadStatic(cage, level.getBlockState(cage), tag, level.registryAccess());
            check("a spawner's count is saved with it",
                    again != null && Persist.of(again).getIntOr(Powers.SPAWNS_KEY, 0) == CrawlConfig.spawnerUses() - 3);
            move(cage.above());
        });
        until("a spawner in the light burns out", 1200, () -> level.getBlockState(cage).is(Blocks.MOSSY_COBBLESTONE));
        step("spawner, after", () -> {
            check("a spawner in the light burns out", level.getBlockState(cage).is(Blocks.MOSSY_COBBLESTONE));
            List<Mob> made = level.getEntitiesOfClass(Mob.class, new AABB(cage).inflate(8), m -> m.getType() == EntityTypes.ZOMBIE);
            check("what it made is the dungeon's own", made.size() >= 3 && made.stream().allMatch(m -> m.entityTags().contains(Bestiary.KIN)));
            clearMobs();
        });
    }

    private void logout() {
        ticking = false;
        connection.disconnect(Component.literal("done"));
        connection.handleDisconnection();
        check("logging out is announced", logouts.get() == 1);
    }

    // ---- what a player does ----

    private ServerPlayer player() {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "SelfTest"), false);
        ServerPlayer p = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private void move(BlockPos p) {
        player.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
        level.getChunkSource().move(player);
    }

    private void click(BlockPos p, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(p).add(0, 0.5, 0), Direction.UP, p, false));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private void dig(BlockPos p, ServerboundPlayerActionPacket.Action action) {
        player.setOnGround(true); // a monster's shove lifts them, and vanilla mines five times slower in the air
        player.gameMode.handleBlockBreakAction(p, action, Direction.DOWN, level.getMaxY(), 0);
    }

    private void interact(Entity e) {
        player.connection.handleInteract(new ServerboundInteractPacket(e.getId(), InteractionHand.MAIN_HAND, Vec3.ZERO, false));
    }

    private void command(String line) {
        CommandSourceStack src = player.createCommandSourceStack().withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER);
        server.getCommands().performPrefixedCommand(src, line);
    }

    // ---- the world ----

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(CrawlSpace.MODID, path);
    }

    private BlockPos at(Trigger t) {
        return o.offset(t.x(), t.y(), t.z());
    }

    private BlockPos part(Part part, Predicate<BlockPos> where) {
        BlockPos[] hit = new BlockPos[1];
        bp.forEachColumn(c -> {
            for (int i = 0; i < c.codes().length && hit[0] == null; i++) {
                if (c.codes()[i] != 0 && Blueprint.part(c.codes()[i]) == part) {
                    BlockPos p = o.offset(c.x(), c.y0() + i, c.z());
                    if (where.test(p)) {
                        hit[0] = p;
                    }
                }
            }
        });
        return hit[0];
    }

    private BlockPos wall() {
        return part(Part.WALL, p -> level.getBlockState(p).isCollisionShapeFullBlock(level, p));
    }

    /** Where a monster would stand in an ordinary room, with clear air above and {@code room} blocks all round it. */
    private BlockPos open(int room) {
        List<Trigger> all = new ArrayList<>(bp.triggers(Trigger.Kind.ENCOUNTER));
        for (int r = room; r >= 0; r--) {
            for (Trigger t : all) {
                next:
                for (int[] c : t.targets()) {
                    BlockPos p = o.offset(c[0], c[1], c[2]);
                    for (BlockPos q : BlockPos.betweenClosed(p.offset(-r, 0, -r), p.offset(r, r == 1 ? 3 : 1, r))) {
                        if (!level.getBlockState(q).isAir()) {
                            continue next;
                        }
                    }
                    return p;
                }
            }
        }
        throw new IllegalStateException("no open floor");
    }

    private void fill(BlockPos a, BlockPos b, BlockState s) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            level.setBlock(p, s, 3);
        }
    }

    private static BlockState piston(Block b, Direction facing) {
        return b.defaultBlockState().setValue(BlockStateProperties.FACING, facing);
    }

    private TeleportTransition to(ServerLevel where) {
        return new TeleportTransition(where, player.position(), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING);
    }

    private static CompoundTag saved(Entity e) {
        return net.minecraft.advancements.predicates.NbtPredicate.getEntityTagToCompare(e);
    }

    // ---- mobs ----

    private Mob mob(EntityType<? extends Mob> type, BlockPos p, String... tags) {
        Mob m = type.create(level, EntitySpawnReason.COMMAND);
        m.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
        for (String t : tags) {
            m.addTag(t);
        }
        level.addFreshEntity(m);
        return m;
    }

    private void kill(Mob m) {
        DamageSource by = level.damageSources().playerAttack(player);
        m.hurtServer(level, by, 10000);
    }

    private List<Mob> numbered(BlockPos group) {
        return level.getEntitiesOfClass(Mob.class, new AABB(group).inflate(12), m -> m.isAlive() && m.entityTags().contains(Powers.ORDER + group.asLong()));
    }

    private boolean brain(Piglin p, Mob target) {
        p.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        StartAttacking.<Piglin>create((l, m) -> java.util.Optional.of(target)).tryStart(level, p, level.getGameTime());
        return p.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET);
    }

    private int split(String tag) {
        clearMobs();
        Slime s = (Slime) mob(EntityTypes.SLIME, lab, tag);
        s.setSize(4, true);
        s.setHealth(0);
        s.remove(Entity.RemovalReason.KILLED);
        return level.getEntitiesOfClass(Slime.class, new AABB(lab).inflate(8), Entity::isAlive).size();
    }

    private ItemEntity item(BlockPos p) {
        ItemEntity e = new ItemEntity(level, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, new ItemStack(Items.DIAMOND), 0, 0, 0);
        e.setNeverPickUp();
        level.addFreshEntity(e);
        return e;
    }

    private List<ItemEntity> items(BlockPos p, int r) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(r));
    }

    private int xp() {
        int n = 0;
        for (Entity e : level.getAllEntities()) {
            n += e instanceof ExperienceOrb x && x.isAlive() ? x.getValue() : 0;
        }
        return n;
    }

    /** Every monster, drop and orb in the world. */
    private void clearMobs() {
        List<Entity> all = new ArrayList<>();
        for (Entity e : level.getAllEntities()) {
            if (e instanceof Mob || e instanceof ItemEntity || e instanceof ExperienceOrb) {
                all.add(e);
            }
        }
        all.forEach(Entity::discard);
    }
}
