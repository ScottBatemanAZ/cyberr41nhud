package io.github.scottbatemanaz.cyberr41nhud;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.View;

import io.github.scottbatemanaz.cyberr41nhud.draw.Backdrop;
import io.github.scottbatemanaz.cyberr41nhud.draw.CameraTile;
import io.github.scottbatemanaz.cyberr41nhud.draw.City;
import io.github.scottbatemanaz.cyberr41nhud.draw.ClockFace;
import io.github.scottbatemanaz.cyberr41nhud.draw.Fonts;
import io.github.scottbatemanaz.cyberr41nhud.draw.Palette;
import io.github.scottbatemanaz.cyberr41nhud.draw.Panels;
import io.github.scottbatemanaz.cyberr41nhud.draw.Rain;
import io.github.scottbatemanaz.cyberr41nhud.draw.Signs;
import io.github.scottbatemanaz.cyberr41nhud.draw.Skyline;
import io.github.scottbatemanaz.cyberr41nhud.scores.ScorePager;

/**
 * The HUD, drawn in a 1920×1080 design space scaled to the view. Over the live {@link City} it is
 * transparent; the still backgrounds it draws itself, with their signs and rain. Picture and chrome
 * are drawn once per look; each frame adds the moving parts, live text and the camera. This view
 * keeps the time for both layers: 30 frames a second.
 */
public final class HudView extends View implements Choreographer.FrameCallback {
    private static final long FRAME_NS = 33_000_000L;
    private static final long NET_REFRESH_MS = 10_000;

    private final DataHub hub;
    private final ZoneId zone;
    private final Fonts fonts;
    private final ClockFace clock;
    private final Background background;
    /** Null for a still background; then signs and rain are drawn here. */
    private final City city;
    private final Signs signs;
    private final Rain rain;
    private final Panels panels;
    private final CameraTile camera;
    private final String atmosLabel;

    private static final long FADE_MS = 1_000;

    /** The cached picture (null over the live city) and chrome for one look. */
    private static final class Layer {
        final Palette palette;
        final Bitmap back, front;

        Layer(Palette p, Bitmap back, Bitmap front) {
            this.palette = p;
            this.back = back;
            this.front = front;
        }

        void recycle() {
            if (back != null) back.recycle();
            front.recycle();
        }
    }

    private Layer layer, fading;
    private long fadeStart;
    private final android.graphics.Paint fadePaint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
    private Boolean forcedDay;
    private Weather.Precip forcedPrecip;
    private boolean running, animate = true;
    private long startMs, lastNs, lastDrawMs, netAt = -NET_REFRESH_MS;
    private List<String[]> pagedFrom;
    private ScorePager pager;
    private String node = "", link = "", feeds = "";

    /** city: the live layer behind this view, or null for a still background. */
    public HudView(Context c, DataHub hub, Background background, City city) {
        super(c);
        this.background = background;
        this.city = city;
        this.hub = hub;
        this.zone = ZoneId.of(hub.config().zone);
        this.atmosLabel = hub.config().cityLabel;
        fonts = new Fonts(c);
        clock = new ClockFace(c);
        signs = city == null ? new Signs(fonts, new Random()) : null;
        rain = city == null ? new Rain() : null;
        panels = new Panels(fonts);
        camera = new CameraTile(fonts);
    }

