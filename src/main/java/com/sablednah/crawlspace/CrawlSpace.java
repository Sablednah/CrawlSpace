package com.sablednah.crawlspace;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import com.sablednah.crawlspace.neoforge.Bosses;
import com.sablednah.crawlspace.neoforge.Builds;
import com.sablednah.crawlspace.neoforge.CrawlConfig;
import com.sablednah.crawlspace.neoforge.Triggers;
import com.sablednah.crawlspace.neoforge.worldgen.CrawlWorldgen;
import com.sablednah.crawlspace.neoforge.CrawlCommands;

import com.sablednah.crawlspace.fabric.FabricEvents;
import com.sablednah.crawlspace.fabric.event.*;

import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.fml.config.ModConfig;

/**
 * CrawlSpace: procedural roguelike dungeons.
 *
 * <p>Server-side only. The planner ({@code plan} package) has no Minecraft in
 * it at all; this class and the {@code neoforge} package are the only parts a
 * version port touches; {@code build} (blueprints by role) is pure too.</p>
 *
 * <p>FABRIC LINE: this is the entry point named in fabric.mod.json. It does what the Forge constructor does;
 * the events are the {@code fabric} package's.</p>
 */
public final class CrawlSpace implements ModInitializer {

    public static final String MODID = "crawlspace";
    public static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitialize() {
        CrawlWorldgen.register();
        ForgeConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.SERVER, CrawlConfig.SPEC);
        FabricEvents.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> CrawlCommands.register(dispatcher));
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return com.sablednah.crawlspace.neoforge.ThemeData.ID;
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                com.sablednah.crawlspace.neoforge.ThemeData.INSTANCE.onResourceManagerReload(manager);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Builds.tick();
            com.sablednah.crawlspace.neoforge.Crumbles.tick();
            com.sablednah.crawlspace.neoforge.Restamp.tick(server);
            com.sablednah.crawlspace.neoforge.Clock.tick(server);
            Bosses.tick(server.overworld().getGameTime());
            com.sablednah.crawlspace.neoforge.Powers.tick(server.overworld().getGameTime());
            com.sablednah.crawlspace.neoforge.Sentries.tick(server.overworld().getGameTime());
            com.sablednah.crawlspace.neoforge.SurvivalRooms.tick(server.overworld().getGameTime());
            com.sablednah.crawlspace.neoforge.Sleepers.tick(server.overworld().getGameTime());
            com.sablednah.crawlspace.neoforge.Forbidden.tick(server.overworld().getGameTime());
            com.sablednah.crawlspace.neoforge.Cubes.tick(server.overworld().getGameTime());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            com.sablednah.crawlspace.neoforge.Crumbles.clear();
            com.sablednah.crawlspace.neoforge.Restamp.clear();
            com.sablednah.crawlspace.neoforge.Clock.clear();
            com.sablednah.crawlspace.neoforge.IceBoards.clear();
            com.sablednah.crawlspace.neoforge.Shrines.clear();
            Builds.clear();
            Bosses.clear();
            com.sablednah.crawlspace.neoforge.Powers.clear();
            com.sablednah.crawlspace.neoforge.Sentries.clear();
            com.sablednah.crawlspace.neoforge.Altars.clear();
            com.sablednah.crawlspace.neoforge.TeleportMazes.clear();
            com.sablednah.crawlspace.neoforge.SurvivalRooms.clear();
            com.sablednah.crawlspace.neoforge.Sleepers.clear();
            com.sablednah.crawlspace.neoforge.Forbidden.clear();
            com.sablednah.crawlspace.neoforge.Cubes.clear();
            com.sablednah.crawlspace.neoforge.Seals.clear();
            com.sablednah.crawlspace.neoforge.ObjectiveRooms.clear();
            com.sablednah.crawlspace.neoforge.Arrivals.clear();
            com.sablednah.crawlspace.neoforge.Protection.clear();
            com.sablednah.crawlspace.neoforge.Triggers.clear();
            com.sablednah.crawlspace.neoforge.Mimics.clear();
        });
        EntityJoinLevelEvent.BUS.addListener(Bosses::onJoin);
        EntityJoinLevelEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onJoin);
        LivingAttackEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onHurt);
        LivingHurtEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onHurtAmount);
        LivingDeathEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onDeath);
        LivingDropsEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onDrops);
        EntityMobGriefingEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onGrief);
        FinalizeSpawnEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onSpawnerSpawn);
        MobSpawnEvent.SpawnPlacementCheck.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onSpawnPlacement);
        MobSpawnEvent.PositionCheck.BUS.addListener(com.sablednah.crawlspace.neoforge.Powers::onSpawnPosition);
        LivingAttackEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Clock::onHurt);
        LivingAttackEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Bestiary::onHurt);
        LivingAttackEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Sleepers::onHurt);
        EntityJoinLevelEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Sleepers::onJoin);
        PlayerInteractEvent.EntityInteract.BUS.addListener(com.sablednah.crawlspace.neoforge.Prisoners::onInteract);
        LivingAttackEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Prisoners::onHurt);
        LivingAttackEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Cubes::onHurt);
        EntityJoinLevelEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Cubes::onJoin);
        BlockEvent.BreakEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.ObjectiveRooms::onBreak);
        LivingAttackEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.ObjectiveRooms::onHurt);
        EntityJoinLevelEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.ObjectiveRooms::onItemJoin);
        PlayerInteractEvent.RightClickItem.BUS.addListener(com.sablednah.crawlspace.neoforge.Heroic::onUseItem);
        LivingExperienceDropEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Heroic::onExperience);
        LivingChangeTargetEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Bestiary::onTarget);
        PlayerInteractEvent.RightClickBlock.BUS.addListener(Triggers::onUse);
        BlockEvent.BreakEvent.BUS.addListener(Triggers::onBreak);
        EntityTravelToDimensionEvent.BUS.addListener(Triggers::onTravel);
        PlayerTickEvent.Post.BUS.addListener(Triggers::onTick);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(Triggers::onLogout);
        MobSpawnEvent.SpawnPlacementCheck.BUS.addListener(Triggers::onSpawnCheck);
        PlayerInteractEvent.LeftClickBlock.BUS.addListener(com.sablednah.crawlspace.neoforge.Protection::onLeftClick);
        BlockEvent.BreakEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Protection::onBreak);
        BlockEvent.EntityPlaceEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Protection::onPlace);
        ExplosionEvent.Detonate.BUS.addListener(com.sablednah.crawlspace.neoforge.Protection::onExplode);
        PistonEvent.Pre.BUS.addListener(com.sablednah.crawlspace.neoforge.Protection::onPiston);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(com.sablednah.crawlspace.neoforge.Protection::onLogout);
        ChunkEvent.Load.BUS.addListener(com.sablednah.crawlspace.neoforge.Restamp::onLoad);
        com.sablednah.crawlspace.neoforge.SelfTest.register(); // does nothing without -Dcrawlspace.selftest=true
    }
}
