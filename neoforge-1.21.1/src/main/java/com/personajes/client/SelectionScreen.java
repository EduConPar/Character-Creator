package com.personajes.client;

import com.personajes.net.SlotsPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La pantalla de elegir personaje, pintada por el mod: la misma que se hacía con FancyMenu, sin FancyMenu.
 *
 * <p>Se abre encima del cofre de {@code CharacterMenu}, que sigue abierto en el servidor. Los botones
 * mandan los comandos de siempre —{@code /personaje usar N} y {@code /personaje nuevo N}—, así que todo
 * lo que decide se sigue comprobando allí; cerrarla es cerrar ese cofre.
 *
 * <p>Las medidas son las del diseño original, en píxeles de interfaz desde el centro de la pantalla.
 */
public class SelectionScreen extends Screen {
   /** Huecos por página, y dónde empieza cada tarjeta. */
   private static final int PER_PAGE = 4;
   private static final int[] CARD_X = {-148, -73, 2, 77};
   private static final int CARD_Y = -38;
   private static final int CARD_W = 70;
   private static final int CARD_H = 100;
   private static final int TITLE_COLOR = 0xF7CB77;
   private static final int LEVEL_COLOR = 0xC8B48C;

   /** El busto: la altura de su caja equivale a estos bloques, y de la coronilla hacia abajo se ve esto. */
   private static final float BOX_BLOCKS = 2.0F;
   private static final float BODY_SHOWN = 1.38F;
   private static final float TURN = 20.0F;
   private static final float TILT = -6.0F;
   private static final float MAX_HEAD_YAW = 40.0F;
   private static final float MAX_HEAD_PITCH = 25.0F;
   private static final float HEAD_SPEED = 10.0F;

   private static RemotePlayer dummy;
   private static ClientLevel dummyLevel;

   private final Map<Integer, SlotsPayload.Entry> slots = new HashMap<>();
   private final int pages;
   private int page;
   /** Hacia dónde mira la cabeza de cada busto, para moverla suave y no a saltos. */
   private final float[] headYaw = new float[PER_PAGE];
   private final float[] headPitch = new float[PER_PAGE];
   private long lastFrame;
   /** Si la figura dio un error al pintarse, no se vuelve a intentar. */
   private boolean bustBroken;
   private List<Component> tip;

   private SelectionScreen(List<SlotsPayload.Entry> entries) {
      super(Component.translatable("personajes.menu.title"));
      int last = 1;
      for (SlotsPayload.Entry entry : entries) {
         this.slots.put(entry.slot(), entry);
         last = Math.max(last, entry.slot());
      }

      this.pages = Math.max(1, (last + PER_PAGE - 1) / PER_PAGE);
   }

