package com.personajes.compat;

import com.personajes.Personajes;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/**
 * La puerta a warMod. Todo lo que este mod sabe de clases y árboles pasa por aquí.
 *
 * <p>Está aislado en una clase para que el resto del mod no toque nunca las clases de warMod: si
 * algún día no está instalado, esto devuelve valores vacíos en vez de tumbar el arranque. Los
 * personajes seguirían funcionando —inventario, spawn, vidas—, solo que sin clase.
 */
public final class WarModBridge {
   private static Boolean present;

   private WarModBridge() {
   }

   public static boolean available() {
      if (present == null) {
         present = check();
      }

      return present;
   }

   /**
    * No basta con que warMod esté: tiene que ser uno que traiga la API.
    *
    * <p>Los dos jars se llaman igual, así que es fácil dejar en el servidor una versión anterior sin
    * {@code com.warmod.api.CharacterApi}. Antes eso reventaba el arranque entero con un
    * NoClassDefFoundError; ahora se queda sin clases ni árboles y lo dice bien claro en el log, que
    * es un servidor vivo en vez de uno que no levanta.
    */
   private static boolean check() {
      if (!ModList.get().isLoaded("warmod")) {
         return false;
      }

      try {
         Class.forName("com.warmod.api.CharacterApi");
         return true;
      } catch (Throwable t) {
         Personajes.LOGGER.error(
            "warMod está instalado pero es una versión sin com.warmod.api.CharacterApi. "
               + "Sube el warmod al día o los personajes se quedarán sin clase ni árbol de habilidades.", t
         );
         return false;
      }
   }

   public static List<String> classIds() {
      return available() ? com.warmod.api.CharacterApi.classIds() : List.of();
   }

   public static Optional<String> classLabel(String classId) {
      return available() ? com.warmod.api.CharacterApi.classLabel(classId) : Optional.empty();
   }

   public static Optional<net.minecraft.world.item.Item> classIcon(String classId) {
      return available() ? com.warmod.api.CharacterApi.classIcon(classId) : Optional.empty();
   }

   public static double classHearts(String classId) {
      return available() ? com.warmod.api.CharacterApi.classHearts(classId) : 10.0;
   }

   public static Optional<String> classOf(ServerPlayer player) {
      return available() ? com.warmod.api.CharacterApi.classOf(player) : Optional.empty();
   }

   public static boolean chooseClass(ServerPlayer player, String classId, boolean withKit) {
      return available() && com.warmod.api.CharacterApi.chooseClass(player, classId, withKit);
   }

   /** Con el arma y los hechizos que eligió en la pantalla de clase; warMod ya los ha comprobado. */
   public static boolean chooseClass(ServerPlayer player, String classId, boolean withKit, String weapon, List<String> spells) {
      return available() && com.warmod.api.CharacterApi.chooseClass(player, classId, withKit, weapon, spells);
   }

   /**
    * Abre encima de la página de clases la pantalla de FancyMenu que tenga configurada warMod. Si no
    * hay ninguna, o el cliente no puede, se queda el cofre.
    */
   public static void openClassScreen(ServerPlayer player) {
      if (available()) {
         com.warmod.api.CharacterApi.openClassScreen(player);
      }
   }

   /** Clase de un personaje guardado, a partir de su bloque de warMod. */
   public static Optional<String> classOf(CompoundTag tag) {
      return available() ? com.warmod.api.CharacterApi.classOf(tag) : Optional.empty();
   }

   /** Nivel de un personaje guardado (hoy, sus puntos de habilidad ganados). */
   public static int level(CompoundTag tag) {
      return available() ? com.warmod.api.CharacterApi.level(tag) : 0;
   }

   /** Le manda al cliente los huecos para la pantalla de selección de FancyMenu. */
   public static void sendCharacterSlots(ServerPlayer player, List<com.warmod.api.CharacterPreview> slots) {
      if (available()) {
         com.warmod.api.CharacterApi.sendCharacterSlots(player, slots);
      }
   }

   /** Lo que hacer con una elección de {@code /clase elegir}: ver {@link #onClassChosen}. */
   @FunctionalInterface
   public interface ClassChoice {
      boolean choose(ServerPlayer player, String classId, String weapon, List<String> spells);
   }

   /**
    * Se queda con las elecciones de {@code /clase elegir}, que es lo que manda la pantalla de clase de
    * FancyMenu. warMod comprueba el arma y los hechizos y nos las pasa para crear el personaje.
    */
   public static void onClassChosen(ClassChoice handler) {
      if (available()) {
         com.warmod.api.CharacterApi.onClassChosen(handler::choose);
      }
   }

   public static CompoundTag export(ServerPlayer player) {
      return available() ? com.warmod.api.CharacterApi.export(player) : new CompoundTag();
   }

   public static void restore(ServerPlayer player, CompoundTag tag) {
      if (available()) {
         com.warmod.api.CharacterApi.restore(player, tag);
      }
   }

   public static void wipe(ServerPlayer player) {
      if (available()) {
         com.warmod.api.CharacterApi.wipe(player);
      }
   }

   /** Avisa cuando el jugador gana un punto de habilidad: es lo que devuelve el corazón perdido. */
   public static void onPointGained(Consumer<ServerPlayer> listener) {
      if (available()) {
         com.warmod.api.CharacterApi.onPointGained(listener);
      } else {
         Personajes.LOGGER.warn("warMod no está: nadie podrá recuperar la vida perdida ganando un punto");
      }
   }
}
