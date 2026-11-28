package com.personajes.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Le dice al cliente si al personaje le queda una sola vida.
 *
 * <p>Con eso el cliente pinta los corazones de hardcore aunque el mundo no lo sea. El servidor manda
 * el estado al entrar, al morir, al recuperarlo y al cambiar de personaje: nunca se deduce en el
 * cliente, que podría quedarse desfasado y enseñar un corazón que no es.
 */
public record HardcorePayload(boolean lastLife) implements CustomPacketPayload {
   public static final Type<HardcorePayload> TYPE =
      new Type<>(ResourceLocation.fromNamespaceAndPath("personajes", "ultima_vida"));

   public static final StreamCodec<RegistryFriendlyByteBuf, HardcorePayload> CODEC =
      StreamCodec.composite(ByteBufCodecs.BOOL, HardcorePayload::lastLife, HardcorePayload::new);

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
