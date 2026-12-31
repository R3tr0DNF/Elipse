package io.github.r3tr0.elipse.ui;

import javafx.animation.AnimationTimer;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

/**
 * Displays an image filling the whole available area without distorting it: the source
 * viewport is recalculated on every resize ("cover" crop). Corners can be rounded with
 * {@link #setRadius(double)}.
 *
 * <p>When {@link #enableDrift()} is called the crop performs a slow, continuous camera
 * movement (pan + gentle zoom), similar to a live wallpaper. It reuses the original image,
 * so no video or extra asset is required.</p>
 */
final class CoverPane extends Region {

    private static final double PAN_X_PERIOD = 31.0;
    private static final double PAN_Y_PERIOD = 23.0;
    private static final double ZOOM_PERIOD = 43.0;
    private static final double FRAME_INTERVAL_NANOS = 30_000_000L;

    private final Image image;
    private final ImageView view = new ImageView();
    private final Rectangle clip = new Rectangle();
    private final double focusX;
    private final double focusY;
    private double radius;
    private boolean driftEnabled;
    private AnimationTimer driftTimer;
    private long driftStartNanos;
    private long lastDriftFrame;
    private double driftSeconds;

    CoverPane(Image image, double focusX, double focusY) {
        this.image = image;
        this.focusX = Math.max(0, Math.min(1, focusX));
        this.focusY = Math.max(0, Math.min(1, focusY));
        getStyleClass().add("cover-pane");
        setMinSize(0, 0);
        if (image != null) {
            view.setImage(image);
            view.setPreserveRatio(false);
            view.setSmooth(true);
            view.setMouseTransparent(true);
            view.setManaged(false);
            getChildren().add(view);
        }
        setClip(clip);
    }

    void setRadius(double radius) {
        this.radius = Math.max(0, radius);
        clip.setArcWidth(this.radius * 2);
        clip.setArcHeight(this.radius * 2);
        requestLayout();
    }

    /** Starts a subtle, endless pan/zoom animation while this pane is attached to a scene. */
    void enableDrift() {
        if (driftEnabled) {
            return;
        }
        driftEnabled = true;
        sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (!driftEnabled) {
                return;
            }
            if (newScene != null) {
                startDrift();
            } else {
                stopDrift();
            }
        });
        if (getScene() != null) {
            startDrift();
        }
        requestLayout();
    }

    private void startDrift() {
        if (driftTimer != null) {
            return;
        }
        if (Ui.reducedMotion()) {
            driftSeconds = 0;
            applyViewport();
            return;
        }
        driftStartNanos = 0;
        lastDriftFrame = 0;
        driftTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (getScene() == null) {
                    stopDrift();
                    return;
                }
                if (Ui.reducedMotion()) {
                    stopDrift();
                    driftSeconds = 0;
                    applyViewport();
                    return;
                }
                if (driftStartNanos == 0) {
                    driftStartNanos = now - (long) (driftSeconds * 1_000_000_000L);
                }
                if (lastDriftFrame != 0 && now - lastDriftFrame < FRAME_INTERVAL_NANOS) {
                    return;
                }
                lastDriftFrame = now;
                driftSeconds = (now - driftStartNanos) / 1_000_000_000.0;
                applyViewport();
            }
        };
        driftTimer.start();
    }

    private void stopDrift() {
        if (driftTimer != null) {
            driftTimer.stop();
            driftTimer = null;
        }
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        clip.setWidth(width);
        clip.setHeight(height);
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return;
        }
        view.setFitWidth(width);
        view.setFitHeight(height);
        view.resizeRelocate(0, 0, width, height);
        if (driftEnabled && driftTimer == null && getScene() != null && !Ui.reducedMotion()) {
            startDrift();
        }
        applyViewport();
    }

    private void applyViewport() {
        double width = getWidth();
        double height = getHeight();
        if (width <= 0 || height <= 0 || image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return;
        }
        double sourceWidth = image.getWidth();
        double sourceHeight = image.getHeight();
        double targetAspect = width / height;
        double sourceAspect = sourceWidth / sourceHeight;
        double viewX = 0;
        double viewY = 0;
        double viewWidth = sourceWidth;
        double viewHeight = sourceHeight;
        if (sourceAspect > targetAspect) {
            viewWidth = sourceHeight * targetAspect;
            viewX = (sourceWidth - viewWidth) * focusX;
        } else if (sourceAspect < targetAspect) {
            viewHeight = sourceWidth / targetAspect;
            viewY = (sourceHeight - viewHeight) * focusY;
        }
        if (driftEnabled && !Ui.reducedMotion()) {
            double t = driftSeconds;
            double zoom = 1.19 + 0.05 * Math.sin(t * 2 * Math.PI / ZOOM_PERIOD);
            double zoomedWidth = viewWidth / zoom;
            double zoomedHeight = viewHeight / zoom;
            double centerX = viewX + viewWidth / 2.0
                    + Math.sin(t * 2 * Math.PI / PAN_X_PERIOD) * sourceWidth * 0.052;
            double centerY = viewY + viewHeight / 2.0
                    + Math.sin(t * 2 * Math.PI / PAN_Y_PERIOD + 1.1) * sourceHeight * 0.028;
            double minCenterX = zoomedWidth / 2.0;
            double maxCenterX = sourceWidth - minCenterX;
            double minCenterY = zoomedHeight / 2.0;
            double maxCenterY = sourceHeight - minCenterY;
            centerX = Math.max(minCenterX, Math.min(maxCenterX, centerX));
            centerY = Math.max(minCenterY, Math.min(maxCenterY, centerY));
            viewX = centerX - zoomedWidth / 2.0;
            viewY = centerY - zoomedHeight / 2.0;
            viewWidth = zoomedWidth;
            viewHeight = zoomedHeight;
        }
        view.setViewport(new Rectangle2D(viewX, viewY, viewWidth, viewHeight));
    }
}
