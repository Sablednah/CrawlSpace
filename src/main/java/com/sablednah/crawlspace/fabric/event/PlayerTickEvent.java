package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.entity.player.Player;

public final class PlayerTickEvent {

    private PlayerTickEvent() {
    }

    /** At the end of a player's own tick. */
    public static final class Post extends Event {

        public static final Bus<Post> BUS = new Bus<>();
        private final Player player;

        public Post(Player player) {
            this.player = player;
        }

        public Player getEntity() {
            return player;
        }
    }
}
