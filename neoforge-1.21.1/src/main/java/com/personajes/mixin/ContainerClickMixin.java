package com.personajes.mixin;

import com.personajes.menu.CharacterMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Deja pulsar la pantalla de personajes estando en espectador.
 *
 * <p>Minecraft descarta en seco cualquier clic sobre un contenedor si el jugador es espectador: ni
 * siquiera llega a {@code clicked}, solo reenvía el contenido. Como aquí se elige personaje
 * precisamente en espectador —para que nadie pueda matarte mientras decides—, la pantalla quedaba
 * muerta: se veía, pero no respondía.
 *
 * <p>Se toca solo esa pregunta y solo cuando el menú abierto es el nuestro. Cualquier otro
 * contenedor sigue siendo intocable para un espectador, que es como debe ser.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ContainerClickMixin {
   @Shadow
   public ServerPlayer player;

   @Redirect(
      method = "handleContainerClick",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z")
   )
   private boolean personajes$letCharacterMenuThrough(ServerPlayer player) {
      return player.isSpectator() && !(player.containerMenu instanceof CharacterMenu);
   }
}
