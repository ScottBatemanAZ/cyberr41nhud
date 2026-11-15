package io.github.scottbatemanaz.cyberr41nhud;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;

/** The one way this app reaches the network. */
public final class Net {
    private Net() {}

    public interface Http {
        byte[] get(String url) throws IOException;
    }

    private static final int TIMEOUT_MS = 8_000;
    private static final int MAX_BYTES = 4 * 1024 * 1024;

    public static final Http DEFAULT = url -> {
        URL u = new URL(url);
        requireSafeScheme(u);
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setConnectTimeout(TIMEOUT_MS);
        c.setReadTimeout(TIMEOUT_MS);
        c.setRequestProperty("User-Agent", "CyberR41nHUD/1.0");
        try {
            int code = c.getResponseCode();
            if (code / 100 != 2) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BYTES) throw new IOException("response too large");
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    };

    /**
     * Cleartext is allowed in the manifest only so LAN cameras work; this refuses plain http to any
     * address that is not on the local network, so credentials in a camera URL never cross the internet.
     */
    public static void requireSafeScheme(URL u) throws IOException {
        if ("https".equalsIgnoreCase(u.getProtocol())) return;
        if (!"http".equalsIgnoreCase(u.getProtocol())) throw new IOException("unsupported scheme " + u.getProtocol());
        InetAddress a = InetAddress.getByName(u.getHost());
        if (!(a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isLoopbackAddress())) {
            throw new IOException("refusing cleartext http to a public address: " + u.getHost());
        }
    }
}