   /** La abre encima del cofre de los huecos, si es el que está abierto. */
   public static void open(SlotsPayload payload) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null || minecraft.player.containerMenu.containerId != payload.containerId()) {
         return;
      }

      minecraft.setScreen(new SelectionScreen(payload.slots()));
   }

   private static ResourceLocation tex(String name) {
      return ResourceLocation.fromNamespaceAndPath("personajes", "textures/gui/seleccion/" + name + ".png");
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   /** Cerrarla es cerrar el cofre que tiene debajo: se le dice al servidor. */
   @Override
   public void onClose() {
      if (this.minecraft != null && this.minecraft.player != null) {
         this.minecraft.player.closeContainer();
      } else {
         super.onClose();
      }
   }

   @Override
   public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
      super.render(g, mouseX, mouseY, partial);
      this.tip = null;
      int cx = this.width / 2;
      int cy = this.height / 2;
      g.blit(tex("fondo"), cx - 165, cy - 112, 327, 219, 0, 0, 124, 90, 124, 90);

      g.pose().pushPose();
      g.pose().translate(cx - 3, cy - 62, 0.0F);
      g.pose().scale(1.5F, 1.5F, 1.0F);
      g.drawCenteredString(this.font, I18n.get("personajes.screen.title"), 0, 0, TITLE_COLOR);
      g.pose().popPose();

      long now = net.minecraft.Util.getMillis();
      float seconds = this.lastFrame == 0L ? 1.0F : Math.min((now - this.lastFrame) / 1000.0F, 0.25F);
      this.lastFrame = now;

      for (int i = 0; i < PER_PAGE; i++) {
         SlotsPayload.Entry entry = this.slots.get(this.page * PER_PAGE + i + 1);
         if (entry != null) {
            this.card(g, entry, i, cx + CARD_X[i], cy + CARD_Y, mouseX, mouseY, seconds);
         }
      }

      // Las flechas de página: cada una solo donde hay hacia dónde ir.
      if (this.page + 1 < this.pages) {
         g.blit(tex("flecha_der"), cx + 168, cy - 2, 33, 28, 0, 0, 14, 12, 14, 12);
      }

      if (this.page > 0) {
         g.blit(tex("flecha_izq"), cx - 201, cy - 2, 33, 28, 0, 0, 14, 12, 14, 12);
      }

      if (this.tip != null) {
         g.renderComponentTooltip(this.font, this.tip, mouseX, mouseY);
      }
   }

   private void card(GuiGraphics g, SlotsPayload.Entry entry, int column, int x, int y, int mouseX, int mouseY, float seconds) {
      boolean over = inside(mouseX, mouseY, x, y, CARD_W, CARD_H);
      switch (entry.state()) {
         case SlotsPayload.LOCKED -> {
            g.blit(tex("hueco_bloqueado"), x, y, CARD_W, CARD_H, 0, 0, 24, 34, 24, 34);
            if (over) {
               this.tip = lines("personajes.screen.locked");
            }
         }
         case SlotsPayload.EMPTY -> {
            g.blit(tex("hueco_crear"), x, y, CARD_W, CARD_H, 0, 0, 24, 34, 24, 34);
            if (over) {
               this.tip = lines("personajes.screen.new");
            }
         }
         default -> {
            g.blit(tex("papel"), x, y, CARD_W, CARD_H, 0, 0, 37, 53, 37, 53);
            this.bust(g, entry, column, x + 7, y + 9, 56, 84, mouseX, mouseY, seconds);
            g.drawString(this.font, classLabel(entry), x + 2, y + 102, 0xFFFFFF, true);
            g.drawString(this.font, I18n.get("personajes.screen.level", entry.level()), x + 2, y + 113, LEVEL_COLOR, true);
            if (over && entry.lastLife()) {
               this.tip = lines("personajes.screen.last_life");
            }
         }
      }
   }

   /** El nombre de la clase en el idioma del cliente si warMod lo trae; si no, el que mandó el servidor. */
   private static String classLabel(SlotsPayload.Entry entry) {
      String label = entry.label();
      String key = "warmod.ui.class." + entry.classId();
      if (!entry.classId().isEmpty() && I18n.exists(key)) {
         String color = label.length() > 1 && label.charAt(0) == '§' ? label.substring(0, 2) : "";
         return color + I18n.get(key);
      }

      return label;
   }

   /** Una nota larga de la traducción: una línea por cada salto. */
   private static List<Component> lines(String key) {
      List<Component> out = new ArrayList<>();
      for (String line : I18n.get(key).split("\n", -1)) {
         out.add(Component.literal(line));
      }

      return out;
   }

   private static boolean inside(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   // --- clics -----------------------------------------------------------------------------------

   @Override
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button != 0 || this.minecraft == null || this.minecraft.player == null) {
         return super.mouseClicked(mouseX, mouseY, button);
      }

      int cx = this.width / 2;
      int cy = this.height / 2;
      if (this.page + 1 < this.pages && inside(mouseX, mouseY, cx + 168, cy - 2, 33, 28)) {
         this.page++;
         this.click();
         return true;
      }

      if (this.page > 0 && inside(mouseX, mouseY, cx - 201, cy - 2, 33, 28)) {
         this.page--;
         this.click();
         return true;
      }

      for (int i = 0; i < PER_PAGE; i++) {
         SlotsPayload.Entry entry = this.slots.get(this.page * PER_PAGE + i + 1);
         if (entry == null || entry.state() == SlotsPayload.LOCKED || !inside(mouseX, mouseY, cx + CARD_X[i], cy + CARD_Y, CARD_W, CARD_H)) {
            continue;
         }

         this.click();
         this.minecraft.player.connection.sendCommand(
            "personaje " + (entry.state() == SlotsPayload.TAKEN ? "usar " : "nuevo ") + entry.slot()
         );
         return true;
      }

      return super.mouseClicked(mouseX, mouseY, button);
   }

   private void click() {
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   // --- el busto --------------------------------------------------------------------------------

   /**
    * La skin del jugador, de pecho para arriba, con lo que llevaba ese personaje. Es una copia que no
    * está en el mundo —se puede vestir sin tocar al jugador de verdad— recortada a su caja.
    */
   private void bust(GuiGraphics g, SlotsPayload.Entry entry, int column, int x, int y, int width, int height, int mouseX, int mouseY, float seconds) {
      if (this.bustBroken) {
         return;
      }

      try {
         RemotePlayer body = dummy();
         if (body == null) {
            return;
         }

         EquipmentSlot[] order = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
         };
         for (int i = 0; i < order.length; i++) {
            body.setItemSlot(order[i], i < entry.worn().size() ? entry.worn().get(i).copy() : ItemStack.EMPTY);
         }

         float scale = height / BOX_BLOCKS;
         // La coronilla, para que el corte de abajo caiga siempre en el mismo sitio del cuerpo. Los pies
         // quedan fuera de la caja por abajo y se recortan.
         float headTop = y + height - scale * BODY_SHOWN;
         float feet = headTop + scale * body.getBbHeight();

         // Con el ratón encima, la cabeza mira hacia él; si no, vuelve al frente. Siempre poco a poco.
         float targetYaw = 0.0F;
         float targetPitch = 0.0F;
         if (inside(mouseX, mouseY, x, y, width, height)) {
            float headX = x + width / 2.0F;
            float headY = headTop + scale * 0.25F;
            targetYaw = Mth.clamp((float)Math.toDegrees(Math.atan((headX - mouseX) / 40.0F)) * 1.2F, -MAX_HEAD_YAW, MAX_HEAD_YAW);
            targetPitch = Mth.clamp((float)-Math.toDegrees(Math.atan((headY - mouseY) / 40.0F)) * 0.6F, -MAX_HEAD_PITCH, MAX_HEAD_PITCH);
         }

         float step = Math.min(1.0F, seconds * HEAD_SPEED);
         this.headYaw[column] += (targetYaw - this.headYaw[column]) * step;
         this.headPitch[column] += (targetPitch - this.headPitch[column]) * step;

         // Minecraft balancea los brazos con la edad de la entidad, y esta, fuera del mundo, no envejece.
         // Cada hueco va desfasado para que no se muevan todos a la vez.
         body.tickCount = (int)(net.minecraft.Util.getMillis() / 50L) + entry.slot() * 37;
         body.yBodyRot = 180.0F + TURN;
         body.yBodyRotO = body.yBodyRot;
         body.setYRot(body.yBodyRot + this.headYaw[column]);
         body.yRotO = body.getYRot();
         body.setXRot(this.headPitch[column]);
         body.xRotO = this.headPitch[column];
         body.yHeadRot = body.getYRot();
         body.yHeadRotO = body.yHeadRot;
         alignForEpicFight(body);

         g.enableScissor(x, y, x + width, y + height);
         try {
            Quaternionf tilt = new Quaternionf().rotateX(TILT * (float)(Math.PI / 180.0));
            Quaternionf pose = new Quaternionf().rotateZ((float)Math.PI).mul(tilt);
            InventoryScreen.renderEntityInInventory(g, x + width / 2.0F, feet, scale, new Vector3f(), pose, tilt, body);
         } finally {
            g.disableScissor();
         }
      } catch (RuntimeException | LinkageError e) {
         this.bustBroken = true;
         com.personajes.Personajes.LOGGER.error("No se pudo pintar el busto del personaje; la pantalla sigue sin él", e);
      }
   }

   /** Con Epic Fight, warMod sabe girar la figura; sin ese giro sale de espaldas, pero sale. */
   private static void alignForEpicFight(RemotePlayer body) {
      try {
         if (com.warmod.WarMod.epicFightLoaded) {
            com.warmod.compat.EpicFightCompat.alignRenderYaw(body, body.getYRot());
         }
      } catch (Throwable t) {
         // Nada que hacer: es solo el giro.
      }
   }

   /**
    * La figura de warMod para los bustos: no está en la lista de jugadores, toma la skin del jugador y
    * Epic Fight no la dibuja con su modelo. Se rehace al cambiar de mundo.
    */
   private static RemotePlayer dummy() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null || minecraft.player == null) {
         return null;
      }

      if (dummy == null || dummyLevel != minecraft.level) {
         // UUID propio y no el del jugador: Cosmetic Armor busca el disfraz por UUID, y con el del jugador
         // todos los bustos llevarían el disfraz del personaje que está jugando.
         com.mojang.authlib.GameProfile profile = new com.mojang.authlib.GameProfile(
            java.util.UUID.nameUUIDFromBytes(("warmod-busto:" + minecraft.player.getUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
            minecraft.player.getGameProfile().getName()
         );
         dummy = new com.warmod.client.BustMannequin(minecraft.level, profile);
         dummyLevel = minecraft.level;
      }

      ((com.warmod.client.BustMannequin)dummy).copyLayersFrom(minecraft.player);
      return dummy;
   }
}
