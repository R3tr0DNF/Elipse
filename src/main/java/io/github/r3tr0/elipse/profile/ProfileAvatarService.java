package io.github.r3tr0.elipse.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.r3tr0.elipse.config.AppPaths;
import io.github.r3tr0.elipse.config.ConfigService;
import io.github.r3tr0.elipse.config.LauncherConfig;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public class ProfileAvatarService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(4);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(7);
    private static final int MAX_REMOTE_AVATAR_BYTES = 1_000_000;
    private static final long MAX_LOCAL_IMAGE_BYTES = 25L * 1024 * 1024;
    private static final int MAX_LOCAL_IMAGE_SIDE = 4096;

    private final ConfigService configService;
    private final Path baseDirectory;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private boolean microsoftAccountResolved;
    private String microsoftAccountUuid;

    /**
     * An avatar ready to be rendered in the UI. {@code faceCrop} is true for Minecraft account
     * textures (remote or legacy local files), which are drawn as a face instead of a full image.
     */
    public record ResolvedAvatar(Path path, String label, boolean custom, boolean faceCrop) {
        public static final ResolvedAvatar NONE = new ResolvedAvatar(null, "Avatar por defecto", false, false);

        public boolean isPresent() {
            return path != null;
        }
    }

    public ProfileAvatarService(ConfigService configService) {
        this(configService, AppPaths.getConfigDirectory());
    }

    ProfileAvatarService(ConfigService configService, Path baseDirectory) {
        this.configService = configService;
        this.baseDirectory = baseDirectory.toAbsolutePath().normalize();
    }

    /**
     * Copies any supported image (PNG, JPG, GIF or BMP) into the local avatar store, converting it
     * to PNG so it can be rendered safely as the profile avatar.
     */
    public Path assignAvatar(LauncherConfig config, PlayerProfile profile, Path source) throws IOException {
        if (profile == null) {
            throw new IllegalArgumentException("Perfil no válido.");
        }
        if (source == null || !Files.isRegularFile(source)) {
            throw new IOException("Selecciona un archivo de imagen válido.");
        }
        if (Files.size(source) > MAX_LOCAL_IMAGE_BYTES) {
            throw new IOException("La imagen es demasiado grande (máximo 25 MB).");
        }

        BufferedImage image;
        try {
            image = ImageIO.read(source.toFile());
        } catch (IOException error) {
            throw new IOException("No se pudo leer la imagen seleccionada.", error);
        }
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            throw new IOException("Selecciona una imagen válida (PNG, JPG, GIF o BMP).");
        }
        if (image.getWidth() > MAX_LOCAL_IMAGE_SIDE || image.getHeight() > MAX_LOCAL_IMAGE_SIDE) {
            throw new IOException("La imagen es demasiado grande (máximo 4096×4096 píxeles).");
        }

        Path avatarsDirectory = avatarsDirectory();
        Files.createDirectories(avatarsDirectory);

        String fileName = profile.getId() + ".png";
        Path destination = avatarsDirectory.resolve(fileName).normalize();
        if (!destination.startsWith(avatarsDirectory)) {
            throw new IOException("La ruta del avatar no es válida.");
        }

        Path temporary = avatarsDirectory.resolve(profile.getId() + ".png.download");
        try {
            BufferedImage normalized = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = normalized.createGraphics();
            try {
                graphics.drawImage(image, 0, 0, null);
            } finally {
                graphics.dispose();
            }
            if (!ImageIO.write(normalized, "png", temporary.toFile())) {
                throw new IOException("No se pudo guardar la imagen seleccionada.");
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }

        profile.setAvatarFileName(fileName);
        configService.save(config);
        return destination;
    }

    /** Locally assigned avatar file (new avatar store, with fallback to the legacy folder). */
    public Path resolveCustomAvatar(PlayerProfile profile) {
        if (profile == null || profile.getAvatarFileName().isBlank()) {
            return null;
        }

        Path avatarsDirectory = avatarsDirectory();
        Path avatarPath = avatarsDirectory.resolve(profile.getAvatarFileName()).normalize();
        if (avatarPath.startsWith(avatarsDirectory) && Files.isRegularFile(avatarPath)) {
            return avatarPath;
        }

        Path legacyDirectory = legacyAvatarDirectory();
        Path legacyPath = legacyDirectory.resolve(profile.getAvatarFileName()).normalize();
        if (legacyPath.startsWith(legacyDirectory) && Files.isRegularFile(legacyPath)) {
            return legacyPath;
        }
        return null;
    }

    /**
     * Avatar used in the launcher UI. Priority: manually assigned local avatar, the cached Mojang
     * texture for the profile name, and finally the Minecraft texture of the Microsoft account
     * signed in on this PC. When none is available the bundled default avatar is used by the renderer.
     */
    public ResolvedAvatar resolveDisplayAvatar(PlayerProfile profile) {
        if (profile == null) {
            return ResolvedAvatar.NONE;
        }
        Path local = resolveCustomAvatar(profile);
        if (local != null) {
            boolean legacyTexture = !local.startsWith(avatarsDirectory());
            return new ResolvedAvatar(local, "Avatar local", true, legacyTexture);
        }
        String username = profile.getUsername() == null ? "" : profile.getUsername().trim();
        if (!username.isBlank() && !profile.isDefaultPlaceholder()) {
            Path mojang = cachedRemoteAvatar(mojangCacheFileName(username));
            if (mojang != null) {
                return new ResolvedAvatar(mojang, "Avatar de tu cuenta de Minecraft", false, true);
            }
        }
        Path account = cachedMicrosoftAccountAvatar();
        if (account != null) {
            return new ResolvedAvatar(account, "Avatar de tu cuenta Microsoft", false, true);
        }
        return ResolvedAvatar.NONE;
    }

    /**
     * Downloads (and caches) the public Mojang avatar texture matching the profile username.
     * Returns true when the cached file was created or updated.
     */
    public boolean refreshMojangAvatar(PlayerProfile profile) {
        if (profile == null || resolveCustomAvatar(profile) != null || profile.isDefaultPlaceholder()) {
            return false;
        }
        String username = profile.getUsername() == null ? "" : profile.getUsername().trim();
        if (!username.matches("[A-Za-z0-9_]{3,16}")) {
            return false;
        }
        String fileName = mojangCacheFileName(username);
        if (fileName == null) {
            return false;
        }
        Path destination = cacheDirectory().resolve(fileName).normalize();
        try {
            String uuid = lookupMojangUuid(username);
            if (uuid == null) {
                return false;
            }
            String avatarTextureUrl = lookupAvatarTextureUrl(uuid);
            if (avatarTextureUrl == null) {
                return false;
            }
            byte[] bytes = download(avatarTextureUrl);
            if (!isValidMinecraftAvatarTexture(bytes)) {
                return false;
            }
            return writeCacheIfChanged(destination, bytes);
        } catch (Exception error) {
            return false;
        }
    }

    /**
     * Refreshes the current avatar texture of the Microsoft account found in the local Minecraft
     * account store. Returns true when the cached file was created or updated.
     */
    public boolean refreshMicrosoftAccountAvatar() {
        String uuid = microsoftAccountUuid();
        if (uuid == null) {
            return false;
        }
        try {
            String avatarTextureUrl = lookupAvatarTextureUrl(uuid);
            if (avatarTextureUrl == null) {
                return false;
            }
            byte[] bytes = download(avatarTextureUrl);
            if (!isValidMinecraftAvatarTexture(bytes)) {
                return false;
            }
            Path destination = accountCachePath(uuid);
            return destination != null && writeCacheIfChanged(destination, bytes);
        } catch (Exception error) {
            return false;
        }
    }

    // ----------------------------------------------------------------------------- remote lookups

    private String lookupMojangUuid(String username) throws IOException, InterruptedException {
        String encoded = URLEncoder.encode(username, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + encoded))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", "ElipseLauncher")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 204 || response.statusCode() == 404) {
            return null;
        }
        if (response.statusCode() != 200) {
            throw new IOException("Mojang lookup respondió HTTP " + response.statusCode());
        }
        return normalizeUuid(mapper.readTree(response.body()).path("id").asText(""));
    }

    private String lookupAvatarTextureUrl(String uuid) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", "ElipseLauncher")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            return null;
        }
        JsonNode properties = mapper.readTree(response.body()).path("properties");
        if (!properties.isArray()) {
            return null;
        }
        for (JsonNode property : properties) {
            if (!"textures".equals(property.path("name").asText())) {
                continue;
            }
            String encoded = property.path("value").asText("");
            if (encoded.isBlank()) {
                continue;
            }
            try {
                byte[] decoded = Base64.getDecoder().decode(encoded);
                JsonNode textures = mapper.readTree(decoded).path("textures").path("SKIN");
                String url = textures.path("url").asText("");
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    return url;
                }
            } catch (IllegalArgumentException ignored) {
                // Malformed textures payload: keep looking for another property.
            }
        }
        return null;
    }

    private byte[] download(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", "ElipseLauncher")
                .GET()
                .build();
        HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("La descarga del avatar respondió HTTP " + response.statusCode());
        }
        byte[] body = response.body();
        if (body == null || body.length == 0 || body.length > MAX_REMOTE_AVATAR_BYTES) {
            throw new IOException("El avatar descargado no tiene un tamaño válido.");
        }
        return body;
    }

    private boolean isValidMinecraftAvatarTexture(byte[] bytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            return image != null && image.getWidth() == 64
                    && (image.getHeight() == 64 || image.getHeight() == 32);
        } catch (IOException error) {
            return false;
        }
    }

    private boolean writeCacheIfChanged(Path destination, byte[] bytes) throws IOException {
        Files.createDirectories(destination.getParent());
        if (Files.isRegularFile(destination)) {
            try {
                if (Arrays.equals(Files.readAllBytes(destination), bytes)) {
                    return false;
                }
            } catch (IOException ignored) {
                // A damaged cache is replaced below.
            }
        }
        Path temporary = destination.resolveSibling(destination.getFileName() + ".download");
        Files.write(temporary, bytes);
        try {
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
        }
        return true;
    }

    // ----------------------------------------------------------------------------- Microsoft account avatar

    private Path cachedMicrosoftAccountAvatar() {
        String uuid = microsoftAccountUuid();
        if (uuid == null) {
            return null;
        }
        Path path = accountCachePath(uuid);
        return path != null ? cachedRemoteAvatar(path.getFileName().toString()) : null;
    }

    private synchronized String microsoftAccountUuid() {
        if (microsoftAccountResolved) {
            return microsoftAccountUuid;
        }
        microsoftAccountResolved = true;
        Path minecraftDirectory = AppPaths.getDefaultMinecraftDirectory();
        for (String fileName : List.of("launcher_accounts_microsoft_store.json", "launcher_accounts.json")) {
            Path file = minecraftDirectory.resolve(fileName);
            if (!Files.isRegularFile(file)) {
                continue;
            }
            try {
                JsonNode root = mapper.readTree(file.toFile());
                JsonNode accounts = root.path("accounts");
                if (!accounts.isObject()) {
                    continue;
                }
                String activeId = root.path("activeAccountLocalId").asText("");
                if (!activeId.isBlank() && accounts.has(activeId)) {
                    String uuid = normalizeUuid(accounts.get(activeId).path("minecraftProfile").path("id").asText(""));
                    if (uuid != null) {
                        microsoftAccountUuid = uuid;
                        return uuid;
                    }
                }
                for (Iterator<JsonNode> iterator = accounts.elements(); iterator.hasNext(); ) {
                    JsonNode account = iterator.next();
                    String uuid = normalizeUuid(account.path("minecraftProfile").path("id").asText(""));
                    if (uuid != null) {
                        microsoftAccountUuid = uuid;
                        return uuid;
                    }
                }
            } catch (Exception ignored) {
                // Try the next account store.
            }
        }
        return null;
    }

    private static String normalizeUuid(String raw) {
        if (raw == null) {
            return null;
        }
        String clean = raw.trim().toLowerCase(Locale.ROOT).replace("-", "");
        return clean.matches("[0-9a-f]{32}") ? clean : null;
    }

    // ----------------------------------------------------------------------------- storage paths

    private Path avatarsDirectory() {
        return baseDirectory.resolve("avatars").normalize();
    }

    private Path cacheDirectory() {
        return avatarsDirectory().resolve("cache").normalize();
    }

    /** Legacy "skins" folder used before avatars were generalized; kept read-only for existing installs. */
    private Path legacyAvatarDirectory() {
        return baseDirectory.resolve("skins").normalize();
    }

    private Path cachedRemoteAvatar(String fileName) {
        if (fileName == null) {
            return null;
        }
        Path primaryDirectory = cacheDirectory();
        Path primary = primaryDirectory.resolve(fileName).normalize();
        if (primary.startsWith(primaryDirectory) && Files.isRegularFile(primary)) {
            return primary;
        }
        Path legacyDirectory = legacyAvatarDirectory().resolve("cache").normalize();
        Path legacy = legacyDirectory.resolve(fileName).normalize();
        if (legacy.startsWith(legacyDirectory) && Files.isRegularFile(legacy)) {
            return legacy;
        }
        return null;
    }

    private String mojangCacheFileName(String username) {
        String lower = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!lower.matches("[a-z0-9_]{3,16}")) {
            return null;
        }
        return "mojang-" + lower + ".png";
    }

    private Path accountCachePath(String uuid) {
        String clean = normalizeUuid(uuid);
        if (clean == null) {
            return null;
        }
        return cacheDirectory().resolve("account-" + clean + ".png").normalize();
    }
}
