package com.fotolapor.poc.report;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/** Test-only provider that holds the destination write until the post-reboot test releases it. */
public final class ProductPdfPersistedSafRebootFixtureProvider extends ContentProvider {
    private static final String FIXTURE_DIR = "gate2-p07-provider";
    private static final long WAIT_LIMIT_MS = 120 * 1000L;

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return "application/pdf";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File directory = fixtureDirectory();
        MatrixCursor cursor = new MatrixCursor(new String[]{"open_count", "entered", "released"});
        cursor.addRow(new Object[]{
                readOpenCount(new File(directory, "open-count")),
                new File(directory, "open-entered").isFile() ? 1 : 0,
                new File(directory, "allow-copy").isFile() ? 1 : 0
        });
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        File directory = fixtureDirectory();
        int deleted = 0;
        if (destinationFile(uri).delete()) deleted++;
        deleted += deleteFixtureFile(directory, "open-count");
        deleted += deleteFixtureFile(directory, "open-entered");
        deleted += deleteFixtureFile(directory, "allow-copy");
        directory.delete();
        return deleted;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        if (values == null) return 0;
        File directory = fixtureDirectory();
        if (Boolean.TRUE.equals(values.getAsBoolean("allowCopy"))) {
            try {
                createFlag(new File(directory, "allow-copy"));
                return 1;
            } catch (FileNotFoundException failure) {
                throw new IllegalStateException("Could not release the held fixture write.", failure);
            }
        }
        if (Boolean.TRUE.equals(values.getAsBoolean("reset"))) {
            deleteFixtureFile(directory, "open-count");
            deleteFixtureFile(directory, "open-entered");
            deleteFixtureFile(directory, "allow-copy");
            destinationFile(uri).delete();
            return 1;
        }
        return 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && mode.contains("r") && !mode.contains("w")) {
            File destination = destinationFile(uri);
            if (!destination.isFile()) throw new FileNotFoundException("Fixture destination does not exist.");
            return ParcelFileDescriptor.open(destination, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        if (mode == null || !mode.contains("w")) {
            throw new FileNotFoundException("Fixture only accepts destination reads and writes.");
        }
        File directory = fixtureDirectory();
        incrementOpenCount(new File(directory, "open-count"));
        createFlag(new File(directory, "open-entered"));

        File release = new File(directory, "allow-copy");
        long deadline = android.os.SystemClock.elapsedRealtime() + WAIT_LIMIT_MS;
        while (!release.isFile()) {
            if (android.os.SystemClock.elapsedRealtime() >= deadline) {
                throw new FileNotFoundException("Post-reboot fixture release was not received.");
            }
            try {
                Thread.sleep(100L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new FileNotFoundException("Fixture write was interrupted.");
            }
        }

        File destination = destinationFile(uri);
        try {
            return ParcelFileDescriptor.open(
                    destination,
                    ParcelFileDescriptor.MODE_CREATE |
                            ParcelFileDescriptor.MODE_TRUNCATE |
                            ParcelFileDescriptor.MODE_WRITE_ONLY);
        } catch (IOException failure) {
            throw new FileNotFoundException("Fixture destination could not be opened: " + failure.getMessage());
        }
    }

    private File fixtureDirectory() {
        Context providerContext = getContext();
        if (providerContext == null) throw new IllegalStateException("Fixture context is unavailable.");
        File directory = new File(providerContext.getFilesDir(), FIXTURE_DIR);
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("Fixture directory is unavailable.");
        }
        return directory;
    }

    private File destinationFile(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null || !name.matches("p07-[A-Za-z0-9._-]{1,100}\\.pdf")) {
            throw new IllegalArgumentException("Fixture destination name is invalid.");
        }
        return new File(fixtureDirectory(), name);
    }

    private static int readOpenCount(File countFile) {
        if (!countFile.isFile()) return 0;
        try (FileReader reader = new FileReader(countFile)) {
            StringBuilder value = new StringBuilder();
            char[] buffer = new char[32];
            int length;
            while ((length = reader.read(buffer)) >= 0) value.append(buffer, 0, length);
            return Integer.parseInt(value.toString().trim());
        } catch (Exception failure) {
            throw new IllegalStateException("Fixture open counter is corrupt.", failure);
        }
    }

    private static int deleteFixtureFile(File directory, String name) {
        return new File(directory, name).delete() ? 1 : 0;
    }

    private static void createFlag(File file) throws FileNotFoundException {
        try {
            if (!file.exists() && !file.createNewFile()) {
                throw new IOException("Could not create fixture flag.");
            }
        } catch (IOException failure) {
            FileNotFoundException wrapped = new FileNotFoundException("Could not create fixture flag.");
            wrapped.initCause(failure);
            throw wrapped;
        }
    }

    private static synchronized void incrementOpenCount(File countFile) throws FileNotFoundException {
        int count = readOpenCount(countFile);
        try (FileWriter writer = new FileWriter(countFile, false)) {
            writer.write(Integer.toString(count + 1));
            writer.flush();
        } catch (IOException failure) {
            throw new FileNotFoundException("Fixture open counter could not be saved.");
        }
    }
}

