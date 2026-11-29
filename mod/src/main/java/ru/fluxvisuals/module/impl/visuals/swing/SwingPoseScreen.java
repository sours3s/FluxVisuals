package ru.fluxvisuals.module.impl.visuals.swing;

import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import ru.fluxvisuals.client.FluxVisualsClient;

/** Screen for editing the pose used by Swing Animation's Custom mode. */
public final class SwingPoseScreen extends Screen {
   private final Screen parent;
   private final float[] draft = new float[8];
   private final PoseSlider[] sliders = new PoseSlider[8];

   public SwingPoseScreen(Screen parent) {
      super(Text.literal("Swing Pose Editor"));
      this.parent = parent;
      CustomSwingPose pose = CustomSwingPose.fromSettings();
      this.draft[0] = pose.offsetX();
      this.draft[1] = pose.offsetY();
      this.draft[2] = pose.offsetZ();
      this.draft[3] = pose.rotationX();
      this.draft[4] = pose.rotationY();
      this.draft[5] = pose.rotationZ();
      this.draft[6] = pose.scale();
      this.draft[7] = pose.speed();
   }

   @Override
   protected void init() {
      int panelX = (this.width - 340) / 2;
      int panelY = (this.height - 330) / 2;
      String[] labels = { "Offset X", "Offset Y", "Offset Z", "Rotation X", "Rotation Y", "Rotation Z", "Scale",
            "Speed" };
      float[] minimums = { -1.0F, -1.0F, -2.0F, -180.0F, -180.0F, -180.0F, 1.0F, 0.1F };
      float[] maximums = { 1.0F, 1.0F, 2.0F, 180.0F, 180.0F, 180.0F, 10.0F, 4.0F };

      for (int i = 0; i < labels.length; i++) {
         final int index = i;
         DoubleConsumer setter = value -> this.draft[index] = (float) value;
         PoseSlider slider = new PoseSlider(panelX + 130, panelY + 48 + i * 27, 185, 18, labels[i],
               minimums[i], maximums[i], this.draft[i], setter);
         this.sliders[i] = slider;
         this.addDrawableChild(slider);
      }

      this.addDrawableChild(ButtonWidget.builder(Text.literal("Save"), button -> this.save())
            .dimensions(panelX + 20, panelY + 284, 145, 22)
            .build());
      this.addDrawableChild(ButtonWidget.builder(Text.literal("Reset"), button -> this.reset())
            .dimensions(panelX + 175, panelY + 284, 145, 22)
            .build());
   }

   @Override
   public void render(DrawContext context, int mouseX, int mouseY, float delta) {
      int panelX = (this.width - 340) / 2;
      int panelY = (this.height - 330) / 2;
      this.renderBackground(context, mouseX, mouseY, delta);
      context.fill(panelX, panelY, panelX + 340, panelY + 320, 0xE0101014);
      context.drawTextWithShadow(this.textRenderer, Text.literal("Swing Pose Editor"), panelX + 20, panelY + 18,
            0xFFFFFFFF);
      context.drawTextWithShadow(this.textRenderer, Text.literal("Mode: Custom"), panelX + 200, panelY + 18,
            0xFF4ADE80);
      for (Element element : this.children()) {
         if (element instanceof Drawable drawable) {
            drawable.render(context, mouseX, mouseY, delta);
         }
      }
   }

   @Override
   public boolean shouldPause() {
      return false;
   }

   @Override
   public void close() {
      if (this.client != null) {
         this.client.setScreen(this.parent);
      }
   }

   private void save() {
      this.pose().writeToSettings();
      autoSave();
   }

   private void reset() {
      CustomSwingPose defaults = CustomSwingPose.defaults();
      this.draft[0] = defaults.offsetX();
      this.draft[1] = defaults.offsetY();
      this.draft[2] = defaults.offsetZ();
      this.draft[3] = defaults.rotationX();
      this.draft[4] = defaults.rotationY();
      this.draft[5] = defaults.rotationZ();
      this.draft[6] = defaults.scale();
      this.draft[7] = defaults.speed();
      for (int i = 0; i < this.sliders.length; i++) {
         if (this.sliders[i] != null) {
            this.sliders[i].sync(this.draft[i]);
         }
      }
      defaults.writeToSettings();
      autoSave();
   }

   private CustomSwingPose pose() {
      return new CustomSwingPose(this.draft[0], this.draft[1], this.draft[2], this.draft[3], this.draft[4],
            this.draft[5], this.draft[6], this.draft[7]);
   }

   private static void autoSave() {
      if (FluxVisualsClient.get.configManager != null) {
         FluxVisualsClient.get.configManager.autoSave();
      }
   }

   private final class PoseSlider extends SliderWidget {
      private final String label;
      private final float minimum;
      private final float maximum;
      private final DoubleConsumer setter;

      private PoseSlider(int x, int y, int width, int height, String label, float minimum, float maximum,
            float current, DoubleConsumer setter) {
         super(x, y, width, height, Text.literal(label), normalize(current, minimum, maximum));
         this.label = label;
         this.minimum = minimum;
         this.maximum = maximum;
         this.setter = setter;
         this.updateMessage();
      }

      private void sync(float current) {
         this.value = normalize(current, this.minimum, this.maximum);
         this.updateMessage();
      }

      @Override
      protected void applyValue() {
         if (this.setter != null) {
            this.setter.accept(this.minimum + (float) this.value * (this.maximum - this.minimum));
            SwingPoseScreen.this.pose().writeToSettings();
         }
      }

      @Override
      protected void updateMessage() {
         if (this.label == null) {
            this.setMessage(Text.literal(""));
            return;
         }
         float actual = this.minimum + (float) this.value * (this.maximum - this.minimum);
         this.setMessage(Text.literal(String.format("%s: %.2f", this.label, actual)));
      }

      private static double normalize(float current, float minimum, float maximum) {
         return (current - minimum) / (maximum - minimum);
      }
   }
}
