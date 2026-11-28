package com.personajes.slot;

import net.minecraft.nbt.CompoundTag;

/**
 * Un personaje: su clase, lo que llevaba encima y cuántas vidas le quedan.
 *
 * <p>Un slot vacío es uno que nunca se ha usado o del que se ha borrado el personaje. En cuanto se
 * elige clase queda <b>sellado</b>: a partir de ahí solo se puede seguir jugando con él o borrarlo.
 */
public final class CharacterSlot {
   /** Sellado al elegir clase. Un slot sin sellar no tiene nada que perder. */
   public boolean sealed;
   /** Cómo se llama el personaje en la pantalla. Vacío = el nombre de la clase. */
   public String name = "";
   /** Lo que warMod sabe de él: clase y árbol de habilidades. Opaco para este mod. */
   public CompoundTag warmod = new CompoundTag();
   /** Inventario, experiencia, posición, spawn… Ver {@link Body}. */
   public CompoundTag body = new CompoundTag();
   /**
    * Le queda una sola vida: ha muerto una vez y todavía no ha recuperado el corazón.
    *
    * <p>Mientras está así, el cliente le pinta los corazones de hardcore aunque el mundo no lo sea, y
    * la siguiente muerte borra el personaje.
    */
   public boolean lastLife;
   /** Cuándo se jugó por última vez, para ordenar la pantalla. */
   public long lastPlayed;
   /**
    * Ticks de juego que le quedan de protección contra jugadores. Solo cuentan mientras se juega con
    * él, y renunciar a ella la deja a cero para siempre.
    */
   public long pvpProtectionTicks;

   public boolean isEmpty() {
      return !this.sealed;
   }

   /**
    * Si ya se le eligió clase.
    *
    * <p>Un hueco puede estar ocupado y sin clase: es lo que le pasa al jugador que ya venía jugando
    * en el servidor antes de que existieran los personajes. Sus cosas se respetan y lo único que le
    * falta es elegir.
    */
   public boolean hasClass() {
      return !this.warmod.getString("warmod_class").isEmpty();
   }

   public CompoundTag save() {
      CompoundTag tag = new CompoundTag();
      tag.putBoolean("Sealed", this.sealed);
      tag.putString("Name", this.name);
      tag.put("WarMod", this.warmod);
      tag.put("Body", this.body);
      tag.putBoolean("LastLife", this.lastLife);
      tag.putLong("LastPlayed", this.lastPlayed);
      tag.putLong("PvpProtection", this.pvpProtectionTicks);
      return tag;
   }

   public static CharacterSlot load(CompoundTag tag) {
      CharacterSlot slot = new CharacterSlot();
      slot.sealed = tag.getBoolean("Sealed");
      slot.name = tag.getString("Name");
      slot.warmod = tag.getCompound("WarMod");
      slot.body = tag.getCompound("Body");
      slot.lastLife = tag.getBoolean("LastLife");
      slot.lastPlayed = tag.getLong("LastPlayed");
      slot.pvpProtectionTicks = tag.getLong("PvpProtection");
      return slot;
   }

   /** Lo deja como recién estrenado. Lo que había se pierde, que es lo que significa borrarlo. */
   public void wipe() {
      this.sealed = false;
      this.name = "";
      this.warmod = new CompoundTag();
      this.body = new CompoundTag();
      this.lastLife = false;
      this.lastPlayed = 0L;
      this.pvpProtectionTicks = 0L;
   }
}
