package com.personajes.compat;

import com.personajes.Personajes;
import lain.mods.cos.api.CosArmorAPI;
import lain.mods.cos.api.inventory.CAStacksBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * La armadura cosmética, que también es de cada personaje.
 *
 * <p>Cosmetic Armor no la guarda en el jugador sino en un fichero suyo por UUID, así que hay que
 * leerla y escribirla por su API. Se guarda entera con {@code serializeNBT}: las piezas, lo que esté
 * oculto y las marcas de piel, para que un personaje no herede el disfraz de otro.
 */
public final class CosmeticBridge {
   private static Boolean present;

   private CosmeticBridge() {
   }

   public static boolean available() {
      if (present == null) {
         present = ModList.get().isLoaded("cosmeticarmorreworkedforked");
      }

      return present;
   }

   public static CompoundTag save(ServerPlayer player) {
      if (!available()) {
         return new CompoundTag();
      }

      try {
         return CosArmorAPI.getCAStacks(player.getUUID()).serializeNBT(player.level().registryAccess());
      } catch (Throwable t) {
         Personajes.LOGGER.error("No se pudo guardar la cosmética de {}", player.getGameProfile().getName(), t);
         return new CompoundTag();
      }
   }

   public static void load(ServerPlayer player, CompoundTag tag) {
      if (!available()) {
         return;
      }

      try {
         CAStacksBase stacks = CosArmorAPI.getCAStacks(player.getUUID());
         // Vaciar antes: lo guardado puede no traer todas las piezas y se quedarían las del anterior.
         for (int i = 0; i < stacks.getSlots(); i++) {
            stacks.setStackInSlot(i, ItemStack.EMPTY);
         }

         if (!tag.isEmpty()) {
            stacks.deserializeNBT(player.level().registryAccess(), tag);
         }
      } catch (Throwable t) {
         Personajes.LOGGER.error("No se pudo devolver la cosmética de {}", player.getGameProfile().getName(), t);
      }
   }

   /**
    * Las piezas cosméticas que se ven de un disfraz guardado, por índice de armadura (0 botas … 3 casco).
    * Vacía en las que no hay pieza o están puestas como «piel» (que esconde también la armadura).
    *
    * @return null si ese hueco no tiene nada que decir: sin el mod o sin datos
    */
   public static ItemStack[] visible(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
      if (!available() || tag == null || tag.isEmpty()) {
         return null;
      }

      try {
         CAStacksBase stacks = new CAStacksBase(4);
         stacks.deserializeNBT(registries, tag);
         ItemStack[] out = new ItemStack[4];
         for (int i = 0; i < 4; i++) {
            out[i] = i < stacks.getSlots() && !stacks.isSkinArmor(i) ? stacks.getStackInSlot(i).copy() : ItemStack.EMPTY;
         }

         return out;
      } catch (Throwable t) {
         Personajes.LOGGER.error("No se pudo leer una cosmética guardada", t);
         return null;
      }
   }

   public static void clear(ServerPlayer player) {
      load(player, new CompoundTag());
   }

   /**
    * Lo que lleva de disfraz, para tirarlo al suelo cuando el personaje muere del todo.
    *
    * <p>Hace falta porque al morir se le vacían las piezas —si no, Cosmetic Armor las suelta él por
    * su cuenta en {@code LivingDropsEvent} y el jugador acaba con dos: las del suelo y las que este
    * mod le devuelve al reaparecer—. Vaciadas, quien decide si caen o no es este mod.
    */
   public static java.util.List<ItemStack> items(ServerPlayer player) {
      java.util.List<ItemStack> items = new java.util.ArrayList<>();
      if (!available()) {
         return items;
      }

      try {
         CAStacksBase stacks = CosArmorAPI.getCAStacks(player.getUUID());
         for (int i = 0; i < stacks.getSlots(); i++) {
            ItemStack stack = stacks.getStackInSlot(i);
            if (!stack.isEmpty()) {
               items.add(stack.copy());
            }
         }
      } catch (Throwable t) {
         Personajes.LOGGER.error("No se pudo leer la cosmética de {}", player.getGameProfile().getName(), t);
      }

      return items;
   }
}
