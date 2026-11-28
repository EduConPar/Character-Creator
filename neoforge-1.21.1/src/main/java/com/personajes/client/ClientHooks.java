package com.personajes.client;

import com.personajes.Personajes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Al salir del servidor se olvida el estado, o el siguiente mundo heredaría los corazones rojos. */
@EventBusSubscriber(modid = Personajes.MOD_ID, value = Dist.CLIENT)
public final class ClientHooks {
   private ClientHooks() {
   }

   @SubscribeEvent
   public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
      LastLifeState.set(false);
   }
}
