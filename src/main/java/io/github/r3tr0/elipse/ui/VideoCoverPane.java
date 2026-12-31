package io.github.r3tr0.elipse.ui;

import javafx.animation.FadeTransition;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.net.URL;

/**
 * Animated "live wallpaper" for the Home hero. Plays a muted, looping video cropped to
 * cover the available area, with the static banner behind it as a graceful fallback
 * while the video loads or if the platform cannot decode it.
 */
final class VideoCoverPane extends StackPane {

    private final CoverPane fallback;
    private final MediaView mediaView = new MediaView();
    private final Rectangle clip = new Rectangle();
    private final String videoResource;
    private final ReadOnlyBooleanWrapper available = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper userPaused = new ReadOnlyBooleanWrapper(false);
    private MediaPlayer player;
    private Media media;
    private FadeTransition revealFade;
    private double radius;
    private double sourceWidth = 16.0;
    private double sourceHeight = 9.0;
    private boolean active;
    private boolean failed;

    VideoCoverPane(String fallbackResource, double focusX, double focusY, String videoResource) {
        this.videoResource = videoResource;
        this.fallback = new CoverPane(Ui.loadImage(fallbackResource), focusX, focusY);
        mediaView.setManaged(false);
        mediaView.setPreserveRatio(false);
        mediaView.setSmooth(true);
        mediaView.setMouseTransparent(true);
        mediaView.setOpacity(0);
        getChildren().addAll(fallback, mediaView);
        setClip(clip);
        setMinSize(0, 0);
        sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene != null && active) {
                startOrResume();
            }
        });
    }

    void setRadius(double radius) {
        this.radius = Math.max(0, radius);
        clip.setArcWidth(this.radius * 2);
        clip.setArcHeight(this.radius * 2);
    }

    ReadOnlyBooleanProperty availableProperty() {
        return available.getReadOnlyProperty();
    }

    boolean isAvailable() {
        return available.get();
    }

    ReadOnlyBooleanProperty userPausedProperty() {
        return userPaused.getReadOnlyProperty();
    }

    boolean isUserPaused() {
        return userPaused.get();
    }

    /** Pauses or resumes the hero video on explicit user request. */
    void toggleUserPaused() {
        if (failed) {
            return;
        }
        boolean paused = !userPaused.get();
        userPaused.set(paused);
        if (paused) {
            pausePlayer();
        } else if (active && getScene() != null) {
            startOrResume();
        }
    }

    /** Starts (or resumes) the wallpaper while the Home page is visible. */
    void play() {
        active = true;
        if (Ui.reducedMotion()) {
            useFallback();
            return;
        }
        if (getScene() != null) {
            startOrResume();
        }
    }

    /** Pauses playback while Home is not on screen, keeping the media ready to resume. */
    void pause() {
        active = false;
        pausePlayer();
    }

    /** Stops and releases the media player. */
    void dispose() {
        active = false;
        available.set(false);
        disposePlayer();
        media = null;
    }

    private void startOrResume() {
        if (Ui.reducedMotion()) {
            useFallback();
            return;
        }
        if (failed || userPaused.get()) {
            return;
        }
        if (player != null) {
            MediaPlayer.Status status = player.getStatus();
            if (status == MediaPlayer.Status.PLAYING) {
                revealVideo();
            } else if (status == MediaPlayer.Status.PAUSED || status == MediaPlayer.Status.STOPPED
                    || status == MediaPlayer.Status.READY) {
                player.play();
            }
            return;
        }
        URL resource = VideoCoverPane.class.getResource(videoResource);
        if (resource == null) {
            useFallback();
            return;
        }
        try {
            media = new Media(resource.toExternalForm());
            media.widthProperty().addListener((observable, oldValue, newValue) -> {
                updateSourceSize();
                requestLayout();
            });
            media.heightProperty().addListener((observable, oldValue, newValue) -> {
                updateSourceSize();
                requestLayout();
            });
            media.setOnError(this::useFallback);
            updateSourceSize();
            MediaPlayer created = new MediaPlayer(media);
            created.setCycleCount(MediaPlayer.INDEFINITE);
            created.setMute(true);
            created.setAutoPlay(false);
            created.setOnError(this::useFallback);
            created.errorProperty().addListener((observable, oldError, newError) -> {
                if (newError != null) {
                    useFallback();
                }
            });
            created.statusProperty().addListener((observable, oldStatus, newStatus) -> {
                if (newStatus == MediaPlayer.Status.READY) {
                    if (active && getScene() != null && !userPaused.get() && !Ui.reducedMotion()) {
                        created.play();
                    }
                } else if (newStatus == MediaPlayer.Status.PLAYING) {
                    if (Ui.reducedMotion()) {
                        useFallback();
                        return;
                    }
                    if (userPaused.get() || !active || getScene() == null) {
                        created.pause();
                        return;
                    }
                    available.set(true);
                    revealVideo();
                } else if (newStatus == MediaPlayer.Status.PAUSED) {
                    if (active && getScene() != null && !userPaused.get() && !Ui.reducedMotion()) {
                        created.play();
                    }
                } else if (newStatus == MediaPlayer.Status.STOPPED || newStatus == MediaPlayer.Status.DISPOSED) {
                    available.set(false);
                }
            });
            player = created;
            mediaView.setMediaPlayer(player);
            if (active && getScene() != null && !userPaused.get() && !Ui.reducedMotion()) {
                player.play();
            }
        } catch (Exception error) {
            useFallback();
        }
    }

    private void pausePlayer() {
        if (player == null) {
            return;
        }
        try {
            player.pause();
        } catch (Exception ignored) {
            // Already stopped or disposed.
        }
    }

    private void disposePlayer() {
        if (revealFade != null) {
            revealFade.stop();
            revealFade = null;
        }
        if (player != null) {
            MediaPlayer toDispose = player;
            player = null;
            try {
                toDispose.stop();
            } catch (Exception ignored) {
                // The player may already be stopped.
            }
            try {
                toDispose.dispose();
            } catch (Exception ignored) {
                // Nothing else to release.
            }
        }
        mediaView.setMediaPlayer(null);
    }

    private void revealVideo() {
        if (mediaView.getOpacity() >= 0.999) {
            return;
        }
        if (Ui.reducedMotion()) {
            if (revealFade != null) {
                revealFade.stop();
                revealFade = null;
            }
            mediaView.setOpacity(1.0);
            return;
        }
        if (revealFade != null) {
            revealFade.stop();
        }
        revealFade = new FadeTransition(Duration.millis(600), mediaView);
        revealFade.setFromValue(mediaView.getOpacity());
        revealFade.setToValue(1.0);
        revealFade.play();
    }

    private void updateSourceSize() {
        if (media != null && media.getWidth() > 0 && media.getHeight() > 0) {
            sourceWidth = media.getWidth();
            sourceHeight = media.getHeight();
        }
    }

    private void useFallback() {
        if (failed) {
            return;
        }
        failed = true;
        available.set(false);
        disposePlayer();
        mediaView.setVisible(false);
        mediaView.setOpacity(0);
        fallback.setVisible(true);
        fallback.enableDrift();
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        clip.setWidth(width);
        clip.setHeight(height);
        super.layoutChildren();
        if (width <= 0 || height <= 0 || sourceWidth <= 0 || sourceHeight <= 0) {
            return;
        }
        double scale = Math.max(width / sourceWidth, height / sourceHeight);
        double fitWidth = sourceWidth * scale;
        double fitHeight = sourceHeight * scale;
        mediaView.setFitWidth(fitWidth);
        mediaView.setFitHeight(fitHeight);
        mediaView.resizeRelocate((width - fitWidth) / 2.0, (height - fitHeight) / 2.0, fitWidth, fitHeight);
    }
}
