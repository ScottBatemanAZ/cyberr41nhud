package io.github.scottbatemanaz.cyberr41nhud;

import java.nio.charset.StandardCharsets;

import android.app.Activity;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.widget.TextView;

/**
 * Loads a configuration sent from a computer with configure.ps1 (extra "cfg": base64 JSON).
 * The manifest guards it with WRITE_SECURE_SETTINGS, which only the ADB shell holds, so no
 * other app on the TV can rewrite the cameras.
 */
public final class ImportActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(28);
        t.setTextColor(0xFF00F0FF);
        t.setBackgroundColor(0xFF000000);
        String cfg = getIntent().getStringExtra("cfg");
        try {
            if (cfg == null) throw new IllegalArgumentException("no cfg extra");
            Config c = Config.parse(new String(Base64.decode(cfg, Base64.DEFAULT), StandardCharsets.UTF_8));
            Prefs.save(this, c);
            t.setText("CONFIG LOADED\n" + c.teams.size() + " teams · " + c.cameras.size() + " cameras");
        } catch (Exception e) {
            t.setTextColor(0xFFFF2BD6);
            t.setText("CONFIG REJECTED\n" + Config.publicMessage(e));
        }
        setContentView(t);
        t.postDelayed(this::finish, 3000);
    }
}
