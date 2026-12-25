package io.github.scottbatemanaz.cyberr41nhud;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.scottbatemanaz.cyberr41nhud.draw.Fonts;

/**
 * The app's own screen and its card on cleanyourtv's Home: what is configured, Preview, and the
 * shortcut to the TV's screensaver menu. Editing happens from a computer with configure.ps1, since
 * typing camera URLs and passwords with a remote is no fun.
 */
public final class SettingsActivity extends Activity {
    private static final int CYAN = 0xFF00F0FF, AMBER = 0xFFFFB000, TEXT = 0xFFDFF9FF, DIM = 0xFF8A93A3;

    private Fonts fonts;

    @Override
    protected void onResume() {
        super.onResume();
        fonts = new Fonts(this);
        Config c = Prefs.config(this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(48);
        col.setPadding(pad, dp(36), pad, dp(36));
        col.setBackgroundColor(0xFF05060A);

        col.addView(text("CYBERR41NHUD", 30, CYAN, fonts.display, 0.2f));
        col.addView(text("Neon info wall screensaver", 18, DIM, fonts.ui, 0.05f));

        View preview = button("Preview", () -> startActivity(new Intent(this, PreviewActivity.class)));
        col.addView(preview);
        TextView[] background = new TextView[1];
        background[0] = button(backgroundLabel(), () -> {   // each press of OK moves to the next one
            Prefs.save(this, Prefs.background(this).next());
            background[0].setText(backgroundLabel());
        });
        col.addView(background[0]);
        col.addView(button("Choose screensaver…", () -> {
            try {
                startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        }));

        col.addView(section("CITY"));
        col.addView(text(c.cityLabel.isEmpty() ? "not set" : c.cityLabel, 20, TEXT, fonts.ui, 0.1f));
        col.addView(section("TEAMS"));
        StringBuilder t = new StringBuilder();
        for (Config.Team team : c.teams) {
            t.append(team.league).append("  ").append(team.name).append(team.pinned ? "  (pinned)" : "").append('\n');
        }
        col.addView(text(t.length() == 0 ? "none" : t.toString().trim(), 18, TEXT, fonts.mono, 0.05f));
        col.addView(section("CAMERAS"));
        StringBuilder cams = new StringBuilder();
        for (Config.Camera cam : c.cameras) cams.append(cam.name).append('\n');
        col.addView(text(cams.length() == 0 ? "none" : cams.toString().trim(), 18, TEXT, fonts.mono, 0.05f));
        col.addView(text("Change the city, teams and cameras from a computer with configure.ps1 (see the add-on's README).", 16, DIM, fonts.ui, 0f));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF05060A);
        scroll.addView(col);
        setContentView(scroll);
        preview.requestFocus();
    }

    private String backgroundLabel() {
        return "Background: " + Prefs.background(this).label;
    }

    private TextView section(String s) {
        TextView v = text(s, 16, AMBER, fonts.display, 0.35f);
        v.setPadding(0, dp(22), 0, dp(4));
        return v;
    }

    private TextView text(String s, int sp, int colour, android.graphics.Typeface tf, float spacing) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(colour);
        v.setTypeface(tf);
        v.setLetterSpacing(spacing);
        v.setPadding(0, dp(4), 0, dp(4));
        return v;
    }

    private TextView button(String label, Runnable action) {
        TextView b = text(label, 22, TEXT, fonts.ui, 0.1f);
        b.setFocusable(true);
        b.setClickable(true);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        b.setOnClickListener(v -> action.run());
        b.setOnFocusChangeListener((v, has) -> {
            b.setBackgroundColor(has ? 0x3300F0FF : 0);
            b.setTextColor(has ? CYAN : TEXT);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
