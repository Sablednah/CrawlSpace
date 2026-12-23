package com.sablednah.crawlspace.fabric.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** A player's clicks. Cancelled, vanilla does nothing more with the click and answers with the result set here. */
public abstract class PlayerInteractEvent extends Event {

    private final Player player;
    private final InteractionHand hand;
    private InteractionResult result = InteractionResult.PASS;

    protected PlayerInteractEvent(Player player, InteractionHand hand) {
        this.player = player;
        this.hand = hand;
    }

    public Player getEntity() {
        return player;
    }

    public Level getLevel() {
        return player.level();
    }

    public InteractionHand getHand() {
        return hand;
    }

    public ItemStack getItemStack() {
        return player.getItemInHand(hand);
    }

    public InteractionResult getCancellationResult() {
        return result;
    }

    public void setCancellationResult(InteractionResult result) {
        this.result = result;
    }

    public static final class RightClickBlock extends PlayerInteractEvent {

        public static final Bus<RightClickBlock> BUS = new Bus<>();
        private final BlockPos pos;

        public RightClickBlock(Player player, InteractionHand hand, BlockPos pos, BlockHitResult hit) {
            super(player, hand);
            this.pos = pos;
        }

        public BlockPos getPos() {
            return pos;
        }
    }

    public static final class RightClickItem extends PlayerInteractEvent {

        public static final Bus<RightClickItem> BUS = new Bus<>();

        public RightClickItem(Player player, InteractionHand hand) {
            super(player, hand);
        }
    }

    public static final class EntityInteract extends PlayerInteractEvent {

        public static final Bus<EntityInteract> BUS = new Bus<>();
        private final Entity target;

        public EntityInteract(Player player, InteractionHand hand, Entity target) {
            super(player, hand);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }

    /** Starting to mine a block, or giving up. */
    public static final class LeftClickBlock extends PlayerInteractEvent {

        public enum Action {
            START, STOP, ABORT
        }

        public static final Bus<LeftClickBlock> BUS = new Bus<>();
        private final BlockPos pos;
        private final Action action;

        public LeftClickBlock(Player player, BlockPos pos, Action action) {
            super(player, InteractionHand.MAIN_HAND);
            this.pos = pos;
            this.action = action;
        }

        public BlockPos getPos() {
            return pos;
        }

        public Action getAction() {
            return action;
        }
    }
}
