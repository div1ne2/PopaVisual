package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;

public class ExampleModClient implements ClientModInitializer {

    public static final String MOD_ID = "popavisuals";
    public static final Minecraft MC = Minecraft.getInstance();

    private static KeyMapping openGuiKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main")
        );

        openGuiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.popavisuals.open_gui",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_RSHIFT,
                category
        ));

        ModuleManager.init();
        GlassBlur.init();
        HudDragManager.load();
        CosmeticsFeatureRenderer.register();
        TrajectoryRenderer.register(ModuleManager.trajectories());
        CombatTracker.register();
        ConfigManager.init();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openGuiKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new ClickGuiScreen());
                }
            }
            ModuleManager.onTick();
        });

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof ClickGuiScreen) {
                ScreenEvents.remove(screen).register(s -> ConfigManager.save());
                return;
            }
            if (!(screen instanceof ChatScreen)) return;

            HudDragManager.onChatOpened();

            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                int b = event.button();
                if ((b == InputConstants.MOUSE_BUTTON_LEFT || b == InputConstants.MOUSE_BUTTON_MIDDLE)
                        && HudDragManager.onMouseClicked(event.x(), event.y(), b)) {
                    return false;
                }
                return true;
            });

            ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dragX, dragY) -> {
                if (HudDragManager.isDragging()) {
                    HudDragManager.onMouseDragged(event.x(), event.y());
                    return false;
                }
                return true;
            });

            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                        && HudDragManager.onMouseReleased()) {
                    return false;
                }
                return true;
            });

            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontalAmount, verticalAmount) ->
                    !HudDragManager.onMouseScrolled(mouseX, mouseY, verticalAmount));

            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickDelta) ->
                    HudDragManager.renderAllHudWidgets(graphics, mouseX, mouseY));

            ScreenEvents.remove(screen).register(s -> HudDragManager.cancel());
        });

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                (graphics, deltaTracker) -> {
                    if (MC.gui.screen() instanceof ClickGuiScreen
                            || MC.gui.screen() instanceof ChatScreen) {
                        return;
                    }
                    for (int i = 0, n = ModuleManager.HUD_MODULES.size(); i < n; i++) {
                        Module m = ModuleManager.HUD_MODULES.get(i);
                        if (m.isEnabled()) HudDragManager.renderScaled(graphics, m, deltaTracker);
                    }
                }
        );
    }
}
