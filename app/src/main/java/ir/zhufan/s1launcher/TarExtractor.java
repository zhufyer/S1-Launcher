package ir.zhufan.s1launcher;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.GZIPInputStream;

/** Minimal ustar/GNU tar reader (.tar or .tar.gz) that keeps exec bits and symlinks. */
public final class TarExtractor {
    private TarExtractor() {}

    public interface Progress { void on(long bytes, String name); }

    public static void extract(File archive, File dest, Progress p) throws IOException {
        InputStream raw = new BufferedInputStream(new FileInputStream(archive), 1 << 16);
        InputStream in = archive.getName().endsWith(".gz") ? new GZIPInputStream(raw, 1 << 16) : raw;
        try {
            byte[] hdr = new byte[512];
            String longName = null;
            long read = 0;
            while (true) {
                readFully(in, hdr);
                read += 512;
                if (isZero(hdr)) break;
                String name = longName != null ? longName : str(hdr, 0, 100);
                longName = null;
                String prefix = str(hdr, 345, 155);
                if (!prefix.isEmpty() && name.length() < 100) name = prefix + "/" + name;
                int mode = (int) oct(hdr, 100, 8);
                long size = oct(hdr, 124, 12);
                char type = (char) hdr[156];
                String link = str(hdr, 157, 100);

                if (type == 'L') { // GNU long name
                    byte[] b = new byte[(int) size];
                    readFully(in, b); skipPad(in, size);
                    longName = new String(b, "UTF-8").replace("\0", "");
                    continue;
                }
                File out = safe(dest, name);
                if (type == '5') {
                    out.mkdirs();
                } else if (type == '2') {
                    out.getParentFile().mkdirs();
                    out.delete();
                    try { android.system.Os.symlink(link, out.getAbsolutePath()); }
                    catch (Exception e) { throw new IOException("symlink " + name, e); }
                } else if (type == '0' || type == 0 || type == '7') {
                    out.getParentFile().mkdirs();
                    try (OutputStream os = new FileOutputStream(out)) {
                        byte[] buf = new byte[1 << 16];
                        long left = size;
                        while (left > 0) {
                            int r = in.read(buf, 0, (int) Math.min(buf.length, left));
                            if (r < 0) throw new IOException("truncated");
                            os.write(buf, 0, r); left -= r;
                        }
                    }
                    skipPad(in, size);
                    if ((mode & 0111) != 0) out.setExecutable(true, false);
                    read += size;
                    if (p != null) p.on(read, name);
                } else {
                    skip(in, size); skipPad(in, size);
                }
            }
        } finally { in.close(); }
    }

    private static File safe(File dest, String name) throws IOException {
        File f = new File(dest, name);
        if (!f.getCanonicalPath().startsWith(dest.getCanonicalPath())) throw new IOException("bad path " + name);
        return f;
    }
    private static boolean isZero(byte[] b) { for (byte x : b) if (x != 0) return false; return true; }
    private static String str(byte[] b, int off, int len) {
        int end = off; while (end < off + len && b[end] != 0) end++;
        return new String(b, off, end - off).trim();
    }
    private static long oct(byte[] b, int off, int len) {
        String s = str(b, off, len).trim();
        return s.isEmpty() ? 0 : Long.parseLong(s, 8);
    }
    private static void readFully(InputStream in, byte[] b) throws IOException {
        int o = 0; while (o < b.length) { int r = in.read(b, o, b.length - o); if (r < 0) throw new IOException("eof"); o += r; }
    }
    private static void skip(InputStream in, long n) throws IOException {
        while (n > 0) { long s = in.skip(n); if (s <= 0) { if (in.read() < 0) throw new IOException("eof"); s = 1; } n -= s; }
    }
    private static void skipPad(InputStream in, long size) throws IOException {
        long pad = (512 - (size % 512)) % 512; skip(in, pad);
    }
}
