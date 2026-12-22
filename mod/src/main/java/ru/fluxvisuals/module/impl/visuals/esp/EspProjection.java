package ru.fluxvisuals.module.impl.visuals.esp;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.FrustumIntersection;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector4d;

/** Проекция bounding box сущности в виртуальные координаты плашек. */
@Environment(EnvType.CLIENT)
public final class EspProjection {
   private static final int[] EDGES = {
         0, 1, 0, 2, 1, 3, 2, 3,
         4, 5, 4, 6, 5, 7, 6, 7,
         0, 4, 1, 5, 2, 6, 3, 7
   };
   /** Виртуальный экран вдвое меньше кадрбуфера — как у фиксированного GUI-масштаба 2. */
   public static final float SCALE = 2.0F;

   private final MinecraftClient mc = MinecraftClient.getInstance();
   private final Matrix4f view = new Matrix4f();
   private final Matrix4f projection = new Matrix4f();
   private final Matrix4d worldSpace = new Matrix4d();
   private final Matrix4d combined = new Matrix4d();
   private final Matrix4f clipMat = new Matrix4f();
   private final FrustumIntersection frustum = new FrustumIntersection();
   private final int[] viewport = new int[4];
   private final double[] clip = new double[32];
   private final Vector4d scratch = new Vector4d();

   private double camX, camY, camZ;
   private double displayHeight, screenW, screenH;
   private double screenX, screenY;
   private int lastWidth, lastHeight;
   private boolean valid;

   public void update(Matrix4f positionMatrix, Matrix4f projectionMatrix) {
      this.view.set(positionMatrix);
      this.projection.set(projectionMatrix);
      this.valid = false;
   }

   private boolean prepareFrame(int width, int height) {
      if (valid && width == lastWidth && height == lastHeight) {
         return true;
      }
      this.lastWidth = width;
      this.lastHeight = height;
      this.valid = false;
      Camera camera = mc.gameRenderer.getCamera();
      if (camera == null) {
         return false;
      }
      Vec3d cameraPos = camera.getCameraPos();
      this.camX = cameraPos.x;
      this.camY = cameraPos.y;
      this.camZ = cameraPos.z;

      Matrix4f proj = new Matrix4f(projection);
      toOpenGlDepth(proj);
      load(combined, proj);
      combined.mul(load(worldSpace, view));
      clipMat.set(proj).mul(view);
      frustum.set(clipMat, true);

      viewport[0] = 0;
      viewport[1] = 0;
      viewport[2] = width;
      viewport[3] = height;
      displayHeight = height;
      screenW = width / SCALE;
      screenH = height / SCALE;
      this.valid = true;
      return true;
   }

   private static void toOpenGlDepth(Matrix4f matrix) {
      matrix.m02(2.0F * matrix.m02() - matrix.m03());
      matrix.m12(2.0F * matrix.m12() - matrix.m13());
      matrix.m22(2.0F * matrix.m22() - matrix.m23());
      matrix.m32(2.0F * matrix.m32() - matrix.m33());
   }

   private static Matrix4d load(Matrix4d target, Matrix4f source) {
      return target.m00(source.m00()).m01(source.m01()).m02(source.m02()).m03(source.m03())
            .m10(source.m10()).m11(source.m11()).m12(source.m12()).m13(source.m13())
            .m20(source.m20()).m21(source.m21()).m22(source.m22()).m23(source.m23())
            .m30(source.m30()).m31(source.m31()).m32(source.m32()).m33(source.m33());
   }