    public void startAnimating() {
        if (running) return;
        running = true;
        animate = Settings.Global.getFloat(getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
        if (city != null) city.setAnimate(animate);
        else if (!animate) signs.hold();
        startMs = SystemClock.uptimeMillis();
        lastDrawMs = startMs;
        Choreographer.getInstance().postFrameCallback(this);
    }

    public void stopAnimating() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    /** true = day, false = night, null = follow sunrise and sunset. */
    public void setForcedDay(Boolean day) {
        forcedDay = day;
        invalidate();
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        if (frameTimeNanos - lastNs >= FRAME_NS - 2_000_000L) {
            lastNs = frameTimeNanos;
            invalidate();
            if (city != null) city.requestRender();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    /** Preview only: show this weather's rain regardless of the real sky. */
    public void setForcedPrecip(Weather.Precip p) {
        forcedPrecip = p;
    }

    @Override
    protected void onDraw(Canvas c) {
        long nowMs = SystemClock.uptimeMillis();
        long elapsed = nowMs - startMs;
        float dt = Math.min(100, nowMs - lastDrawMs);
        lastDrawMs = nowMs;
        ZonedDateTime now = ZonedDateTime.now(zone);
        Weather w = hub.weather();
        Palette p = Palette.choose(background, forcedDay, w, now);
        if (layer == null) {
            layer = build(p);
        } else if (layer.palette != p && fading == null) {
            fading = layer;             // cross-fade from the old look over FADE_MS
            layer = build(p);
            fadeStart = nowMs;
        }
        float fade = fading == null ? 1f : Math.min(1f, (nowMs - fadeStart) / (float) FADE_MS);

        c.save();
        c.scale(getWidth() / 1920f, getHeight() / 1080f);
        Weather.Precip kind = background.falling(forcedPrecip != null ? forcedPrecip : w.precip());
        float level = forcedPrecip == null ? w.rainLevel() : forcedLevel(forcedPrecip);
        if (city != null) {
            city.set(p, kind, level);
        } else {
            picture(c, fade);
            signs.draw(c, animate ? elapsed : 0, p);
            rain.draw(c, kind, level, p, dt, animate);
        }
        chrome(c, fade);
        if (fading != null && fade >= 1f) {
            fading.recycle();
            fading = null;
        }
        clock.draw(c, now.toLocalTime(), elapsed, animate);
        panels.drawTime(c, now);
        panels.drawWeather(c, w);
        List<String[]> rows = hub.scoreRows();
        if (rows != pagedFrom) {
            pagedFrom = rows;
            pager = new ScorePager(rows, !hub.config().teams.isEmpty() && hub.config().teams.get(0).pinned);
        }
        panels.drawScores(c, pager.page(elapsed), !hub.config().teams.isEmpty());
        if (nowMs - netAt >= NET_REFRESH_MS) {
            netAt = nowMs;
            refreshNet();
        }
        panels.drawNet(c, node, link, feeds, sync());
        DataHub.CameraFrame cam = hub.camera();   // one snapshot: name, picture and state agree
        camera.draw(c, cam.jpeg, cam.ok, cam.number, cam.name, elapsed);
        c.restore();
    }

    /** A typical amount for each preview kind. */
    private static float forcedLevel(Weather.Precip p) {
        switch (p) {
            case HEAVY: return 1f;
            case SNOW: return 0.6f;
            case RAIN: return 0.4f;
            case DRIZZLE: return 0.05f;
            default: return 0f;
        }
    }

    private Bitmap still(Palette p) {
        if (background == Background.STREET) return Backdrop.load(getContext(), p);
        Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        Skyline.draw(new Canvas(b), p);
        return b;
    }

    private Layer build(Palette p) {
        Bitmap back = city == null ? still(p) : null;
        Bitmap front = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        Canvas f = new Canvas(front);
        Panels.drawStatic(f, fonts, p, atmosLabel);
        clock.drawFace(f);
        return new Layer(p, back, front);
    }

    /** The old picture stays solid under the new one, so nothing darkens halfway. */
    private void picture(Canvas c, float fade) {
        if (fading != null) c.drawBitmap(fading.back, 0, 0, null);
        fadePaint.setAlpha((int) (fade * 255));
        c.drawBitmap(layer.back, 0, 0, fadePaint);
    }

    private void chrome(Canvas c, float fade) {
        if (fading != null) {
            fadePaint.setAlpha(255 - (int) (fade * 255));
            c.drawBitmap(fading.front, 0, 0, fadePaint);
        }
        fadePaint.setAlpha((int) (fade * 255));
        c.drawBitmap(layer.front, 0, 0, fadePaint);
    }

    private void refreshNet() {
        node = Build.MODEL.toUpperCase(Locale.US).replace(' ', '-');
        feeds = hub.cameraCount() + " CAM · " + hub.leagueCount() + " LEAGUE";
        link = "OFFLINE";
        try {
            ConnectivityManager cm = getContext().getSystemService(ConnectivityManager.class);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                link = "ETHERNET";
            } else if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                @SuppressWarnings("deprecation")
                int rssi = getContext().getApplicationContext().getSystemService(WifiManager.class).getConnectionInfo().getRssi();
                link = "WIFI · " + rssi + " dBm";
            } else if (nc != null) {
                link = "ONLINE";
            }
        } catch (RuntimeException e) {
            link = "UNKNOWN";
        }
    }

    private String sync() {
        long worst = -1;
        for (String feed : new String[]{"weather", "scores"}) {
            long a = hub.ageMs(feed);
            if (a != Long.MAX_VALUE) worst = Math.max(worst, a);
        }
        if (worst < 0) return "PENDING";
        long s = worst / 1000;
        if (s >= 3600) return String.format(Locale.US, "%dH %02dM AGO", s / 3600, (s % 3600) / 60);
        return String.format(Locale.US, "%02d:%02d AGO", s / 60, s % 60);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimating();
        super.onDetachedFromWindow();
    }
}
