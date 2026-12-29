package de.foxps1.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.activity.result.ActivityResult;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Spiele-Sammlung: hinzufuegen, auflisten, loeschen, starten. */
@CapacitorPlugin(name = "Games")
public class GamesPlugin extends Plugin {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private volatile boolean cancel;
    private long lastTell;

    private File root() { File b = getContext().getExternalFilesDir(null); File f = new File(b != null ? b : getContext().getFilesDir(), "spiele"); f.mkdirs(); return f; }
    private File system() { File f = new File(getContext().getFilesDir(), "system"); f.mkdirs(); return f; }
    private File dir(PluginCall c) throws IOException {
        String id = c.getString("id", ""); if (id == null || !id.matches("[a-z0-9-]{1,40}")) throw new IOException("Unbekanntes Spiel");
        File f = new File(root(), id); if (!f.isDirectory()) throw new IOException("Spiel nicht gefunden"); return f;
    }
    private static JSONObject json(File f) { byte[] d = Store.read(f); try { return d == null ? new JSONObject() : new JSONObject(new String(d, "UTF-8")); } catch (Exception e) { return new JSONObject(); } }
    private static long size(File f) { if (f.isFile()) return f.length(); long s = 0; File[] l = f.listFiles(); if (l != null) for (File x : l) s += size(x); return s; }
    private static void wipe(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) wipe(x); f.delete(); }

    @PluginMethod public void list(final PluginCall c) {
        io.execute(() -> {
            try {
                demo(); JSArray a = new JSArray(); File[] ds = root().listFiles();
                if (ds != null) for (File d : ds) {
                    File m = new File(d, "game.json"); if (!m.isFile()) continue;
                    JSONObject g = json(m), p = json(new File(d, "save/play.json")); JSObject o = new JSObject();
                    o.put("id", d.getName()); o.put("title", g.optString("title", d.getName())); o.put("type", Importer.ext(g.optString("main"))); o.put("size", size(d));
                    o.put("added", g.optLong("added")); o.put("last", p.optLong("last")); o.put("secs", p.optLong("secs")); o.put("demo", g.optBoolean("demo"));
                    o.put("resume", new File(d, "save/auto.state").isFile()); File pic = new File(d, "save/auto.jpg");
                    if (pic.isFile()) { o.put("pic", pic.getAbsolutePath()); o.put("picT", pic.lastModified()); }
                    a.put(o);
                }
                JSObject r = new JSObject(); r.put("games", a); r.put("free", root().getUsableSpace()); File[] b = system().listFiles(); r.put("bios", b == null || b.length == 0 ? "" : b[0].getName()); c.resolve(r);
            } catch (Exception e) { c.reject(String.valueOf(e.getMessage())); }
        });
    }
    /** Mitgelieferte eigene Spiele: Ordner, Datei, Titel */
    private static final String[][] EIGENE = {{"fox-demo", "FoxDemo.exe", "Fox Demo"}, {"fox-dschungel", "FoxDschungel.exe", "Fox Dschungel"}};
    private File weg(String id) { return new File(getContext().getFilesDir(), id.equals("fox-demo") ? "demo-weg" : id + "-weg"); }
    private void demo() throws Exception {
        for (int i = 0; i < EIGENE.length; i++) {
            String[] g = EIGENE[i]; File d = new File(root(), g[0]), exe = new File(d, g[1]); if (weg(g[0]).exists()) continue;
            byte[] b = new byte[1 << 20]; int n = 0, k;
            try (InputStream in = getContext().getAssets().open("public/" + g[1])) { while (n < b.length && (k = in.read(b, n, b.length - n)) > 0) n += k; }
            byte[] data = java.util.Arrays.copyOf(b, n), old = Store.read(exe); d.mkdirs();
            if (old == null || !java.util.Arrays.equals(old, data)) {
                Store.write(exe, data); // Spielstaende enthalten den alten Programmcode und passen nicht zur neuen Fassung
                File[] l = new File(d, "save").listFiles(); if (l != null) for (File x : l) if (x.getName().endsWith(".state")) x.delete();
            }
            File m = new File(d, "game.json");
            if (!m.isFile()) Store.write(m, new JSONObject().put("title", g[2]).put("main", g[1]).put("demo", true).put("added", i + 1).toString().getBytes("UTF-8"));
        }
    }

    // ------------------------------------------------------------ Hinzufuegen
    private Intent picker(boolean many) { return new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many); }
    @PluginMethod public void add(PluginCall c) { startActivityForResult(c, picker(true), "added"); }
    @PluginMethod public void addBios(PluginCall c) { startActivityForResult(c, picker(false), "biosPicked"); }
    @PluginMethod public void cancelAdd(PluginCall c) { cancel = true; c.resolve(); }
    @PluginMethod public void removeBios(PluginCall c) { wipe(system()); c.resolve(); }

    @ActivityCallback private void added(final PluginCall c, ActivityResult r) {
        if (c == null) return;
        final List<Uri> us = new ArrayList<>(); Intent d = r.getData();
        if (r.getResultCode() == Activity.RESULT_OK && d != null) { ClipData cd = d.getClipData(); if (cd != null) for (int i = 0; i < cd.getItemCount(); i++) us.add(cd.getItemAt(i).getUri()); else if (d.getData() != null) us.add(d.getData()); }
        if (us.isEmpty()) { JSObject o = new JSObject(); o.put("none", true); c.resolve(o); return; }
        cancel = false; io.execute(() -> importAll(c, us));
    }

    private Object[] info(Uri u) {
        String n = null; long s = -1;
        try (Cursor q = getContext().getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) { if (q != null && q.moveToFirst()) { n = q.getString(0); if (!q.isNull(1)) s = q.getLong(1); } } catch (Exception e) { /* Name aus der Adresse */ }
        if (n == null) n = String.valueOf(u.getLastPathSegment()); return new Object[]{clean(n), s};
    }
    private static String clean(String n) { n = Importer.base(n).replaceAll("[\\x00-\\x1f:*?\"<>|]", "_"); return n.startsWith(".") || n.isEmpty() ? "_" + n : n; }

    private void importAll(PluginCall c, List<Uri> us) {
        File tmp = new File(root(), ".neu"); wipe(tmp); tmp.mkdirs(); JSArray notes = new JSArray(), titles = new JSArray();
        try {
            ContentResolver cr = getContext().getContentResolver(); long total = 0; List<Object[]> inf = new ArrayList<>();
            for (Uri u : us) { Object[] i = info(u); inf.add(i); total += Math.max(0, (Long) i[1]); }
            if (total > root().getUsableSpace() - (100L << 20)) throw new IOException("Zu wenig Speicher frei");
            long[] done = {0};
            for (int i = 0; i < us.size(); i++) {
                String name = (String) inf.get(i)[0], e = Importer.ext(name);
                if (e.equals("7z") || e.equals("rar")) { notes.put("„" + name + "“: 7z und RAR gehen nicht. Bitte vorher entpacken oder als ZIP packen."); continue; }
                if (e.equals("ecm")) { notes.put("„" + name + "“: ECM-Dateien müssen vorher am PC umgewandelt werden."); continue; }
                InputStream raw = cr.openInputStream(us.get(i)); if (raw == null) throw new IOException("„" + name + "“ lässt sich nicht öffnen");
                try (InputStream in = new BufferedInputStream(new Counter(raw, done, total, name), 1 << 16)) {
                    if (e.equals("zip")) {
                        ZipInputStream z = new ZipInputStream(in); ZipEntry q;
                        while ((q = z.getNextEntry()) != null) { String n = clean(q.getName()); if (!q.isDirectory() && Importer.KNOWN.contains(Importer.ext(n)) && !n.startsWith("_.")) copy(z, new File(tmp, n)); }
                    } else if (Importer.KNOWN.contains(e)) copy(in, new File(tmp, name));
                    else notes.put("„" + name + "“ ist kein bekanntes PS1-Format.");
                }
            }
            Importer.Result r = Importer.scan(tmp); for (String s : r.notes) notes.put(s);
            for (File b : r.bios) { keepBios(b); notes.put("BIOS „" + b.getName() + "“ wurde übernommen."); }
            for (Importer.Game g : r.games) {
                String id = slug(g.title); File d = new File(root(), id); for (int k = 2; d.exists(); k++) d = new File(root(), id + "-" + k);
                d.mkdirs(); for (File f : g.files) if (f.exists() && !f.renameTo(new File(d, f.getName()))) throw new IOException("Verschieben fehlgeschlagen");
                Store.write(new File(d, "game.json"), new JSONObject().put("title", g.title).put("main", g.main).put("added", System.currentTimeMillis()).toString().getBytes("UTF-8")); titles.put(g.title);
            }
            JSObject o = new JSObject(); o.put("titles", titles); o.put("notes", notes); c.resolve(o);
        } catch (Exception e) { c.reject(cancel ? "Abgebrochen" : String.valueOf(e.getMessage())); }
        finally { wipe(tmp); }
    }
    private static String slug(String t) { String s = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", ""); if (s.length() > 32) s = s.substring(0, 32); return s.isEmpty() ? "spiel" : s; }
    private void copy(InputStream in, File f) throws IOException {
        if (f.exists()) throw new IOException("Zwei Dateien heißen „" + f.getName() + "“. Füge diese Spiele einzeln hinzu.");
        try (FileOutputStream o = new FileOutputStream(f)) { byte[] b = new byte[1 << 16]; int n; long w = 0; while ((n = in.read(b)) > 0) { if (cancel) throw new IOException("Abgebrochen"); o.write(b, 0, n); w += n; if ((w & 0xFFFFFF) < n && f.getUsableSpace() < (50L << 20)) throw new IOException("Zu wenig Speicher frei"); } }
    }
    /** Zaehlt mit, wie viel schon gelesen ist, und meldet den Fortschritt. */
    private class Counter extends java.io.FilterInputStream {
        final long[] done; final long total; final String name;
        Counter(InputStream in, long[] done, long total, String name) { super(in); this.done = done; this.total = total; this.name = name; }
        @Override public int read() throws IOException { int r = super.read(); if (r >= 0) tick(1); return r; }
        @Override public int read(byte[] b, int o, int l) throws IOException { int r = super.read(b, o, l); if (r > 0) tick(r); return r; }
        private void tick(int n) { done[0] += n; long t = System.currentTimeMillis(); if (t - lastTell < 200) return; lastTell = t; JSObject p = new JSObject(); p.put("percent", total > 0 ? Math.min(100, done[0] * 100 / total) : 0); p.put("name", name); notifyListeners("progress", p); }
    }

    // ------------------------------------------------------------ BIOS
    private void keepBios(File f) throws IOException { byte[] d = Store.read(f); if (d == null) throw new IOException("BIOS nicht lesbar"); String n = f.getName().replaceAll("[^A-Za-z0-9._-]", "_"); wipe(system()); Store.write(new File(system(), n.length() > 60 ? "bios.bin" : n), d); }
    @ActivityCallback private void biosPicked(final PluginCall c, ActivityResult r) {
        if (c == null) return; final Uri u = r.getResultCode() == Activity.RESULT_OK && r.getData() != null ? r.getData().getData() : null;
        if (u == null) { JSObject o = new JSObject(); o.put("none", true); c.resolve(o); return; }
        io.execute(() -> {
            File t = new File(getContext().getCacheDir(), (String) info(u)[0]);
            try { try (InputStream in = getContext().getContentResolver().openInputStream(u)) { if (in == null) throw new IOException("Datei nicht lesbar"); cancel = false; byte[] b = new byte[524289]; int n = 0, k; while (n < b.length && (k = in.read(b, n, b.length - n)) > 0) n += k; Store.write(t, java.util.Arrays.copyOf(b, n)); }
                if (!Importer.isBios(t)) throw new IOException("Das ist keine PS1-BIOS-Datei (sie muss genau 512 KB groß sein)"); keepBios(t); JSObject o = new JSObject(); o.put("name", t.getName()); c.resolve(o);
            } catch (Exception e) { c.reject(String.valueOf(e.getMessage())); } finally { t.delete(); }
        });
    }

    // ------------------------------------------------------------ Verwalten und Starten
    @PluginMethod public void rename(PluginCall c) { try { File m = new File(dir(c), "game.json"); String t = String.valueOf(c.getString("title", "")).trim(); if (t.isEmpty()) throw new IOException("Name fehlt"); Store.write(m, json(m).put("title", t).toString().getBytes("UTF-8")); c.resolve(); } catch (Exception e) { c.reject(String.valueOf(e.getMessage())); } }
    @PluginMethod public void remove(PluginCall c) { try { File d = dir(c); for (String[] g : EIGENE) if (g[0].equals(d.getName())) weg(g[0]).createNewFile(); wipe(d); c.resolve(); } catch (Exception e) { c.reject(String.valueOf(e.getMessage())); } }
    @PluginMethod public void restoreDemo(PluginCall c) { for (String[] g : EIGENE) weg(g[0]).delete(); c.resolve(); }
    @PluginMethod public void play(PluginCall c) {
        try {
            File d = dir(c); JSONObject g = json(new File(d, "game.json")); File f = new File(d, g.optString("main")); if (!f.isFile()) throw new IOException("Spieldatei fehlt");
            JSObject o = c.getObject("opt", new JSObject()); File[] b = system().listFiles(); o.put("ownBios", b != null && b.length > 0 && o.optBoolean("useBios", true));
            getActivity().startActivity(new Intent(getContext(), GameActivity.class).putExtra("dir", d.getAbsolutePath()).putExtra("file", f.getAbsolutePath()).putExtra("title", g.optString("title")).putExtra("opt", o.toString()).putExtra("resume", Boolean.TRUE.equals(c.getBoolean("resume", false)))); c.resolve();
        } catch (Exception e) { c.reject(String.valueOf(e.getMessage())); }
    }
}
