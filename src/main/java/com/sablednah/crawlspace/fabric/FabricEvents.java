package com.sablednah.crawlspace.fabric;

import java.util.List;

import com.mojang.datafixers.util.Either;
import com.sablednah.crawlspace.fabric.event.BlockEvent;
import com.sablednah.crawlspace.fabric.event.ChunkEvent;
import com.sablednah.crawlspace.fabric.event.EntityJoinLevelEvent;
import com.sablednah.crawlspace.fabric.event.EntityTravelToDimensionEvent;
import com.sablednah.crawlspace.fabric.event.ExplosionEvent;
import com.sablednah.crawlspace.fabric.event.FinalizeSpawnEvent;
import com.sablednah.crawlspace.fabric.event.LivingChangeTargetEvent;
import com.sablednah.crawlspace.fabric.event.LivingDeathEvent;
import com.sablednah.crawlspace.fabric.event.LivingDropsEvent;
import com.sablednah.crawlspace.fabric.event.LivingExperienceDropEvent;
import com.sablednah.crawlspace.fabric.event.LivingIncomingDamageEvent;
import com.sablednah.crawlspace.fabric.event.MobSpawnEvent;
import com.sablednah.crawlspace.fabric.event.MobSplitEvent;
import com.sablednah.crawlspace.fabric.event.PistonEvent;
import com.sablednah.crawlspace.fabric.event.PlayerEvent;
import com.sablednah.crawlspace.fabric.event.PlayerInteractEvent;
import com.sablednah.crawlspace.fabric.event.PlayerTickEvent;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;

/**
 * Fires this package's events. {@link #register()} takes them from Fabric API where it has a callback at the same
 * moment as NeoForge's event; the rest are called by the mixins, each of which says why it has to be one.
 */
public final class FabricEvents {

    private FabricEvents() {
    }

