package com.personajes.client;

/**
 * Si al personaje que llevo le queda una vida. Lo dice el servidor; el cliente solo lo recuerda para
 * que el mixin de los corazones sepa qué pintar.
 */
public final class LastLifeState {
   private static boolean lastLife;

   private LastLifeState() {
   }

   public static void set(boolean value) {
      lastLife = value;
   }

   public static boolean lastLife() {
      return lastLife;
   }
}
