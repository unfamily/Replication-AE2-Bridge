package net.unfamily.repae2bridge.compat.rei;

import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

import net.unfamily.repae2bridge.Config;
import net.unfamily.repae2bridge.RepAE2Bridge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side safety net for REI on dedicated servers.
 * <p>
 * REI 26.x Server Display Sync delivers our displays registered by
 * {@code RepAE2BridgeReiCommonPlugin} on the server, so the client plugin no longer
 * registers displays itself (that would duplicate them in single player). However,
 * if the sync packet never arrives for the current session (server without REI but
 * client expecting it, or a proxy stripping custom payloads), the Matter Foundry
 * category would stay empty forever.
 * <p>
 * The check is deliberately delayed: REI's DisplaySyncPacket and NeoForge's recipe
 * payload both arrive during login, in no guaranteed order, so deciding right at
 * {@link RecipesReceivedEvent} could race the sync packet. We wait a grace period
 * after login and register locally only if the category is still empty.
 */
@EventBusSubscriber(modid = RepAE2Bridge.MOD_ID, value = Dist.CLIENT)
public final class ReiDisplaySyncGuard {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReiDisplaySyncGuard.class);

    /** Ticks to wait after login before concluding that no sync is coming. */
    private static final int GRACE_TICKS = 200;

    private static volatile boolean checkPending = false;
    private static volatile long deadlineTick = Long.MAX_VALUE;
    private static volatile boolean displaysRegisteredLocally = false;

    private ReiDisplaySyncGuard() {
    }

    @SubscribeEvent
    public static void onRecipesReceived(RecipesReceivedEvent event) {
        if (!net.neoforged.fml.ModList.get().isLoaded("roughlyenoughitems")) {
            return;
        }
        if (displaysRegisteredLocally) {
            return;
        }
        // Start (or extend) the grace window; deadline measured on client ticks.
        deadlineTick = net.minecraft.client.Minecraft.getInstance().level == null
                ? Long.MAX_VALUE
                : currentTick() + GRACE_TICKS;
        checkPending = true;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!checkPending) {
            return;
        }
        if (currentTick() < deadlineTick) {
            return;
        }
        checkPending = false;
        if (countMissingDisplays() > 0) {
            registerLocally();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        checkPending = false;
        deadlineTick = Long.MAX_VALUE;
        displaysRegisteredLocally = false;
    }

    private static long currentTick() {
        return net.minecraft.client.Minecraft.getInstance().level != null
                ? net.minecraft.client.Minecraft.getInstance().level.getGameTime()
                : 0L;
    }

    private static int countMissingDisplays() {
        try {
            DisplayRegistry registry = DisplayRegistry.getInstance();
            var rows = registry.getAll().get(MatterFoundryReiCategory.CATEGORY_ID);
            int present = rows == null ? 0 : rows.size();
            int expected = net.unfamily.repae2bridge.compat.FoundryRecipeLists.collect().size();
            return Math.max(0, expected - present);
        } catch (Throwable t) {
            if (Config.matterFoundryLogging) {
                LOGGER.debug("RepAE2Bridge: REI display sync check skipped", t);
            }
            return 0;
        }
    }

    private static void registerLocally() {
        displaysRegisteredLocally = true;
        try {
            DisplayRegistry registry = DisplayRegistry.getInstance();
            for (var holder : net.unfamily.repae2bridge.compat.FoundryRecipeLists.collect()) {
                registry.add(new MatterFoundryReiDisplay(holder));
            }
            if (Config.matterFoundryLogging) {
                LOGGER.info("RepAE2Bridge: REI display sync missing; registered Foundry displays locally");
            }
        } catch (Throwable t) {
            LOGGER.warn("RepAE2Bridge: local REI display fallback failed", t);
        }
    }
}
