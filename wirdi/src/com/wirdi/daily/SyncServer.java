package com.wirdi.daily;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * خادم مزامنة محلي بسيط داخل الهاتف.
 * الهاتف هو المصدر الوحيد للحقيقة، والكمبيوتر يقرأ الحالة ويرسل أوامر التعليم.
 * البروتوكول: JSON لكل سطر عبر TCP، مع اكتشاف UDP على نفس الشبكة.
 */
public final class SyncServer {

    private static final String TAG = "WirdiSync";
    public static final int TCP_PORT = 47821;
    public static final int UDP_PORT = 47820;
    public static final String ACTION_STATE_CHANGED = "com.wirdi.daily.SYNC_STATE_CHANGED";
    private static final String DISCOVER = "WIRDI_DISCOVER";

    private static volatile boolean running = false;
    private static Context app;
    private static ServerSocket tcp;
    private static DatagramSocket udp;
    private static Thread acceptThread;
    private static Thread udpThread;
    private static long seq = 1L;

    private static final List<Client> clients =
            Collections.synchronizedList(new ArrayList<Client>());

    private SyncServer() {}

    public static synchronized void start(Context c) {
        app = c.getApplicationContext();
        if (running) return;
        try {
            tcp = new ServerSocket();
            tcp.setReuseAddress(true);
            tcp.bind(new InetSocketAddress(TCP_PORT));
        } catch (Exception e) {
            tcp = null;
            return;
        }
        running = true;
        Log.i(TAG, "server start tcp=" + TCP_PORT);
        seq = Math.max(1L, seq);
        acceptThread = new Thread(SyncServer::acceptLoop, "wirdi-sync-accept");
        acceptThread.start();
        try {
            udp = new DatagramSocket(null);
            udp.setReuseAddress(true);
            udp.bind(new InetSocketAddress(UDP_PORT));
            udpThread = new Thread(SyncServer::udpLoop, "wirdi-sync-udp");
            udpThread.start();
        } catch (Exception ignored) {
            udp = null;
        }
    }

    public static synchronized void stop() {
        Log.i(TAG, "server stop");
        running = false;
        closeQuietly(tcp);
        tcp = null;
        if (udp != null) {
            try { udp.close(); } catch (Exception ignored) {}
            udp = null;
        }
        synchronized (clients) {
            for (Client c : new ArrayList<>(clients)) c.close();
            clients.clear();
        }
        acceptThread = null;
        udpThread = null;
        notifyState();
    }

    /** إبلاغ الواجهة وشريط الإشعارات بتغيّر حالة الاتصال. */
    private static void notifyState() {
        try {
            if (app != null) {
                app.sendBroadcast(new Intent(ACTION_STATE_CHANGED)
                        .setPackage(app.getPackageName()));
            }
        } catch (Exception ignored) {}
    }

    public static boolean isRunning() { return running; }

    public static int connectedCount() {
        synchronized (clients) { return clients.size(); }
    }

    // ---------------------------------------------------------------- الشبكة

    private static void acceptLoop() {
        while (running) {
            try {
                Socket s = tcp.accept();
                Thread t = new Thread(() -> handle(s), "wirdi-sync-client");
                t.setDaemon(true);
                t.start();
            } catch (Exception e) {
                if (running) {
                    try { Thread.sleep(250); } catch (Exception ignored) {}
                }
            }
        }
    }

    private static void udpLoop() {
        byte[] buf = new byte[512];
        while (running && udp != null) {
            try {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                udp.receive(p);
                String msg = new String(p.getData(), p.getOffset(), p.getLength(),
                        StandardCharsets.UTF_8).trim();
                boolean discover = DISCOVER.equals(msg);
                if (!discover) {
                    try {
                        JSONObject o = new JSONObject(msg);
                        discover = "discover".equals(o.optString("type"));
                    } catch (Exception ignored) {}
                }
                if (!discover) continue;
                JSONObject reply = new JSONObject();
                reply.put("type", "discover");
                reply.put("phoneId", Store.phoneId(app));
                reply.put("port", TCP_PORT);
                reply.put("name", "وردي");
                reply.put("paired", Store.desktopName(app).length() > 0);
                byte[] out = reply.toString().getBytes(StandardCharsets.UTF_8);
                udp.send(new DatagramPacket(out, out.length, p.getAddress(), p.getPort()));
            } catch (Exception e) {
                if (!running) break;
            }
        }
    }

    /** عنوان الهاتف المحلي على Wi-Fi (أو أول عنوان خاص متاح). */
    public static String localIpAddress() {
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            String fallback = "";
            while (ifs != null && ifs.hasMoreElements()) {
                NetworkInterface ni = ifs.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (!a.isSiteLocalAddress()) continue;
                    String ip = a.getHostAddress();
                    if (ip == null || ip.contains(":")) continue;
                    if (ni.getName().startsWith("wlan") || ni.getName().startsWith("ap")) return ip;
                    if (fallback.isEmpty()) fallback = ip;
                }
            }
            return fallback;
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- العميل

