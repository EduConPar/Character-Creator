package com.personajes.api;

import com.personajes.slot.SlotManager;
import com.personajes.slot.SlotStore;
import java.util.UUID;

/**
 * Lo que otros mods pueden preguntarle a personajes. Son métodos estáticos para que se puedan llamar
 * por reflexión sin depender del jar (así lo hace bounty).
 */
public final class PersonajesApi {
   private PersonajesApi() {
   }

   /**
    * Si el personaje del jugador tiene la protección de personaje nuevo: ni recibe ni hace daño a
    * otros jugadores. Vale también para jugadores desconectados. Sin servidor abierto, false.
    */
   public static boolean isProtected(UUID player) {
      return SlotStore.open() && SlotManager.isProtected(player);
   }
}
