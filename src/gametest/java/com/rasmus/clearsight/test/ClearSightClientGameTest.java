package com.rasmus.clearsight.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.rasmus.clearsight.FrozenFrame;
import com.rasmus.clearsight.config.ClearSightConfig;
import java.lang.reflect.Field;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

/** Every feature switched on through the situations it is for, and the kept picture during a server switch. */
public class ClearSightClientGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.waitTicks(20);
            scenes(context, world, "vanilla");
            context.runOnClient(client -> everything(true));
            scenes(context, world, "clear");
            keptPicture(context, world);
        }
    }

    private static void everything(boolean on) {
        try {
            for (Field field : ClearSightConfig.class.getFields()) {
                if (field.getType() == boolean.class) {
                    field.setBoolean(ClearSightConfig.get(), on);
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        ClearSightConfig.get().fireOverlayHeight = 40;
        ClearSightConfig.get().shieldHeight = 40;
    }

    private static void scenes(ClientGameTestContext context, TestSingleplayerContext world, String name) {
        var server = world.getServer();
        server.runCommand("gamemode survival @p");
        server.runCommand("effect give @p resistance 1000 4 true");
        server.runCommand("weather thunder");
        server.runCommand("effect give @p blindness 1000 0");
        server.runCommand("item replace entity @p armor.head with carved_pumpkin");
        server.runCommand("item replace entity @p weapon.offhand with shield");
        context.waitTicks(60);
        context.takeScreenshot("clearsight-" + name + "-blind-rain");
        server.runCommand("effect clear @p blindness");
        server.runCommand("item replace entity @p armor.head with air");
        server.runCommand("effect give @p nausea 5 0");
        server.runCommand("effect give @p darkness 5 0");
        server.runCommand("damage @p 1");
        context.waitTicks(40);
        context.takeScreenshot("clearsight-" + name + "-dark");
        server.runCommand("effect clear @p");
        server.runCommand("effect give @p fire_resistance 1000 0 true");
        server.runCommand("execute in the_nether run tp @p 0 100 0");
        server.runCommand("execute in the_nether run fill -2 99 -2 2 102 2 lava");
        context.waitTicks(100);
        context.takeScreenshot("clearsight-" + name + "-lava");
        server.runCommand("execute in overworld run tp @p 0.5 -60 0.5");
        server.runCommand("execute in overworld run fill -2 -60 -2 2 -57 2 water");
        context.waitTicks(60);
        context.takeScreenshot("clearsight-" + name + "-water");
        server.runCommand("fill -2 -60 -2 2 -57 2 air");
        server.runCommand("weather clear");
        server.runCommand("effect clear @p");
        context.waitTicks(20);
        context.getInput().pressKey(InputConstants.KEY_E);
        context.waitTicks(10);
        context.takeScreenshot("clearsight-" + name + "-inventory");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);
    }

    /** Sends the player back to the configuration phase, as a server network does when switching. */
    private static void keptPicture(ClientGameTestContext context, TestSingleplayerContext world) {
        context.takeScreenshot("clearsight-switch-before");
        world.getServer().runOnServer(server ->
                server.getPlayerList().getPlayers().getFirst().connection.switchToConfig());
        context.waitFor(client -> client.level == null);
        context.waitTicks(5);
        context.takeScreenshot("clearsight-switch-during");
        check(context.computeOnClient(client -> FrozenFrame.drawable()), "the last picture must be kept");
        world.getServer().runOnServer(server -> server.getConnection().getConnections().forEach(connection -> {
            if (connection.getPacketListener() instanceof ServerConfigurationPacketListenerImpl listener) {
                listener.returnToWorld();
            }
        }));
        context.waitFor(client -> client.level != null, 600);
        context.waitTicks(40);
        context.takeScreenshot("clearsight-switch-after");
        check(!context.computeOnClient(client -> FrozenFrame.drawable()), "and be freed once the world is back");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
