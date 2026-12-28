package com.example.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

/** Единая точка разбора клиентских команд из чата. */
public final class ChatCommands {

    private static final Logger LOG = LoggerFactory.getLogger("PopaVisuals/Commands");

    private ChatCommands() {}

    /** true = это команда мода, на сервер она уходить не должна. */
    public static boolean handle(String content) {
        String message = content.trim();
        // сравниваем первое слово целиком: ".fine" не должно считаться командой ".f"
        String prefix = message.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);

        switch (prefix) {
            case ".cfg", ".config", ".friend", ".f", ".wp", ".waypoint" -> {}
            default -> {
                return false;
            }
        }

        // даже при ошибке команда не должна попасть в общий чат
        try {
            switch (prefix) {
                case ".cfg", ".config" -> ConfigManager.onCommand(message);
                case ".friend", ".f" -> FriendManager.onCommand(message);
                default -> {
                    for (Module m : ModuleManager.MODULES) {
                        if (m instanceof Waypoints waypoints) {
                            waypoints.onCommand(message);
                            break;
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOG.error("Ошибка команды {}", message, e);
        }
        return true;
    }
}
