package com.personajes.slot;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Los personajes de un jugador y cuál está usando ahora. */
public final class PlayerSlots {
   /** Slots por índice. La lista crece hasta el máximo que permita el permiso. */
   public final List<CharacterSlot> slots = new ArrayList<>();
   /** El que está jugando ahora, o -1 si está en la pantalla de selección. */
   public int active = -1;
   /** Slots comprados a mano con el comando de administración, aparte de los del permiso. */
   public int granted;
   /**
    * Lo último que se le quitó a este jugador, por si hubo que quitárselo mal.
    *
    * <p>Este mod mueve inventarios enteros de un lado a otro; un error aquí no es un objeto perdido,
    * son todos. Antes de vaciarle el cuerpo a alguien se guarda aquí una copia, y
    * {@code /personajes recuperar} se la devuelve. Ocupa un inventario por jugador y evita disgustos.
    */
   public CompoundTag trash = new CompoundTag();
   /**
    * Si hay un cambio de personaje a medias.
    *
    * <p>Se pone en disco justo antes de quitarle el cuerpo a uno para ponerle el de otro, y se quita
    * al terminar. Si el servidor se cae en ese hueco —son unos milisegundos, pero existen—, al
    * volver a entrar esto dice que el cuerpo cargado no es de fiar y que hay que restaurar el del
    * personaje guardado. Sin esta marca no habría forma de distinguirlo de una sesión normal.
    */
   public boolean swapping;

   public CharacterSlot slot(int index) {
      while (this.slots.size() <= index) {
         this.slots.add(new CharacterSlot());
      }

      return this.slots.get(index);
   }

   public CharacterSlot activeSlot() {
      return this.active < 0 ? null : this.slot(this.active);
   }

   /** El último que se jugó, que es donde entra el jugador al conectarse. */
   public int lastPlayed() {
      int best = -1;
      long when = -1L;
      for (int i = 0; i < this.slots.size(); i++) {
         CharacterSlot slot = this.slots.get(i);
         if (slot.sealed && slot.lastPlayed > when) {
            when = slot.lastPlayed;
            best = i;
         }
      }

      return best;
   }

   public CompoundTag save() {
      CompoundTag tag = new CompoundTag();
      ListTag list = new ListTag();
      for (CharacterSlot slot : this.slots) {
         list.add(slot.save());
      }

      tag.put("Slots", list);
      tag.putInt("Active", this.active);
      tag.putInt("Granted", this.granted);
      tag.put("Trash", this.trash);
      tag.putBoolean("Swapping", this.swapping);
      return tag;
   }

   public static PlayerSlots load(CompoundTag tag) {
      PlayerSlots slots = new PlayerSlots();
      for (Tag raw : tag.getList("Slots", Tag.TAG_COMPOUND)) {
         slots.slots.add(CharacterSlot.load((CompoundTag)raw));
      }

      slots.active = tag.contains("Active") ? tag.getInt("Active") : -1;
      slots.granted = tag.getInt("Granted");
      slots.trash = tag.getCompound("Trash");
      slots.swapping = tag.getBoolean("Swapping");
      return slots;
   }
}
