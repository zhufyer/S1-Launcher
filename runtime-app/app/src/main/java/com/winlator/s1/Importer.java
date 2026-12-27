package com.winlator.s1;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Copies a folder the user picks (Storage Access Framework) into game/schedule_I/Game. */
public final class Importer {
    public interface Progress { void on(long done, long total, String name); }

    private final Context ctx;
    private final ContentResolver cr;
    private long total, done;

    public Importer(Context c) { ctx = c; cr = c.getContentResolver(); }

    private static final class Node { String docId, name, mime; long size; }

    private List<Node> children(Uri tree, String parentId) {
        List<Node> out = new ArrayList<>();
        Uri q = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        try (Cursor c = cr.query(q, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                Node n = new Node();
                n.docId = c.getString(0); n.name = c.getString(1); n.mime = c.getString(2);
                n.size = c.isNull(3) ? 0 : c.getLong(3);
                out.add(n);
            }
        }
        return out;
    }

    private void measure(Uri tree, String id) {
        for (Node n : children(tree, id)) {
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(n.mime)) measure(tree, n.docId);
            else if (!GameVerifier.isBlocked(n.name)) total += n.size;
        }
    }

    /** @return number of files skipped because they are not part of the official build. */
    public int importTree(Uri tree, File dest, Progress p) throws Exception {
        String rootId = DocumentsContract.getTreeDocumentId(tree);
        total = 0; done = 0;
        measure(tree, rootId);
        S1Log.i("Import: " + total / (1024 * 1024) + " MB from " + tree);
        dest.mkdirs();
        int skipped = copyDir(tree, rootId, dest, p);
        S1Log.i("Import finished, skipped=" + skipped);
        return skipped;
    }

    private int copyDir(Uri tree, String id, File dest, Progress p) throws Exception {
        int skipped = 0;
        for (Node n : children(tree, id)) {
            File out = new File(dest, n.name);
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(n.mime)) {
                out.mkdirs();
                skipped += copyDir(tree, n.docId, out, p);
                continue;
            }
            if (GameVerifier.isBlocked(n.name)) {
                S1Log.i("Skipped non-Steam file: " + n.name);
                skipped++;
                continue;
            }
            if (out.isFile() && out.length() == n.size) { done += n.size; p.on(done, total, n.name); continue; }
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, n.docId);
            try (InputStream in = cr.openInputStream(doc); OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[1 << 20];
                int r;
                while ((r = in.read(buf)) > 0) {
                    os.write(buf, 0, r);
                    done += r;
                    p.on(done, total, n.name);
                }
            }
        }
        return skipped;
    }
}
