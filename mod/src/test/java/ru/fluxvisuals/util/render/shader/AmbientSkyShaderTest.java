package ru.fluxvisuals.util.render.shader;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AmbientSkyShaderTest {
   @Test
   void ambientSkyShadersArePackagedWithMinecraftExtensions() throws Exception {
      assertPackaged("/assets/fluxvisuals/shaders/shaders/ambient/ambient_sky.vsh");
      assertPackaged("/assets/fluxvisuals/shaders/shaders/ambient/ambient_sky.fsh");
      assertPackaged("/assets/fluxvisuals/shaders/shaders/ambient/ambient_sky_composite.fsh");
      assertPackaged("/assets/fluxvisuals/shaders/shaders/ambient/ambient_sky_opaque.fsh");

      String fragment = read("/assets/fluxvisuals/shaders/shaders/ambient/ambient_sky.fsh");
      assertTrue(fragment.contains("layout(std140) uniform AmbientSkyData"),
            "Ambient sky fragment must declare AmbientSkyData for the UBO writer");
      assertTrue(fragment.contains("uniform sampler2D DepthSampler"),
            "Ambient sky fragment must keep the scene-depth occlusion sampler");
   }

   private static void assertPackaged(String path) throws Exception {
      try (InputStream stream = AmbientSkyShaderTest.class.getResourceAsStream(path)) {
         assertNotNull(stream, path + " must be packaged as a resource");
      }
   }

   private static String read(String path) throws Exception {
      try (InputStream stream = AmbientSkyShaderTest.class.getResourceAsStream(path)) {
         assertNotNull(stream, path + " must be packaged as a resource");
         return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
      }
   }
}
