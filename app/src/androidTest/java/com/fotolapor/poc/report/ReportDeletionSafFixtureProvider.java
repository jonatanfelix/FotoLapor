package com.fotolapor.poc.report;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Test-only provider representing a user-selected SAF destination. */
public final class ReportDeletionSafFixtureProvider extends ContentProvider {
    private static final Pattern FIXTURE_NAME = Pattern.compile("[A-Za-z0-9_-]{1,80}\\.(jpg|pdf)");

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".jpg")
                ? "image/jpeg"
                : "application/pdf";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
            String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        File fixture;
        try {
            fixture = fixtureFile(uri);
        } catch (FileNotFoundException invalid) {
            return 0;
        }
        return fixture.delete() ? 1 : 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File fixture = fixtureFile(uri);
        File parent = fixture.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new FileNotFoundException("Could not create SAF fixture directory.");
        }
        int flags = mode.contains("w")
                ? ParcelFileDescriptor.MODE_WRITE_ONLY
                    | ParcelFileDescriptor.MODE_CREATE
                    | ParcelFileDescriptor.MODE_TRUNCATE
                : ParcelFileDescriptor.MODE_READ_ONLY;
        return ParcelFileDescriptor.open(fixture, flags);
    }

    private File fixtureFile(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || !FIXTURE_NAME.matcher(name).matches()) {
            throw new FileNotFoundException("Invalid SAF fixture name.");
        }
        try {
            File root = new File(fixtureContext().getFilesDir(), "report-deletion-saf-fixtures")
                    .getCanonicalFile();
            File fixture = new File(root, name).getCanonicalFile();
            if (!root.equals(fixture.getParentFile())) {
                throw new FileNotFoundException("SAF fixture escaped its private directory.");
            }
            return fixture;
        } catch (IOException failure) {
            FileNotFoundException wrapped = new FileNotFoundException("Could not resolve SAF fixture path.");
            wrapped.initCause(failure);
            throw wrapped;
        }
    }

    private android.content.Context fixtureContext() throws FileNotFoundException {
        android.content.Context context = getContext();
        if (context == null) {
            throw new FileNotFoundException("SAF fixture provider is not attached.");
        }
        return context;
    }
}
