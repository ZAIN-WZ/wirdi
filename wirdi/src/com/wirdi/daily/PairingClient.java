package com.wirdi.daily;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** اقتران الهاتف بتطبيق الكمبيوتر على نفس شبكة Wi-Fi. */
public final class PairingClient {

    public static final int PAIR_PORT = 47822;
    public static final int DISCOVER_PORT = 47823;
    private static final String DISCOVER = "WIRDI_PAIR_DISCOVER";

    private PairingClient() {}

    public static final class Peer {
        public final String name;
        public final String host;
        public final int port;

        Peer(String name, String host, int port) {
            this.name = name;
            this.host = host;
            this.port = port;
        }
    }

    public interface DiscoverCallback {
        void done(List<Peer> peers, String error);
    }

    public interface PairCallback {
        void done(boolean ok, String message, String desktopName);
    }

    /** يبحث عن تطبيق الكمبيوتر على الشبكة عبر بث UDP. */
    public static void discover(final Context context, final DiscoverCallback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            List<Peer> found = new ArrayList<>();
            String error = null;
            DatagramSocket socket = null;
            try {
                socket = new DatagramSocket();
                socket.setBroadcast(true);
                socket.setSoTimeout(350);
                byte[] msg = DISCOVER.getBytes(StandardCharsets.UTF_8);
                DatagramPacket out = new DatagramPacket(msg, msg.length,
                        InetAddress.getByName("255.255.255.255"), DISCOVER_PORT);
                for (int i = 0; i < 3; i++) {
                    try { socket.send(out); } catch (Exception ignored) {}
                }
                long end = System.currentTimeMillis() + 2200;
                LinkedHashSet<String> seen = new LinkedHashSet<>();
                byte[] buf = new byte[1024];
                while (System.currentTimeMillis() < end) {
                    try {
                        DatagramPacket in = new DatagramPacket(buf, buf.length);
                        socket.receive(in);
                        String line = new String(in.getData(), in.getOffset(),
                                in.getLength(), StandardCharsets.UTF_8).trim();
                        JSONObject o = new JSONObject(line);
                        if (!"wirdi-desktop".equals(o.optString("type"))) continue;
                        String host = in.getAddress().getHostAddress();
                        int port = o.optInt("port", PAIR_PORT);
                        String name = o.optString("name", "الكمبيوتر");
                        String key = host + ":" + port;
                        if (seen.add(key)) found.add(new Peer(name, host, port));
                    } catch (Exception ignored) {}
                }
            } catch (Exception e) {
                error = "تعذّر البحث على الشبكة";
            } finally {
                try { if (socket != null) socket.close(); } catch (Exception ignored) {}
            }
            final List<Peer> result = found;
            final String err = error;
            main.post(() -> cb.done(result, err));
        }, "wirdi-pair-discover").start();
    }

    /** يرسل طلب الربط إلى الكمبيوتر، ويحفظ اسمه عند النجاح. */
    public static void pair(final Context context, final String host, final int port,
                            final String code, final PairCallback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            boolean ok = false;
            String message;
            String desktopName = "";
            Socket socket = null;
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), 6000);
                socket.setSoTimeout(9000);
                BufferedWriter out = new BufferedWriter(new OutputStreamWriter(
                        socket.getOutputStream(), StandardCharsets.UTF_8));
                JSONObject req = new JSONObject();
                req.put("type", "pair");
                req.put("code", code);
                req.put("app", "wirdi");
                req.put("phoneId", Store.phoneId(context));
                req.put("phoneName", "وردي");
                req.put("port", SyncServer.TCP_PORT);
                req.put("syncToken", Store.syncToken(context));
                out.write(req.toString());
                out.write("\n");
                out.flush();

                BufferedReader in = new BufferedReader(new InputStreamReader(
                        socket.getInputStream(), StandardCharsets.UTF_8));
                String line = in.readLine();
                if (line == null) {
                    message = "لم يردّ الكمبيوتر";
                } else {
                    JSONObject res = new JSONObject(line);
                    ok = res.optBoolean("ok", false);
                    desktopName = res.optString("desktopName", "");
                    message = ok ? "تم الربط ✓" : res.optString("message", "الرمز غير صحيح");
                }
            } catch (Exception e) {
                message = "تعذّر الوصول للكمبيوتر — تأكد أنه مفتوح على نفس الشبكة";
            } finally {
                try { if (socket != null) socket.close(); } catch (Exception ignored) {}
            }
            final boolean success = ok;
            final String msg = message;
            final String name = desktopName.isEmpty() ? "الكمبيوتر" : desktopName;
            main.post(() -> cb.done(success, msg, name));
        }, "wirdi-pair").start();
    }
}
