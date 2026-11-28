package com.personajes.perm;

import com.personajes.Personajes;
import com.personajes.slot.PlayerSlots;
import com.personajes.slot.SlotStore;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

/**
 * Cuántos personajes puede tener cada jugador.
 *
 * <p>El número sale de un permiso <b>entero</b>, {@code personajes.slots}, que es lo que LuckPerms
 * sirve como meta:
 *
 * <pre>/lp user Capi meta set personajes.slots 4</pre>
 *
 * <p>Se usa el sistema de permisos de NeoForge y no la API de LuckPerms directamente para no atar el
 * mod a un plugin: si mañana cambias de gestor de permisos, esto sigue igual. Sin nadie que responda,
 * NeoForge devuelve el valor por defecto y todo el mundo se queda con los gratuitos.
 *
 * <p>Aparte están los que regale un administrador con {@code /personajes slots}, que se guardan con
 * el jugador. Sirven para probar y para dar uno suelto sin tocar rangos.
 */
public final class SlotLimits {
   public static final PermissionNode<Integer> SLOTS = new PermissionNode<>(
      "personajes", "slots", PermissionTypes.INTEGER,
      (player, uuid, context) -> Personajes.config().freeSlots
   );

   private SlotLimits() {
   }

   public static int limit(ServerPlayer player) {
      int fromPermission;
      try {
         Integer value = PermissionAPI.getPermission(player, SLOTS);
         fromPermission = value == null ? Personajes.config().freeSlots : value;
      } catch (RuntimeException e) {
         // Un gestor de permisos que se queje no debe dejar a nadie sin personajes.
         Personajes.LOGGER.warn("No se pudo leer el permiso personajes.slots de {}", player.getGameProfile().getName(), e);
         fromPermission = Personajes.config().freeSlots;
      }

      PlayerSlots slots = SlotStore.get(player.getUUID());
      int total = Math.max(Personajes.config().freeSlots, fromPermission) + slots.granted;
      return Math.max(1, Math.min(Personajes.config().maxSlots, total));
   }
}
