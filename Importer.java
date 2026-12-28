package de.foxps1.app;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Erkennt aus einem Haufen Dateien die Spiele: CUE+BIN, mehrere Discs, einzelne Abbilder. Ohne Android-Klassen, damit es testbar ist. */
final class Importer {
    static final class Game { String title; String main; final List<File> files = new ArrayList<>(); }
    static final class Result { final List<Game> games = new ArrayList<>(); final List<String> notes = new ArrayList<>(); final List<File> bios = new ArrayList<>(); }

    static final Set<String> KNOWN = new HashSet<>(Arrays.asList("cue", "bin", "img", "iso", "mdf", "mds", "chd", "pbp", "exe", "m3u", "ccd", "sub", "sbi", "toc", "cbn"));
    private static final Pattern DISC = Pattern.compile("(?i)[\\s_\\-]*[\\(\\[]?\\b(?:disc|disk|cd)[\\s_]*([1-9])(?:\\s*(?:of|von)\\s*\\d)?\\b[\\)\\]]?");
    private static final Pattern TRACK = Pattern.compile("(?i)^(.*?)\\s*[\\(\\[]?track\\s*0*(\\d+)[\\)\\]]?\\s*$");
    private static final Pattern REF = Pattern.compile("(?i)^(\\s*(?:FILE|DATAFILE|AUDIOFILE)\\s+)(?:\"([^\"]+)\"|(\\S+))(.*)$");

