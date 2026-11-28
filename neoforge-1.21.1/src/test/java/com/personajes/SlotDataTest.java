package com.personajes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personajes.slot.CharacterSlot;
import com.personajes.slot.PlayerSlots;
import com.personajes.slot.SlotManager;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/**
 * Lo que se guarda tiene que volver a leerse igual: aquí se pierden personajes enteros si no.
 */
class SlotDataTest {
   @Test
   void unPersonajeGuardadoSeLeeIgual() {
      PlayerSlots slots = new PlayerSlots();
      CharacterSlot first = slots.slot(0);
      first.sealed = true;
      first.name = "Capi";
      first.lastLife = true;
      first.lastPlayed = 1234L;
      first.warmod.putString("warmod_class", "guerrero");
      first.body.putInt("XpLevel", 7);
      slots.slot(1);
      slots.active = 0;
      slots.granted = 3;

      PlayerSlots again = PlayerSlots.load(slots.save());

      assertEquals(2, again.slots.size());
      assertEquals(0, again.active);
      assertEquals(3, again.granted);
      CharacterSlot restored = again.slot(0);
      assertTrue(restored.sealed);
      assertTrue(restored.lastLife);
      assertEquals("Capi", restored.name);
      assertEquals("guerrero", restored.warmod.getString("warmod_class"));
      assertEquals(7, restored.body.getInt("XpLevel"));
      assertTrue(again.slot(1).isEmpty());
   }

   @Test
   void laProteccionSeGuardaYBorrarLaQuita() {
      PlayerSlots slots = new PlayerSlots();
      CharacterSlot slot = slots.slot(0);
      slot.sealed = true;
      slot.pvpProtectionTicks = 24L * 72000L;

      assertEquals(24L * 72000L, PlayerSlots.load(slots.save()).slot(0).pvpProtectionTicks);

      // Un personaje de antes de existir la protección no la tiene.
      assertEquals(0L, CharacterSlot.load(new CompoundTag()).pvpProtectionTicks);

      slot.wipe();
      assertEquals(0L, slot.pvpProtectionTicks);
   }

   @Test
   void elTiempoDeProteccionSeLeeEnHorasYMinutos() {
      assertEquals("24 h 00 min", SlotManager.formatTicks(24L * 72000L));
      assertEquals("0 h 01 min", SlotManager.formatTicks(20L));
      assertEquals("1 h 30 min", SlotManager.formatTicks(90L * 60L * 20L));
   }

   @Test
   void borrarDejaElHuecoComoNuevoYNoTocaLosDemas() {
      PlayerSlots slots = new PlayerSlots();
      CharacterSlot first = slots.slot(0);
      first.sealed = true;
      first.body.putInt("XpLevel", 30);
      CharacterSlot second = slots.slot(1);
      second.sealed = true;
      second.name = "otro";

      first.wipe();

      assertTrue(first.isEmpty());
      assertEquals(new CompoundTag(), first.body);
      assertFalse(first.lastLife);
      assertTrue(second.sealed);
      assertEquals("otro", second.name);
   }

   @Test
   void unHuecoOcupadoSinClaseEsElPersonajeDeSiempre() {
      // Al jugador que ya venía jugando se le adopta el cuerpo tal cual y se le sella el hueco, pero
      // sin clase: eso es lo que distingue «tengo que elegir clase» de «hueco vacío», y es lo que
      // impide que elegirla le borre las cosas.
      PlayerSlots slots = new PlayerSlots();
      CharacterSlot adopted = slots.slot(0);
      adopted.sealed = true;
      adopted.body.putInt("XpLevel", 42);

      assertFalse(adopted.isEmpty());
      assertFalse(adopted.hasClass());

      adopted.warmod.putString("warmod_class", "guerrero");
      assertTrue(adopted.hasClass());

      PlayerSlots again = PlayerSlots.load(slots.save());
      assertTrue(again.slot(0).hasClass());
      assertEquals(42, again.slot(0).body.getInt("XpLevel"));

      again.slot(0).wipe();
      assertFalse(again.slot(0).hasClass());
   }

