package com.pixelmind.tvdrop;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.Locale;

public final class ReceivedFiles extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    private File lookup(Uri uri) throws FileNotFoundException {
        if (uri.getPathSegments().size() != 1) throw new FileNotFoundException();
        String name = uri.getLastPathSegment();
        if (name == null || name.startsWith(".") || (name.contains("/") || name.contains("\\"))) throw new FileNotFoundException();
        File dir = new File(getContext().getFilesDir(), "received");
        File candidate = new File(dir, name);
        try {
            if (!dir.getCanonicalFile().equals(candidate.getCanonicalFile().getParentFile()) || !candidate.isFile()) throw new FileNotFoundException();
        } catch (IOException e) { throw new FileNotFoundException(); }
        return candidate;
    }
    static String mime(File file) {
        String name = file.getName();
        int p = name.lastIndexOf('.');
        if (p >= 0) {
            String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(p + 1).toLowerCase(Locale.ROOT));
            if (type != null) return type;
        }
        return "application/octet-stream";
    }
    @Override public String getType(Uri uri) { try { return mime(lookup(uri)); } catch(FileNotFoundException e) { return null; } }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Read only");
        return ParcelFileDescriptor.open(lookup(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String select,String[] args,String order) {
        try {
            File f = lookup(uri);
            String[] cols = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
            MatrixCursor c = new MatrixCursor(cols);
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
                if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
            }
            c.addRow(row); return c;
        } catch (FileNotFoundException e) { return null; }
    }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
}
