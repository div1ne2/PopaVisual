package com.example.client.mixin;

import com.example.client.ChatCommands;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перехват клиентских команд до отправки пакета.
 * Меньшие order и priority = обработчик в HEAD выполняется раньше чужих.
 */
@Mixin(value = ClientPacketListener.class, priority = 900)
public abstract class ChatCommandMixin {

    @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true, order = 100)
    private void popavisuals$onSendChat(String content, CallbackInfo ci) {
        if (ChatCommands.handle(content)) ci.cancel();
    }
}
