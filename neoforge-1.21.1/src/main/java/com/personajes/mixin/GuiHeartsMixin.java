package com.personajes.mixin;

import com.personajes.client.LastLifeState;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.level.storage.LevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Los corazones de hardcore cuando al personaje le queda una vida, aunque el mundo no sea hardcore.
 *
 * <p>Minecraft decide la textura con una sola pregunta dentro de {@code renderHearts}: si el mundo
 * es hardcore. Se responde que sí también cuando el servidor nos ha dicho que estamos a una vida, y
 * el resto del dibujado se queda igual.
 */
@Mixin(Gui.class)
public abstract class GuiHeartsMixin {
   @Redirect(
      method = "renderHearts",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/LevelData;isHardcore()Z")
   )
   private boolean personajes$lastLifeLooksHardcore(LevelData levelData) {
      return levelData.isHardcore() || LastLifeState.lastLife();
   }
}
