package io.github.r3tr0.elipse.ui;

import io.github.r3tr0.elipse.profile.PlayerProfile;
import io.github.r3tr0.elipse.profile.ProfileAvatarService;
import javafx.geometry.Rectangle2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Square profile avatar with rounded corners. Custom images are center-cropped to fill the
 * square, Minecraft account textures are drawn as a face, and the bundled default image is used
 * when no avatar is available.
 */
final class ProfileAvatar extends StackPane {

    private static final String DEFAULT_AVATAR_RESOURCE = "/images/avatar-default.jpg";
    private static final String[] FALLBACK_FACE = {
            "hhhhhhhh",
            "hhhhhhhh",
            "hhsssshh",
            "hsessesh",
            "hsssnssh",
            "hssssssh",
            "bbssssbb",
            "ddccccdd"
    };

    private final double size;
    private final ProfileAvatarService avatarService;
    private final Canvas fallback = new Canvas();

    ProfileAvatar(PlayerProfile profile, double size, double cornerRadius, ProfileAvatarService avatarService) {
        this.size = size;
        this.avatarService = avatarService;
        getStyleClass().add("profile-avatar");
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);

        Rectangle clip = new Rectangle(size, size);
        clip.setArcWidth(cornerRadius * 2);
        clip.setArcHeight(cornerRadius * 2);
        setClip(clip);

        refresh(profile);
    }

    void refresh(PlayerProfile profile) {
        getChildren().clear();
        ProfileAvatarService.ResolvedAvatar avatar = profile == null || avatarService == null
                ? ProfileAvatarService.ResolvedAvatar.NONE
                : avatarService.resolveDisplayAvatar(profile);
        if (avatar.isPresent()) {
            Image image = loadFileImage(avatar.path());
            if (image != null) {
                if (avatar.faceCrop()) {
                    if (image.getWidth() >= 64) {
                        getChildren().add(face(image, 8));
                        if (image.getHeight() >= 64) {
                            getChildren().add(face(image, 40));
                        }
                        return;
                    }
                } else {
                    getChildren().add(coverImage(image));
                    return;
                }
            }
        }

        Image defaultImage = Ui.loadImage(DEFAULT_AVATAR_RESOURCE);
        if (defaultImage != null && !defaultImage.isError() && defaultImage.getWidth() > 0) {
            getChildren().add(coverImage(defaultImage));
            return;
        }
        fallback.setWidth(size);
        fallback.setHeight(size);
        drawFallback();
        getChildren().add(fallback);
    }

    private static Image loadFileImage(Path path) {
        try (InputStream stream = Files.newInputStream(path)) {
            Image image = new Image(stream);
            return image.isError() ? null : image;
        } catch (Exception error) {
            return null;
        }
    }

    private ImageView coverImage(Image image) {
        ImageView view = new ImageView(image);
        double width = image.getWidth();
        double height = image.getHeight();
        double side = Math.min(width, height);
        view.setViewport(new Rectangle2D((width - side) / 2.0, (height - side) / 2.0, side, side));
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setPreserveRatio(false);
        view.setSmooth(true);
        return view;
    }

    private ImageView face(Image image, double sourceX) {
        ImageView view = new ImageView(image);
        view.setViewport(new Rectangle2D(sourceX, 8, 8, 8));
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setSmooth(false);
        return view;
    }

    private void drawFallback() {
        GraphicsContext graphics = fallback.getGraphicsContext2D();
        graphics.clearRect(0, 0, size, size);
        double pixel = size / 8.0;
        for (int y = 0; y < FALLBACK_FACE.length; y++) {
            for (int x = 0; x < FALLBACK_FACE[y].length(); x++) {
                String color = switch (FALLBACK_FACE[y].charAt(x)) {
                    case 'h' -> "#5a3a24";
                    case 'e' -> "#22303c";
                    case 'n' -> "#b37850";
                    case 'b' -> "#6a4a30";
                    case 'd' -> "#274843";
                    case 'c' -> "#3f7770";
                    default -> "#cf966c";
                };
                graphics.setFill(Color.web(color));
                graphics.fillRect(x * pixel, y * pixel, pixel + 0.3, pixel + 0.3);
            }
        }
    }
}
