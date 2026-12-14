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

        // 1. Открытие ClickGUI по RSHIFT и тики модулей
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openGuiKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new ClickGuiScreen());
                }
            }
            ModuleManager.onTick();
        });

        // 2. Интерактивное перетаскивание HUD-виджетов при открытом чате (ChatScreen)
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof ChatScreen)) return;

            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (event.button() == 0 && HudDragManager.onMouseClicked(event.x(), event.y(), event.button())) {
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
                if (HudDragManager.isDragging()) {
                    HudDragManager.onMouseReleased();
                    return false;
                }
                return true;
            });

            // Отрисовка всех HUD с подсветкой и подсказками в чате
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickDelta) -> {
                if (HudDragManager.isDragging()) {
                    if (client.mouseHandler.isLeftPressed()) {
                        HudDragManager.onMouseDragged(mouseX, mouseY);
                    } else {
                        HudDragManager.onMouseReleased();
                    }
                }
                HudDragManager.renderAllHudWidgets(graphics, mouseX, mouseY);
            });
        });

        // 3. Стандартный рендер всех включенных HUD поверх обычного интерфейса игры
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                (graphics, deltaTracker) -> {
                    if (MC.gui.screen() instanceof ClickGuiScreen
                            || MC.gui.screen() instanceof ChatScreen) {
                        return; // В ClickGUI и ChatScreen рендер выполняется с выделением и интерактивностью
                    }
                    for (Module m : ModuleManager.MODULES) {
                        if (m.isEnabled() && m.getCategory() == Module.Category.HUD) {
                            m.onRenderHud(graphics, deltaTracker);
                        }
                    }
                }
        );
    }
}
