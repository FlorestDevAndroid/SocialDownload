package ru.florestdev.socialdownload;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public class FileHelper {

    private static final String TAG = "FileHelper";

    /**
     * Сохраняет файл в папку Downloads (или в MediaStore на Android 10+)
     */
    public static Uri saveVideoToDownloads(Context context, File sourceFile, String fileName) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ — используем MediaStore
            return saveUsingMediaStore(context, sourceFile, fileName);
        } else {
            // Android 8-9 — сохраняем напрямую
            return saveDirectly(context, sourceFile, fileName);
        }
    }

    /**
     * Сохранение через MediaStore (Android 10+)
     */
    private static Uri saveUsingMediaStore(Context context, File sourceFile, String fileName) throws IOException {
        ContentResolver resolver = context.getContentResolver();

        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, fileName);
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES);
        values.put(MediaStore.Video.Media.IS_PENDING, 1);

        Uri uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IOException("Не удалось создать запись в MediaStore");
        }

        try (OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) {
                throw new IOException("Не удалось открыть выходной поток");
            }
            copyFile(sourceFile, out);
        } catch (Exception e) {
            resolver.delete(uri, null, null);
            throw new IOException("Ошибка при записи файла через MediaStore: " + e.getMessage(), e);
        }

        // Снимаем флаг PENDING
        values.clear();
        values.put(MediaStore.Video.Media.IS_PENDING, 0);
        resolver.update(uri, values, null, null);

        Log.d(TAG, "Файл сохранен через MediaStore: " + uri.toString());
        return uri;
    }

    /**
     * Прямое сохранение (Android 8-9)
     */
    private static Uri saveDirectly(Context context, File sourceFile, String fileName) throws IOException {
        File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
        if (!downloadsDir.exists()) {
            if (!downloadsDir.mkdirs()) {
                throw new IOException("Не удалось создать папку Movies");
            }
        }

        File destFile = new File(downloadsDir, fileName);
        int counter = 1;
        while (destFile.exists()) {
            String nameWithoutExt = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
            String ext = fileName.contains(".") ? fileName.substring(fileName.lastIndexOf('.')) : "";
            destFile = new File(downloadsDir, nameWithoutExt + "_" + counter + ext);
            counter++;
        }

        try (OutputStream out = new FileOutputStream(destFile)) {
            copyFile(sourceFile, out);
        }

        Log.d(TAG, "Файл сохранен напрямую: " + destFile.getAbsolutePath());
        return FileProviderHelper.getUriForFile(context, destFile);
    }

    /**
     * Копирует файл в OutputStream
     */
    private static void copyFile(File sourceFile, OutputStream out) throws IOException {
        try (FileInputStream in = new FileInputStream(sourceFile)) {
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
            }
            out.flush();
        }
    }

    /**
     * Создает временный файл для скачивания
     */
    public static File createTempFile(Context context, String fileName) throws IOException {
        File cacheDir = context.getExternalCacheDir();
        if (cacheDir == null) {
            cacheDir = context.getCacheDir();
        }
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
        return new File(cacheDir, fileName);
    }

    /**
     * Удаляет временный файл
     */
    public static boolean deleteTempFile(File file) {
        if (file != null && file.exists()) {
            return file.delete();
        }
        return false;
    }
}