package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.entity.player.Player;

public final class PlayerEvent {

    private PlayerEvent() {
    }

    public static final class PlayerLoggedOutEvent extends Event {

        public static final Bus<PlayerLoggedOutEvent> BUS = new Bus<>();
        private final Player player;

        public PlayerLoggedOutEvent(Player player) {
            this.player = player;
        }

        public Player getEntity() {
            return player;
        }
    }
}
