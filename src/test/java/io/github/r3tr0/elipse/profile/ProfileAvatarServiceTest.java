package io.github.r3tr0.elipse.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.r3tr0.elipse.config.ConfigService;
import io.github.r3tr0.elipse.config.LauncherConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileAvatarServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void assignsAnySupportedImageAndStoresItAsPng() throws Exception {
        Path source = tempDir.resolve("custom-avatar.jpg");
        BufferedImage image = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, 320, 180);
        graphics.dispose();
        assertTrue(ImageIO.write(image, "jpg", source.toFile()));

        ConfigService noSave = new ConfigService() {
            @Override
            public void save(LauncherConfig config) {
                // Keep the test isolated from the real user configuration.
            }
        };
        ProfileAvatarService service = new ProfileAvatarService(noSave, tempDir.resolve("appdata"));
        PlayerProfile profile = new PlayerProfile("Tester");
        LauncherConfig config = new LauncherConfig();

        Path stored = service.assignAvatar(config, profile, source);

        assertEquals(profile.getId() + ".png", profile.getAvatarFileName());
        assertTrue(Files.isRegularFile(stored));
        BufferedImage storedImage = ImageIO.read(stored.toFile());
        assertNotNull(storedImage);
        assertEquals(320, storedImage.getWidth());
        assertEquals(180, storedImage.getHeight());

        ProfileAvatarService.ResolvedAvatar resolved = service.resolveDisplayAvatar(profile);
        assertTrue(resolved.isPresent());
        assertTrue(resolved.custom());
        assertFalse(resolved.faceCrop());
        assertEquals("Avatar local", resolved.label());
    }

    @Test
    void keepsLegacyLocalAvatarFilesReadableAsFaceTextures() throws Exception {
        Path legacyDir = tempDir.resolve("appdata").resolve("skins");
        Files.createDirectories(legacyDir);
        Path legacyFile = legacyDir.resolve("legacy.png");
        BufferedImage texture = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        assertTrue(ImageIO.write(texture, "png", legacyFile.toFile()));

        ConfigService noSave = new ConfigService() {
            @Override
            public void save(LauncherConfig config) {
            }
        };
        ProfileAvatarService service = new ProfileAvatarService(noSave, tempDir.resolve("appdata"));
        PlayerProfile profile = new PlayerProfile("Legacy");
        profile.setAvatarFileName("legacy.png");

        ProfileAvatarService.ResolvedAvatar resolved = service.resolveDisplayAvatar(profile);
        assertTrue(resolved.isPresent());
        assertTrue(resolved.faceCrop());
        assertEquals(legacyFile.toAbsolutePath().normalize(), resolved.path());
    }

    @Test
    void serializesAvatarFileNameAndReadsLegacyAvatarKey() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode legacy = mapper.readTree("""
                {
                  "id": "d8d47c2b-b581-490d-a02c-f1ae6dd8a030",
                  "username": "R3tr0",
                  "accountType": "offline",
                  "skinFileName": "d8d47c2b-b581-490d-a02c-f1ae6dd8a030.png"
                }
                """);
        PlayerProfile profile = mapper.treeToValue(legacy, PlayerProfile.class);
        assertEquals("d8d47c2b-b581-490d-a02c-f1ae6dd8a030.png", profile.getAvatarFileName());

        String serialized = mapper.writeValueAsString(profile);
        assertTrue(serialized.contains("\"avatarFileName\""));
        assertFalse(serialized.contains("skinFileName"));
    }

    @Test
    void reportsDefaultAvatarWhenNothingIsConfigured() {
        ConfigService noSave = new ConfigService() {
            @Override
            public void save(LauncherConfig config) {
            }
        };
        ProfileAvatarService service = new ProfileAvatarService(noSave, tempDir.resolve("empty-appdata"));
        ProfileAvatarService.ResolvedAvatar resolved = service.resolveDisplayAvatar(new PlayerProfile("Fresh"));
        assertFalse(resolved.isPresent());
        assertEquals("Avatar por defecto", resolved.label());
    }
}
