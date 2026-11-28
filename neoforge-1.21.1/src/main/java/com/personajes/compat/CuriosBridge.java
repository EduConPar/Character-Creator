package com.personajes.compat;

import com.personajes.Personajes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/**
 * Los anillos, amuletos y reliquias de Curios, que son de cada personaje y no de la cuenta.
 *
 * <p>Curios no los guarda en el inventario normal sino en lo suyo, así que sin esto un personaje se
 * llevaría puestas las reliquias de otro. Se usa su API pública —{@code saveInventory} y
 * {@code loadInventory}—, que es la misma que usa él para guardarlas en disco.
 */
public final class CuriosBridge {
   private static Boolean present;

   private CuriosBridge() {
   }

   public static boolean available() {
      if (present == null) {
         present = ModList.get().isLoaded("curios");
      }

      return present;
   }

   public static ListTag save(ServerPlayer player) {
      if (!available()) {
         return new ListTag();
      }

      try {
         // El booleano es «vacíalos al guardar», NO «guárdalos todos». Con true, Curios recorre los
         // huecos poniéndolos a vacío después de serializarlos: leer el personaje le quitaba al
         // jugador lo que llevara puesto —el libro de hechizos, los anillos—, y solo volvía si
         // justo después alguien se los devolvía. Guardar tiene que ser leer y nada más.
         return CuriosApi.getCuriosInventory(player).map(handler -> handler.saveInventory(false)).orElseGet(ListTag::new);
      } catch (Throwable t) {
         Personajes.LOGGER.error("No se pudieron guardar los curios de {}", player.getGameProfile().getName(), t);
         return new ListTag();
      }
   }

   public static void load(ServerPlayer player, ListTag tag) {
      if (!available()) {
         return;
      }

      try {
         CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            // Vaciar primero: si el personaje nuevo lleva menos anillos que el anterior, los huecos
            // que no vengan en lo guardado se quedarían con lo de antes.
            empty(handler);
            if (!tag.isEmpty()) {
               handler.loadInventory(tag);
            }
         });
      } catch (Throwable t) {
         Personajes.LOGGER.error("No se pudieron devolver los curios de {}", player.getGameProfile().getName(), t);
      }
   }

   public static void clear(ServerPlayer player) {
      load(player, new ListTag());
   }

   /** Lo que lleva equipado, para tirarlo al suelo cuando el personaje muere del todo. */
   public static List<ItemStack> items(ServerPlayer player) {
      List<ItemStack> items = new ArrayList<>();
      if (!available()) {
         return items;
      }

      try {
         CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            IItemHandlerModifiable equipped = handler.getEquippedCurios();
            for (int i = 0; i < equipped.getSlots(); i++) {
               ItemStack stack = equipped.getStackInSlot(i);
               if (!stack.isEmpty()) {
                  items.add(stack.copy());
               }
            }
         });
      } catch (Throwable t) {
         Personajes.LOGGER.error("No se pudieron leer los curios de {}", player.getGameProfile().getName(), t);
      }

      return items;
   }

   /**
    * Rescate para quien perdió sus curios con la versión que los vaciaba al guardar.
    *
    * <p>Solo actúa si el jugador llega <b>sin nada</b> puesto y en su personaje había algo guardado:
    * entonces lo de antes manda. Si se los quitó él a propósito, lo guardado también está vacío y
    * esto no hace nada.
    *
    * @return lo que se le ha devuelto, vacío si no hubo nada que devolver.
    */
   public static List<ItemStack> rescue(ServerPlayer player, ListTag stored) {
      if (!available() || stored == null || stored.isEmpty() || !items(player).isEmpty()) {
         return List.of();
      }

      load(player, stored);
      return items(player);
   }

   private static void empty(ICuriosItemHandler handler) {
      IItemHandlerModifiable equipped = handler.getEquippedCurios();
      for (int i = 0; i < equipped.getSlots(); i++) {
         equipped.setStackInSlot(i, ItemStack.EMPTY);
      }
   }
}