    private Importer() { }
    static String ext(String n) { int i = n.lastIndexOf('.'); return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT); }
    static String stem(String n) { int i = n.lastIndexOf('.'); return i < 0 ? n : n.substring(0, i); }
    static String base(String n) { return n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1); }
    static String pretty(String s) {
        String t = DISC.matcher(s).replaceAll("").replaceAll("[\\(\\[][^\\)\\]]*[\\)\\]]", "").replace('_', ' ').replaceAll("\\s+", " ").trim();
        return t.isEmpty() ? s : t;
    }

    static boolean isBios(File f) {
        if (f.length() != 524288) return false;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] h = new byte[0x140]; r.readFully(h);
            return (h[1] == 0 && h[2] == 8 && h[3] == 0x3c && h[4] == 0x3f) || new String(h, 0x12c, 13, "ISO-8859-1").equals("PS compatible");
        } catch (IOException e) { return false; }
    }
    private static boolean isPsExe(File f) {
        try (FileInputStream in = new FileInputStream(f)) { byte[] h = new byte[8]; return in.read(h) == 8 && new String(h, "ISO-8859-1").equals("PS-X EXE"); } catch (IOException e) { return false; }
    }

    static Result scan(File dir) throws IOException {
        Result out = new Result(); Map<String, File> all = new LinkedHashMap<>(); Set<File> used = new HashSet<>(); List<Game> units = new ArrayList<>();
        File[] fs = dir.listFiles(); if (fs == null) return out; Arrays.sort(fs);
        for (File f : fs) if (f.isFile()) all.put(f.getName().toLowerCase(Locale.ROOT), f);

        for (File f : fs) if (ext(f.getName()).equals("bin") && isBios(f)) { out.bios.add(f); used.add(f); }
        // 1. Beschreibungsdateien, die auf Abbilder zeigen
        for (File f : fs) {
            String e = ext(f.getName()); if (!e.equals("cue") && !e.equals("toc")) continue;
            used.add(f); Game g = new Game(); g.title = stem(f.getName()); g.main = f.getName(); g.files.add(f);
            byte[] raw = Store.read(f); if (raw == null) continue;
            String txt = new String(raw, "UTF-8"); if (txt.indexOf('\uFFFD') >= 0) txt = new String(raw, "windows-1252");
            if (txt.startsWith("\uFEFF")) txt = txt.substring(1);
            StringBuilder nw = new StringBuilder(); List<String> missing = new ArrayList<>(); int refs = 0;
            String[] lines = txt.split("\\r?\\n"); int total = 0; for (String l : lines) if (REF.matcher(l).matches()) total++;
            for (String l : lines) {
                Matcher m = REF.matcher(l);
                if (m.matches()) {
                    refs++; String want = base(m.group(2) != null ? m.group(2) : m.group(3)); File hit = all.get(want.toLowerCase(Locale.ROOT));
                    if (hit == null && total == 1) for (String x : new String[]{"bin", "img", "iso"}) if (hit == null) hit = all.get((stem(f.getName()) + "." + x).toLowerCase(Locale.ROOT));
                    if (hit == null) missing.add(want); else { if (!g.files.contains(hit)) g.files.add(hit); used.add(hit); l = m.group(1) + "\"" + hit.getName() + "\"" + m.group(4); }
                }
                nw.append(l).append("\r\n");
            }
            if (!missing.isEmpty() || refs == 0) { out.notes.add("Zu „" + f.getName() + "“ fehlt " + (missing.isEmpty() ? "die BIN-Datei" : "„" + missing.get(0) + "“" + (missing.size() > 1 ? " und " + (missing.size() - 1) + " weitere" : "")) + ". Wähle CUE und BIN zusammen aus."); continue; }
            Store.write(f, nw.toString().getBytes("UTF-8")); side(all, used, g, stem(f.getName())); units.add(g);
        }
        // 2. Einzelne Tracks ohne CUE: CUE selbst schreiben
        Map<String, java.util.TreeMap<Integer, File>> tr = new LinkedHashMap<>();
        for (File f : fs) if (!used.contains(f) && ext(f.getName()).equals("bin")) { Matcher m = TRACK.matcher(stem(f.getName())); if (m.matches()) tr.computeIfAbsent(m.group(1), k -> new java.util.TreeMap<>()).put(Integer.parseInt(m.group(2)), f); }
        for (Map.Entry<String, java.util.TreeMap<Integer, File>> en : tr.entrySet()) {
            if (en.getValue().firstKey() != 1) continue;
            StringBuilder c = new StringBuilder(); Game g = new Game(); g.title = en.getKey().trim(); int n = 0;
            for (File f : en.getValue().values()) { n++; c.append("FILE \"").append(f.getName()).append("\" BINARY\r\n  TRACK ").append(String.format(Locale.ROOT, "%02d", n)).append(n == 1 ? " MODE2/2352\r\n    INDEX 01 00:00:00\r\n" : " AUDIO\r\n    INDEX 00 00:00:00\r\n    INDEX 01 00:02:00\r\n"); g.files.add(f); used.add(f); }
            File cue = new File(dir, (g.title.isEmpty() ? "spiel" : g.title) + ".cue"); Store.write(cue, c.toString().getBytes("UTF-8")); g.main = cue.getName(); g.files.add(cue); side(all, used, g, g.title); units.add(g);
        }
        // 3. Alles, was allein laeuft
        for (File f : fs) {
            String e = ext(f.getName()); if (used.contains(f) || !Arrays.asList("chd", "pbp", "iso", "img", "bin", "mdf", "cbn", "exe").contains(e)) continue;
            used.add(f);
            if (e.equals("exe") && !isPsExe(f)) { out.notes.add("„" + f.getName() + "“ ist ein Windows-Programm, kein PS1-Spiel."); continue; }
            Game g = new Game(); g.title = stem(f.getName()); g.main = f.getName(); g.files.add(f); side(all, used, g, g.title); units.add(g);
        }
        // 4. Mehrere Discs zu einem Spiel zusammenfassen
        Map<String, java.util.TreeMap<Integer, Game>> multi = new LinkedHashMap<>(); List<Game> single = new ArrayList<>();
        for (Game g : units) {
            Matcher m = DISC.matcher(g.title);
            if (m.find()) { int d = Integer.parseInt(m.group(1)); java.util.TreeMap<Integer, Game> t = multi.computeIfAbsent(m.replaceAll("").trim().toLowerCase(Locale.ROOT), k -> new java.util.TreeMap<>()); if (t.containsKey(d)) single.add(g); else t.put(d, g); }
            else single.add(g);
        }
        for (java.util.TreeMap<Integer, Game> t : multi.values()) {
            if (t.size() == 1) { single.add(t.firstEntry().getValue()); continue; }
            Game g = new Game(); g.title = pretty(t.firstEntry().getValue().title); StringBuilder s = new StringBuilder();
            for (Game x : t.values()) { g.files.addAll(x.files); s.append(x.main).append("\n"); }
            File m3u = new File(dir, "spiel-" + out.games.size() + ".m3u"); Store.write(m3u, s.toString().getBytes("UTF-8")); g.main = m3u.getName(); g.files.add(m3u); out.games.add(g);
        }
        for (Game g : single) { g.title = pretty(g.title); out.games.add(g); }
        Collections.sort(out.games, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return out;
    }
    private static void side(Map<String, File> all, Set<File> used, Game g, String stem) {
        for (String x : new String[]{"sbi", "sub", "ccd", "mds"}) { File f = all.get((stem + "." + x).toLowerCase(Locale.ROOT)); if (f != null && !g.files.contains(f)) { g.files.add(f); used.add(f); } }
    }
}
