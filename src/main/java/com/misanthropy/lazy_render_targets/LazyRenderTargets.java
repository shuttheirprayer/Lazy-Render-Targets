package com.misanthropy.lazy_render_targets;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(LazyRenderTargets.MOD_ID)
public final class LazyRenderTargets {
    public static final String MOD_ID = "lazy_render_targets";
    public static final Logger LOGGER = LoggerFactory.getLogger("Lazy Render Targets");

    private static final boolean SELF_TEST = Boolean.getBoolean("lazy_render_targets.selftest");
    private static int ticks;

    public LazyRenderTargets(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modBus.addListener(LazyRenderTargets::config);
            NeoForge.EVENT_BUS.addListener(LazyRenderTargets::tick);
        }
    }

    private static void config(ModConfigEvent event) {
        if (event.getConfig().getSpec() == Config.SPEC) {
            Config.apply();
        }
    }

    private static void tick(ClientTickEvent.Post event) {
        LazyTargets.clock = System.nanoTime();
        ticks++;
        if (ticks % 20 == 0) {
            LazyTargets.sweep();
        }
        if (SELF_TEST && ticks % 1200 == 900) {
            LOGGER.info("Self test: forced {} idle targets into memory", LazyTargets.allocateAll());
        }
        if (ticks == 2400 || LazyTargets.log && ticks % 1200 == 0) {
            LOGGER.info(LazyTargets.status());
        }
    }
}
