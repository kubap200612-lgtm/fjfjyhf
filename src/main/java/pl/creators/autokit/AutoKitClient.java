package pl.creators.autokit;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AutoKitClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("autokit");

    private static AutoKitConfig config;
    private static KitBot bot;

    private static KeyBinding toggleKey, longerKey, shorterKey, nowKey;

    @Override
    public void onInitializeClient() {
        config = AutoKitConfig.load();
        bot = new KitBot(config);

        toggleKey = reg("key.autokit.toggle", GLFW.GLFW_KEY_K);
        longerKey = reg("key.autokit.longer", GLFW.GLFW_KEY_KP_ADD);
        shorterKey = reg("key.autokit.shorter", GLFW.GLFW_KEY_KP_SUBTRACT);
        nowKey = reg("key.autokit.now", GLFW.GLFW_KEY_UNKNOWN);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) bot.setEnabled(!bot.isEnabled());
            while (longerKey.wasPressed()) bot.addInterval(15);
            while (shorterKey.wasPressed()) bot.addInterval(-15);
            while (nowKey.wasPressed()) bot.claimNow();
            bot.tick(client);
        });

        HudRenderCallback.EVENT.register((ctx, tickCounter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!config.hud || mc.options.hudHidden || mc.player == null) return;
            String t = bot.hudText();
            if (t != null) ctx.drawTextWithShadow(mc.textRenderer, t, 4, 4, 0xFFFFFF);
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("autokit")
                .executes(c -> { status(); return 1; })
                .then(ClientCommandManager.literal("on").executes(c -> { bot.setEnabled(true); return 1; }))
                .then(ClientCommandManager.literal("off").executes(c -> { bot.setEnabled(false); return 1; }))
                .then(ClientCommandManager.literal("teraz").executes(c -> { bot.claimNow(); return 1; }))
                .then(ClientCommandManager.literal("hud").executes(c -> {
                    config.hud = !config.hud;
                    config.save();
                    KitBot.msg("HUD: " + (config.hud ? "§awł." : "§cwył."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("czas")
                    .then(ClientCommandManager.argument("sekundy",
                            IntegerArgumentType.integer(AutoKitConfig.MIN_INTERVAL, AutoKitConfig.MAX_INTERVAL))
                        .executes(c -> { bot.setInterval(IntegerArgumentType.getInteger(c, "sekundy")); return 1; })))
                .then(ClientCommandManager.literal("dluzej")
                    .then(ClientCommandManager.argument("sekundy", IntegerArgumentType.integer(1, 3600))
                        .executes(c -> { bot.addInterval(IntegerArgumentType.getInteger(c, "sekundy")); return 1; })))
                .then(ClientCommandManager.literal("krocej")
                    .then(ClientCommandManager.argument("sekundy", IntegerArgumentType.integer(1, 3600))
                        .executes(c -> { bot.addInterval(-IntegerArgumentType.getInteger(c, "sekundy")); return 1; })))
                .then(ClientCommandManager.literal("opoznienie")
                    .then(ClientCommandManager.argument("ticki", IntegerArgumentType.integer(1, 40))
                        .executes(c -> {
                            config.clickDelayTicks = IntegerArgumentType.getInteger(c, "ticki");
                            config.save();
                            KitBot.msg("Odstęp między kliknięciami: §f" + config.clickDelayTicks + " ticków");
                            return 1;
                        })))
            ));

        LOGGER.info("AutoKit by CreatorS załadowany");
    }

    private static void status() {
        KitBot.msg((bot.isEnabled() ? "§awłączony" : "§cwyłączony") + " §7| co §f" + KitBot.formatTime(config.intervalSeconds)
            + " §7| komendy: on, off, teraz, czas <s>, dluzej <s>, krocej <s>, opoznienie <ticki>, hud");
    }

    private static KeyBinding reg(String id, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(id, InputUtil.Type.KEYSYM, key, "category.autokit"));
    }
}