    public static void register() {
        Persist.init();
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) ->
                EntityJoinLevelEvent.BUS.post(new EntityJoinLevelEvent(entity, level)));
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> ChunkEvent.Load.BUS.post(new ChunkEvent.Load(level, chunk, true)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                PlayerEvent.PlayerLoggedOutEvent.BUS.post(new PlayerEvent.PlayerLoggedOutEvent(handler.player)));
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                !BlockEvent.BreakEvent.BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled());
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> answer(PlayerInteractEvent.RightClickBlock.BUS.post(
                new PlayerInteractEvent.RightClickBlock(player, hand, hit.getBlockPos(), hit))));
        UseItemCallback.EVENT.register((player, level, hand) -> new InteractionResultHolder<>(answer(PlayerInteractEvent.RightClickItem.BUS.post(
                new PlayerInteractEvent.RightClickItem(player, hand))), player.getItemInHand(hand)));
        // Fabric calls this for both of a click's packets. The one with a hit position is NeoForge's
        // EntityInteractSpecific, which CrawlSpace does not listen to; the plain one follows it.
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> hit != null ? InteractionResult.PASS
                : answer(PlayerInteractEvent.EntityInteract.BUS.post(new PlayerInteractEvent.EntityInteract(player, hand, entity))));
    }

    /** What a callback returns for a handled click. PASS would let vanilla carry on, so a cancelled one never does. */
    private static InteractionResult answer(PlayerInteractEvent e) {
        if (!e.isCanceled()) {
            return InteractionResult.PASS;
        }
        return e.getCancellationResult() == InteractionResult.PASS ? InteractionResult.FAIL : e.getCancellationResult();
    }

    // ---- Called by the mixins ----

    /** The damage to go on with, or NaN if it was refused. */
    public static float incomingDamage(LivingEntity entity, DamageSource source, float amount) {
        LivingIncomingDamageEvent e = LivingIncomingDamageEvent.BUS.post(new LivingIncomingDamageEvent(entity, source, amount));
        return e.isCanceled() ? Float.NaN : e.getAmount();
    }

    public static boolean refuseDeath(LivingEntity entity, DamageSource source) {
        return LivingDeathEvent.BUS.post(new LivingDeathEvent(entity, source)).isCanceled();
    }

    /** Drops what the handlers add; true if the mob's own drops are refused. */
    public static boolean refuseDrops(ServerLevel level, LivingEntity entity) {
        LivingDropsEvent e = LivingDropsEvent.BUS.post(new LivingDropsEvent(entity));
        if (e.isCanceled()) {
            return true;
        }
        for (ItemEntity item : e.getDrops()) {
            level.addFreshEntity(item);
        }
        return false;
    }

    public static int experience(LivingEntity entity, int amount) {
        LivingExperienceDropEvent e = LivingExperienceDropEvent.BUS.post(new LivingExperienceDropEvent(entity, amount));
        return e.isCanceled() ? 0 : e.getDroppedExperience();
    }

    public static boolean refuseTarget(LivingEntity mob, LivingEntity target) {
        return target != null && LivingChangeTargetEvent.BUS.post(new LivingChangeTargetEvent(mob, target)).isCanceled();
    }

    public static boolean refuseTravel(Entity entity, ServerLevel to) {
        return EntityTravelToDimensionEvent.BUS.post(new EntityTravelToDimensionEvent(entity, to.dimension())).isCanceled();
    }

    public static boolean refuseSplit(Mob parent) {
        return MobSplitEvent.BUS.post(new MobSplitEvent(parent)).isCanceled();
    }

    public static boolean spawnPlacement(EntityType<?> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
            boolean vanilla) {
        return switch (MobSpawnEvent.SpawnPlacementCheck.BUS.post(
                new MobSpawnEvent.SpawnPlacementCheck(type, level, reason, pos)).getResult()) {
            case SUCCEED -> true;
            case FAIL -> false;
            case DEFAULT -> vanilla;
        };
    }

    public static boolean spawnerPosition(ServerLevel level, BlockPos spawner, Mob mob, boolean vanilla) {
        return switch (MobSpawnEvent.PositionCheck.BUS.post(new MobSpawnEvent.PositionCheck(mob, level, MobSpawnType.SPAWNER,
                level.getBlockEntity(spawner) instanceof SpawnerBlockEntity s ? s : null)).getResult()) {
            case SUCCEED -> true;
            case FAIL -> false;
            case DEFAULT -> vanilla;
        };
    }

    public static void spawnerMade(ServerLevel level, BlockPos spawner, Entity made) {
        if (made instanceof Mob mob && level.getBlockEntity(spawner) instanceof SpawnerBlockEntity s) {
            FinalizeSpawnEvent.BUS.post(new FinalizeSpawnEvent(mob, Either.left(s)));
        }
    }

    public static boolean refusePlace(Level level, BlockPos pos, Player player) {
        return player != null && BlockEvent.EntityPlaceEvent.BUS.post(new BlockEvent.EntityPlaceEvent(level, pos, player)).isCanceled();
    }

    public static void explosion(Level level, List<BlockPos> blocks) {
        ExplosionEvent.Detonate.BUS.post(new ExplosionEvent.Detonate(level, blocks));
    }

    public static boolean refusePiston(Level level, BlockPos pos, Direction direction, boolean extending) {
        return PistonEvent.Pre.BUS.post(new PistonEvent.Pre(level, pos, direction, extending)).isCanceled();
    }

    public static boolean refuseLeftClick(Player player, BlockPos pos, ServerboundPlayerActionPacket.Action action) {
        return PlayerInteractEvent.LeftClickBlock.BUS.post(new PlayerInteractEvent.LeftClickBlock(player, pos, switch (action) {
            case ABORT_DESTROY_BLOCK -> PlayerInteractEvent.LeftClickBlock.Action.ABORT;
            case STOP_DESTROY_BLOCK -> PlayerInteractEvent.LeftClickBlock.Action.STOP;
            default -> PlayerInteractEvent.LeftClickBlock.Action.START;
        })).isCanceled();
    }

    public static void playerTicked(Player player) {
        PlayerTickEvent.Post.BUS.post(new PlayerTickEvent.Post(player));
    }
}