   @Test
   void elCuerpoGuardadoAlMorirPuedeRevivir() {
      // Capturado en el momento de morir: vida a cero y con los efectos que lo mataron encima.
      CompoundTag body = new CompoundTag();
      body.putFloat("Health", 0.0F);
      body.putShort("Fire", (short)200);
      net.minecraft.nbt.ListTag effects = new net.minecraft.nbt.ListTag();
      effects.add(new CompoundTag());
      body.put("Effects", effects);
      body.putInt("XpLevel", 12);

      com.personajes.slot.Body.reviveReady(body);

      assertFalse(body.contains("Health"));
      assertFalse(body.contains("Effects"));
      assertFalse(body.contains("Fire"));
      assertEquals(20, body.getCompound("Food").getInt("foodLevel"));
      // Lo que sí se conserva: lo que hacía valiosa esa primera vida.
      assertEquals(12, body.getInt("XpLevel"));
   }

   @Test
   void seEntraSiempreAlUltimoPersonajeJugado() {
      PlayerSlots slots = new PlayerSlots();
      slots.slot(0).sealed = true;
      slots.slot(0).lastPlayed = 100L;
      slots.slot(1).sealed = true;
      slots.slot(1).lastPlayed = 500L;
      slots.slot(2).sealed = false;
      slots.slot(2).lastPlayed = 900L;

      assertEquals(1, slots.lastPlayed());
   }

   @Test
   void alVolverDeUnaCaidaDelServidorNoSePisaElCuerpoVivo() {
      PlayerSlots slots = new PlayerSlots();
      slots.slot(0).sealed = true;
      slots.slot(0).lastPlayed = 100L;
      slots.slot(1).sealed = true;
      slots.slot(1).lastPlayed = 500L;
      slots.active = 1;

      // Estaba jugando con el 1 y no había ningún cambio a medias: se sigue con lo que trae puesto,
      // que es lo que Minecraft guardó por su cuenta y está más al día que la copia de aquí.
      assertEquals(1, SlotManager.loginIndex(slots, 10));
      assertTrue(SlotManager.canResume(slots, 1));
   }

   @Test
   void unCambioDePersonajeAMediasSiRestauraElCuerpoGuardado() {
      PlayerSlots slots = new PlayerSlots();
      slots.slot(0).sealed = true;
      slots.active = 0;
      slots.swapping = true;

      assertEquals(0, SlotManager.loginIndex(slots, 10));
      assertFalse(SlotManager.canResume(slots, 0));
   }

   @Test
   void sinPersonajeActivoSeRestauraElUltimoJugado() {
      PlayerSlots slots = new PlayerSlots();
      slots.slot(0).sealed = true;
      slots.slot(0).lastPlayed = 100L;
      slots.slot(1).sealed = true;
      slots.slot(1).lastPlayed = 500L;
      slots.active = -1;

      assertEquals(1, SlotManager.loginIndex(slots, 10));
      assertFalse(SlotManager.canResume(slots, 1));
   }

   @Test
   void laMarcaDeCambioAMediasSobreviveAlDisco() {
      PlayerSlots slots = new PlayerSlots();
      slots.slot(0).sealed = true;
      slots.active = 0;
      slots.swapping = true;

      PlayerSlots vuelta = PlayerSlots.load(slots.save());

      assertTrue(vuelta.swapping);
      assertEquals(0, vuelta.active);
   }

   @Test
   void unPersonajeFueraDelLimiteNoEntraSolo() {
      PlayerSlots slots = new PlayerSlots();
      slots.slot(5).sealed = true;
      slots.active = 5;

      // Le caducó el rango que le daba seis huecos: a la pantalla, no a un personaje que ya no toca.
      assertEquals(-1, SlotManager.loginIndex(slots, 2));
   }
}
