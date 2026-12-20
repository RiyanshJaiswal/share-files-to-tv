package com.pixelmind.tvdrop;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;

final class DownloadsStorage implements Receiver.Storage {
    static final Uri COLLECTION = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    static final String PATH = Environment.DIRECTORY_DOWNLOADS + "/WiFiDrop/";
    private final ContentResolver resolver;

    private final java.util.function.BiConsumer<Uri, String> onSaved;
    DownloadsStorage(ContentResolver resolver, java.util.function.BiConsumer<Uri, String> onSaved) {
        this.resolver = resolver; this.onSaved = onSaved;
    }

    @Override public Receiver.Upload create(String name) throws IOException {
        ContentValues row = new ContentValues();
        row.put(MediaStore.Downloads.DISPLAY_NAME, name);
        String mime = ReceivedFiles.mime(new File(name));
        row.put(MediaStore.Downloads.MIME_TYPE, mime);
        row.put(MediaStore.Downloads.RELATIVE_PATH, PATH);
        row.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri entry = resolver.insert(COLLECTION, row);
        if (entry == null) throw new IOException("Downloads unavailable");
        return new Receiver.Upload() {
            private boolean published;
            @Override public OutputStream open() throws IOException {
                OutputStream result = resolver.openOutputStream(entry, "w");
                if (result == null) throw new IOException("Cannot open Downloads");
                return result;
            }
            @Override public void commit() throws IOException {
                ContentValues visible = new ContentValues();
                visible.put(MediaStore.Downloads.IS_PENDING, 0);
                if (resolver.update(entry, visible, null, null) != 1) {
                    throw new IOException("Cannot publish Downloads entry");
                }
                published = true;
                if (onSaved != null) try { onSaved.accept(entry, mime); }
                catch (RuntimeException ignored) { }
            }
            @Override public void close() {
                if (!published) try { resolver.delete(entry, null, null); }
                catch (RuntimeException ignored) { }
            }
        };
    }
}