    private static void handle(Socket s) {
        Client client = null;
        try {
            s.setSoTimeout(10000);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(
                    new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));

            String first = in.readLine();
            if (first == null) { s.close(); return; }
            JSONObject hello = new JSONObject(first);
            if (!"hello".equals(hello.optString("type"))) {
                writeLine(out, error("bad_hello"));
                s.close();
                return;
            }
            String given = hello.optString("token", "");
            String expected = Store.syncToken(app);
            if (!constantTimeEquals(given, expected)) {
                writeLine(out, error("unauthorized"));
                s.close();
                return;
            }
            // الكمبيوتر يرسل نبضة كل ٦ ثوانٍ؛ إن توقّف عنها فهذا يعني أنه
            // انقطع أو أُغلق، فنتوقف عن اعتباره متصلًا.
            s.setSoTimeout(25000);
            client = new Client(s, out);
            clients.add(client);
            notifyState();
            client.send(snapshot().toString());

            String line;
            while (running && (line = in.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                try {
                    JSONObject cmd = new JSONObject(line);
                    handleCommand(client, cmd);
                } catch (Exception e) {
                    client.send(error("bad_command").toString());
                }
            }
        } catch (java.net.SocketTimeoutException e) {
            Log.i(TAG, "client idle timeout");
        } catch (Exception e) {
            Log.w(TAG, "client handle: " + e);
        } finally {
            if (client != null) {
                clients.remove(client);
                client.close();
                notifyState();
            } else {
                try { s.close(); } catch (Exception ignored) {}
            }
        }
    }

    private static void handleCommand(Client client, JSONObject cmd) {
        String type = cmd.optString("type");
        if ("ping".equals(type)) {
            JSONObject pong = new JSONObject();
            try {
                pong.put("type", "pong");
                pong.put("time", System.currentTimeMillis());
            } catch (Exception ignored) {}
            client.send(pong.toString());
            return;
        }
        if ("getState".equals(type)) {
            client.send(snapshot().toString());
            return;
        }
        if ("setDone".equals(type)) {
            String cmdId = cmd.optString("cmdId", "");
            String date = cmd.optString("date", Store.today());
            String id = cmd.optString("wirdId", "");
            boolean done = cmd.optBoolean("done", true);
            boolean ok = false;
            try {
                LocalDate.parse(date);
                for (Store.Wird w : Store.wirds(app)) {
                    if (w.id.equals(id)) { ok = true; break; }
                }
                if (ok) {
                    Store.setDone(app, date, id, done);
                    Notifier.refreshOngoing(app);
                    if (Store.isOngoing(app)) WirdService.start(app);
                    if (Store.allDoneToday(app)) Notifier.markAllDone(app);
                    else Notifier.scheduleAll(app);
                    seq++;
                    app.sendBroadcast(new Intent(ACTION_STATE_CHANGED)
                            .setPackage(app.getPackageName()));
                    broadcast();
                }
            } catch (Exception ignored) {
                ok = false;
            }
            JSONObject ack = new JSONObject();
            try {
                ack.put("type", "ack");
                ack.put("cmdId", cmdId);
                ack.put("ok", ok);
                ack.put("seq", seq);
            } catch (Exception ignored) {}
            client.send(ack.toString());
            return;
        }
        client.send(error("unknown_command").toString());
    }

    private static JSONObject snapshot() {
        JSONObject root;
        try {
            root = new JSONObject(Store.exportJson(app));
        } catch (Exception e) {
            root = new JSONObject();
        }
        try {
            int total = Store.total(app);
            int done = Store.doneToday(app);
            root.put("type", "snapshot");
            root.put("seq", seq);
            root.put("serverTime", System.currentTimeMillis());
            root.put("today", Store.today());
            root.put("phoneId", Store.phoneId(app));
            root.put("phoneName", "وردي");
            root.put("desktopName", Store.desktopName(app));
            root.put("total", total);
            root.put("done", done);
            root.put("remaining", Math.max(0, total - done));
            root.put("percent", total == 0 ? 0 : Math.round(done * 100f / total));
            root.put("streak", Store.streak(app));
            root.put("flame", Store.flame(app));
            Store.Quote quote = Store.quoteOfDay();
            if (quote != null) {
                root.put("quote", quote.text);
                root.put("quoteRef", quote.ref);
            }
            root.put("hijri", Store.hijri(LocalDate.now(), Store.hijriOffset(app)));
            root.put("gregorian", Store.gregorian(LocalDate.now()));
        } catch (Exception ignored) {}
        return root;
    }

    /**
     * إرسال الحالة الجديدة لكل الكمبيوترات المتصلة.
     * يُنفَّذ في خيط منفصل لأن بعض التغييرات تأتي من خيط الواجهة،
     * والكتابة على الشبكة في الخيط الرئيسي تُغلق الاتصال.
     */
    public static void broadcast() {
        if (!running) return;
        final String json = snapshot().toString();
        Thread t = new Thread(() -> {
            synchronized (clients) {
                for (Client c : new ArrayList<>(clients)) c.send(json);
            }
        }, "wirdi-sync-broadcast");
        t.setDaemon(true);
        t.start();
    }

    // ---------------------------------------------------------------- أدوات

    private static JSONObject error(String msg) {
        JSONObject o = new JSONObject();
        try { o.put("type", "error"); o.put("message", msg); } catch (Exception ignored) {}
        return o;
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeLine(BufferedWriter out, JSONObject o) {
        try {
            out.write(o.toString());
            out.write("\n");
            out.flush();
        } catch (Exception ignored) {}
    }

    private static void closeQuietly(ServerSocket s) {
        try { if (s != null) s.close(); } catch (Exception ignored) {}
    }

    private static final class Client {
        final Socket socket;
        final BufferedWriter out;
        boolean alive = true;

        Client(Socket socket, BufferedWriter out) {
            this.socket = socket;
            this.out = out;
        }

        synchronized void send(String line) {
            if (!alive) return;
            try {
                out.write(line);
                out.write("\n");
                out.flush();
            } catch (Exception e) {
                Log.w(TAG, "send: " + e);
                alive = false;
                close();
            }
        }

        void close() {
            alive = false;
            try { socket.close(); } catch (Exception ignored) {}
        }
    }
}
