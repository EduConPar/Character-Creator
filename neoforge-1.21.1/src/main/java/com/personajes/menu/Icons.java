package com.personajes.menu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** Los iconos del menú: nombre sin cursiva, descripción por líneas y nada más. */
public final class Icons {
   private Icons() {
   }

   public static ItemStack of(Item item, String name, String... lore) {
      return titled(item, name, Arrays.asList(lore));
   }

   public static ItemStack titled(Item item, String name, List<String> lore) {
      ItemStack stack = new ItemStack(item);
      stack.set(DataComponents.CUSTOM_NAME, text(name).withStyle(style -> style.withItalic(false)));
      if (!lore.isEmpty()) {
         stack.set(DataComponents.LORE, new ItemLore(lines(lore)));
      }

      return stack;
   }

   /**
    * Lo mismo con textos ya hechos componentes, para las claves de traducción: el cliente las pone en
    * el idioma de cada jugador. Los códigos de color van dentro de las propias traducciones.
    */
   public static ItemStack of(Item item, Component name, Component... lore) {
      return titled(item, name, Arrays.asList(lore));
   }

   public static ItemStack titled(Item item, Component name, List<Component> lore) {
      ItemStack stack = new ItemStack(item);
      stack.set(DataComponents.CUSTOM_NAME, name.copy().withStyle(style -> style.withItalic(false)));
      if (!lore.isEmpty()) {
         List<Component> lines = new ArrayList<>();
         for (Component line : lore) {
            lines.add(line.copy().withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)));
         }

         stack.set(DataComponents.LORE, new ItemLore(lines));
      }

      return stack;
   }

   /** Atajo para {@link Component#translatable(String, Object...)}. */
   public static Component tr(String key, Object... args) {
      return Component.translatable(key, args);
   }

   /** Una línea vacía de descripción. */
   public static Component blank() {
      return Component.empty();
   }

   /** El relleno gris de los huecos que no son botones. */
   public static ItemStack filler() {
      ItemStack stack = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
      stack.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
      return stack;
   }

   /**
    * Vanilla pinta la descripción en morado y cursiva, que se lee fatal. Aquí va en gris y recta
    * salvo que la línea traiga su propio código de color.
    */
   private static List<Component> lines(List<String> lore) {
      List<Component> lines = new ArrayList<>();
      for (String line : lore) {
         lines.add(text(line).withStyle(style -> style.withItalic(false)));
      }

      return lines;
   }

   private static net.minecraft.network.chat.MutableComponent text(String raw) {
      net.minecraft.network.chat.MutableComponent component = Component.literal(raw);
      return raw.startsWith("§") ? component : component.withStyle(ChatFormatting.GRAY);
   }
}
