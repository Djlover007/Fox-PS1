package de.foxps1.app;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** Kleine Dateien sicher lesen und schreiben: erst daneben schreiben, dann umbenennen. */
final class Store {
    private Store() { }
    static byte[] read(File f) {
        if (!f.isFile()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream((int) Math.max(1024, f.length())); byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toByteArray();
        } catch (IOException e) { return null; }
    }
    static void write(File f, byte[] d) throws IOException {
        File t = new File(f.getPath() + ".neu");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(d); o.getFD().sync(); }
        if (!t.renameTo(f)) { f.delete(); if (!t.renameTo(f)) throw new IOException("Speichern nicht möglich"); }
    }
    static int readInt(File f) { byte[] d = read(f); try { return d == null ? 0 : Integer.parseInt(new String(d).trim()); } catch (NumberFormatException e) { return 0; } }
}
