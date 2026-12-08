package com.personajes.slot;

import com.personajes.compat.CosmeticBridge;
import com.personajes.compat.WarModBridge;
import com.personajes.perm.SlotLimits;
import com.warmod.api.CharacterPreview;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Lo que se enseña de cada hueco en la pantalla de selección de FancyMenu: bloqueado, vacío u ocupado,
 * y de cada personaje su clase, su nivel y lo que llevaba al desconectarse.
 *
 * <p>Sale de lo guardado de cada hueco, que es lo que tenía al salir: la pantalla se abre al entrar,
 * antes de que el jugador se meta en ninguno.
 */
public final class SlotPreviews {
   /** Cuántos huecos se mandan. La pantalla enseña los que quiera; los que pasen del límite van bloqueados. */
   public static final int SHOWN = 8;

   private SlotPreviews() {
   }

   public static void send(ServerPlayer player) {
      if (!WarModBridge.available()) {
         return;
      }

      try {
         WarModBridge.sendCharacterSlots(player, build(player));
      } catch (Throwable t) {
         com.personajes.Personajes.LOGGER.error("No se pudo preparar la vista de huecos de {}", player.getGameProfile().getName(), t);
      }
   }

   /**
    * Lo mismo para la pantalla que pinta este mod (ver {@code client.SelectionScreen}): no pasa por
    * warMod, y al llegar abre la pantalla encima del cofre con ese id.
    */
   public static void sendNative(ServerPlayer player, int containerId) {
      try {
         net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
            player, new com.personajes.net.SlotsPayload(containerId, views(player)));
      } catch (RuntimeException | LinkageError e) {
         com.personajes.Personajes.LOGGER.error("No se pudo preparar la vista de huecos de {}", player.getGameProfile().getName(), e);
      }
   }

   private static List<com.personajes.net.SlotsPayload.Entry> views(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      int limit = SlotLimits.limit(player);
      HolderLookup.Provider registries = player.level().registryAccess();
      List<com.personajes.net.SlotsPayload.Entry> out = new ArrayList<>();
      for (int i = 0; i < SHOWN; i++) {
         int number = i + 1;
         if (i >= limit) {
            out.add(com.personajes.net.SlotsPayload.Entry.bare(number, com.personajes.net.SlotsPayload.LOCKED));
            continue;
         }

         CharacterSlot slot = slots.slot(i);
         if (!slot.sealed || !slot.hasClass()) {
            out.add(com.personajes.net.SlotsPayload.Entry.bare(number, com.personajes.net.SlotsPayload.EMPTY));
            continue;
         }

         ItemStack[] worn = worn(slot.body, registries);
         String classId = WarModBridge.classOf(slot.warmod).orElse("");
         out.add(new com.personajes.net.SlotsPayload.Entry(
            number, com.personajes.net.SlotsPayload.TAKEN, classId, WarModBridge.classLabel(classId).orElse(""),
            WarModBridge.level(slot.warmod), slot.lastLife, List.of(worn[3], worn[2], worn[1], worn[0], worn[4], worn[5])
         ));
      }

      return out;
   }

   private static List<CharacterPreview> build(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      int limit = SlotLimits.limit(player);
      HolderLookup.Provider registries = player.level().registryAccess();
      List<CharacterPreview> out = new ArrayList<>();
      for (int i = 0; i < SHOWN; i++) {
         int number = i + 1;
         if (i >= limit) {
            out.add(CharacterPreview.locked(number));
            continue;
         }

         CharacterSlot slot = slots.slot(i);
         // Sellado sin clase es el personaje de siempre al que le falta elegirla: en la pantalla es un
         // hueco por crear, y crearlo lleva a la elección de clase sin tocarle nada.
         if (!slot.sealed || !slot.hasClass()) {
            out.add(CharacterPreview.empty(number));
            continue;
         }

         ItemStack[] worn = worn(slot.body, registries);
         out.add(new CharacterPreview(
            number, CharacterPreview.TAKEN, WarModBridge.classOf(slot.warmod).orElse(""), WarModBridge.level(slot.warmod),
            worn[3], worn[2], worn[1], worn[0], worn[4], worn[5]
         ));
      }

      return out;
   }

   /**
    * Lo que se le ve puesto a un cuerpo guardado: botas, grebas, peto, casco, mano y mano izquierda.
    * Una pieza cosmética tapa la armadura de debajo, igual que en el juego.
    */
   private static ItemStack[] worn(CompoundTag body, HolderLookup.Provider registries) {
      ItemStack[] out = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
      int selected = body.getInt("SelectedSlot");
      for (Tag raw : body.getList("Inventory", Tag.TAG_COMPOUND)) {
         CompoundTag entry = (CompoundTag)raw;
         int index = entry.getByte("Slot") & 255;
         int target = index >= 100 && index <= 103 ? index - 100 : index == 150 ? 5 : index == selected ? 4 : -1;
         if (target >= 0) {
            out[target] = ItemStack.parseOptional(registries, entry);
         }
      }

      ItemStack[] cosmetic = CosmeticBridge.visible(body.getCompound("Cosmetic"), registries);
      if (cosmetic != null) {
         for (int i = 0; i < 4; i++) {
            if (!cosmetic[i].isEmpty()) {
               out[i] = cosmetic[i];
            }
         }
      }

      return out;
   }
}
