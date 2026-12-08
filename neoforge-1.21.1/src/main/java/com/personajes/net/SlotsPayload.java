package com.personajes.net;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Los huecos del jugador, para la pantalla de selección que pinta este mod.
 *
 * <p>Hace dos cosas: lleva lo que se enseña de cada hueco y, al llegar, abre la pantalla encima del
 * cofre de {@code CharacterMenu}. Y que el cliente tenga registrado este canal es lo que le dice al
 * servidor que sabe pintarla: a los demás se les queda el cofre.
 */
public record SlotsPayload(int containerId, List<Entry> slots) implements CustomPacketPayload {
   public static final Type<SlotsPayload> TYPE =
      new Type<>(ResourceLocation.fromNamespaceAndPath("personajes", "huecos"));

   public static final byte LOCKED = 0;
   public static final byte EMPTY = 1;
   public static final byte TAKEN = 2;

   /**
    * @param slot el número del hueco, desde 1 (el de {@code /personaje usar})
    * @param state {@link #LOCKED}, {@link #EMPTY} o {@link #TAKEN}
    * @param label el nombre de la clase con su color, tal y como lo da warMod
    * @param worn lo que se le ve puesto: cabeza, pecho, piernas, pies, mano y mano izquierda
    */
   public record Entry(int slot, byte state, String classId, String label, int level, boolean lastLife, List<ItemStack> worn) {
      public static Entry bare(int slot, byte state) {
         return new Entry(slot, state, "", "", 0, false, List.of());
      }
   }

   private static final StreamCodec<RegistryFriendlyByteBuf, Entry> ENTRY = StreamCodec.of(
      (buf, entry) -> {
         buf.writeVarInt(entry.slot());
         buf.writeByte(entry.state());
         buf.writeUtf(entry.classId());
         buf.writeUtf(entry.label());
         buf.writeVarInt(entry.level());
         buf.writeBoolean(entry.lastLife());
         buf.writeVarInt(entry.worn().size());
         for (ItemStack stack : entry.worn()) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
         }
      },
      buf -> {
         int slot = buf.readVarInt();
         byte state = buf.readByte();
         String classId = buf.readUtf();
         String label = buf.readUtf();
         int level = buf.readVarInt();
         boolean lastLife = buf.readBoolean();
         int count = buf.readVarInt();
         List<ItemStack> worn = new ArrayList<>();
         for (int i = 0; i < count; i++) {
            worn.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
         }

         return new Entry(slot, state, classId, label, level, lastLife, worn);
      }
   );

   public static final StreamCodec<RegistryFriendlyByteBuf, SlotsPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, SlotsPayload::containerId,
      ENTRY.apply(ByteBufCodecs.list()), SlotsPayload::slots,
      SlotsPayload::new
   );

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
