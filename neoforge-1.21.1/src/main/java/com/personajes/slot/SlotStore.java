package com.personajes.slot;

import com.personajes.Personajes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Dónde viven los personajes: un fichero NBT por jugador dentro del mundo.
 *
 * <p>Un fichero por jugador y no uno grande a propósito: cada personaje lleva su inventario entero,
 * y con veinte jugadores eso es un fichero de varios megas que habría que reescribir cada vez que
 * alguien cambia de slot. Así solo se toca el del que juega, y un fichero roto se lleva por delante
 * a un jugador, no al servidor entero.
 */
public final class SlotStore {
   private static final Map<UUID, PlayerSlots> CACHE = new HashMap<>();
   private static Path directory;

   private SlotStore() {
   }

   public static void open(MinecraftServer server) {
      directory = server.getWorldPath(LevelResource.ROOT).resolve("personajes");
      CACHE.clear();
      try {
         Files.createDirectories(directory);
      } catch (IOException e) {
         Personajes.LOGGER.error("No se pudo crear {}", directory, e);
      }
   }

   /** Escribe en disco todo lo que haya en memoria, sin cerrar nada. */
   public static void flush() {
      CACHE.keySet().forEach(SlotStore::save);
   }

   /**
    * Se cierra con el servidor ya parado, no antes.
    *
    * <p>Esto se llamaba al empezar el apagado, y era un agujero de los gordos: Minecraft guarda y
    * desconecta a los jugadores <b>después</b> de avisar de que se para, así que todo lo que se
    * guardaba en ese rato —el cuerpo de cada uno al desconectar— se escribía en un almacén ya
    * cerrado y se perdía. Un /stop normal borraba la partida de la tarde.
    */
   public static void close() {
      flush();
      CACHE.clear();
      directory = null;
   }

   /** Si el almacén está en pie. Con el servidor parado no hay dónde escribir. */
   public static boolean open() {
      return directory != null;
   }

   public static PlayerSlots get(UUID player) {
      return CACHE.computeIfAbsent(player, SlotStore::read);
   }

   private static PlayerSlots read(UUID player) {
      Path file = fileOf(player);
      if (file == null || !Files.exists(file)) {
         return new PlayerSlots();
      }

      try {
         CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
         return PlayerSlots.load(tag);
      } catch (IOException | RuntimeException e) {
         Personajes.LOGGER.error("No se pudieron leer los personajes de {}", player, e);
         return new PlayerSlots();
      }
   }

   public static void save(UUID player) {
      Path file = fileOf(player);
      PlayerSlots slots = CACHE.get(player);
      if (slots == null) {
         return;
      }

      if (file == null) {
         // Que se vea en el log si alguna vez vuelve a pasar: un guardado sin sitio donde guardar es
         // un personaje perdido, y en silencio no hay forma de enterarse.
         Personajes.LOGGER.error("Se intentó guardar el personaje de {} con el almacén cerrado", player);
         return;
      }

      try {
         // Se escribe aparte y se mueve encima: si se corta la luz a medias, el fichero viejo sigue
         // entero. Aquí se pierde un personaje si sale mal, así que más vale.
         Path temp = file.resolveSibling(file.getFileName() + ".tmp");
         NbtIo.writeCompressed(slots.save(), temp);
         Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException e) {
         Personajes.LOGGER.error("No se pudieron guardar los personajes de {}", player, e);
      }
   }

   private static Path fileOf(UUID player) {
      return directory == null ? null : directory.resolve(player + ".dat");
   }
}