   public Vector4d getVector4D(Entity entity, float tickDelta, Vector4d out) {
      if (entity == null || mc.world == null || mc.gameRenderer.getCamera() == null) {
         return null;
      }
      int width = mc.getWindow().getFramebufferWidth();
      int height = mc.getWindow().getFramebufferHeight();
      if (!prepareFrame(width, height)) {
         return null;
      }
      Vec3d interpolated = entity.getLerpedPos(tickDelta);
      Box bounds = entity.getBoundingBox().offset(interpolated.x - entity.getX(),
            interpolated.y - entity.getY(), interpolated.z - entity.getZ());
      if (bounds.contains(camX, camY, camZ)) {
         return null;
      }
      double minWX = bounds.minX, maxWX = bounds.maxX;
      double minWY = bounds.minY, maxWY = bounds.maxY;
      double minWZ = bounds.minZ, maxWZ = bounds.maxZ;
      if (!inFrustum(minWX, minWY, minWZ, maxWX, maxWY, maxWZ)) {
         return null;
      }

      fillCorner(0, minWX, minWY, minWZ);
      fillCorner(1, minWX, minWY, maxWZ);
      fillCorner(2, maxWX, minWY, minWZ);
      fillCorner(3, maxWX, minWY, maxWZ);
      fillCorner(4, minWX, maxWY, minWZ);
      fillCorner(5, minWX, maxWY, maxWZ);
      fillCorner(6, maxWX, maxWY, minWZ);
      fillCorner(7, maxWX, maxWY, maxWZ);

      double minX = Double.MAX_VALUE;
      double minY = Double.MAX_VALUE;
      double maxX = -Double.MAX_VALUE;
      double maxY = -Double.MAX_VALUE;
      int visibleCorners = 0;
      for (int i = 0; i < 8; i++) {
         int c = i * 4;
         if (clip[c + 2] + clip[c + 3] < 0.0 || clip[c + 3] <= 1.0E-6) {
            continue;
         }
         visibleCorners++;
         project(clip[c], clip[c + 1], clip[c + 3]);
         minX = Math.min(minX, screenX);
         minY = Math.min(minY, screenY);
         maxX = Math.max(maxX, screenX);
         maxY = Math.max(maxY, screenY);
      }
      for (int e = 0; e < EDGES.length; e += 2) {
         int a = EDGES[e] * 4;
         int b = EDGES[e + 1] * 4;
         double nearA = clip[a + 2] + clip[a + 3];
         double nearB = clip[b + 2] + clip[b + 3];
         if ((nearA >= 0.0) == (nearB >= 0.0)) {
            continue;
         }
         double t = nearA / (nearA - nearB);
         double w = clip[a + 3] + t * (clip[b + 3] - clip[a + 3]);
         if (w <= 1.0E-6) {
            continue;
         }
         project(clip[a] + t * (clip[b] - clip[a]), clip[a + 1] + t * (clip[b + 1] - clip[a + 1]), w);
         minX = Math.min(minX, screenX);
         minY = Math.min(minY, screenY);
         maxX = Math.max(maxX, screenX);
         maxY = Math.max(maxY, screenY);
      }
      if (visibleCorners == 0 && minX == Double.MAX_VALUE) {
         return null;
      }
      if (maxX < 0.0 || minX > screenW || maxY < 0.0 || minY > screenH) {
         return null;
      }
      minX = Math.max(-screenW, minX);
      minY = Math.max(-screenH, minY);
      maxX = Math.min(screenW * 2.0, maxX);
      maxY = Math.min(screenH * 2.0, maxY);
      return out.set(minX, minY, maxX, maxY);
   }

   private void fillCorner(int index, double x, double y, double z) {
      scratch.set(x - camX, y - camY, z - camZ, 1.0);
      combined.transform(scratch);
      int c = index * 4;
      clip[c] = scratch.x;
      clip[c + 1] = scratch.y;
      clip[c + 2] = scratch.z;
      clip[c + 3] = scratch.w;
   }

   public double[] projectPoint(net.minecraft.util.math.Vec3d worldPos) {
      if (mc.gameRenderer.getCamera() == null) return null;
      int width = mc.getWindow().getFramebufferWidth();
      int height = mc.getWindow().getFramebufferHeight();
      if (!prepareFrame(width, height)) return null;
      scratch.set(worldPos.x - camX, worldPos.y - camY, worldPos.z - camZ, 1.0);
      combined.transform(scratch);
      if (scratch.w <= 0.0001D) return null;
      project(scratch.x, scratch.y, scratch.w);
      return new double[]{screenX, screenY};
   }

   private void project(double clipX, double clipY, double w) {
      double invW = 1.0 / w;
      screenX = (viewport[0] + (clipX * invW * 0.5 + 0.5) * viewport[2]) / SCALE;
      screenY = (displayHeight - viewport[1] - (clipY * invW * 0.5 + 0.5) * viewport[3]) / SCALE;
   }

   private boolean inFrustum(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
      int width = mc.getWindow().getFramebufferWidth();
      int height = mc.getWindow().getFramebufferHeight();
      if (!prepareFrame(width, height)) {
         return true;
      }
      return frustum.testAab((float) (minX - camX), (float) (minY - camY), (float) (minZ - camZ),
            (float) (maxX - camX), (float) (maxY - camY), (float) (maxZ - camZ));
   }

   public static double centerX(Vector4d box) {
      return box.x + (box.z - box.x) * 0.5;
   }

}
