package ru.florestdev.socialdownload;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DownloadManager {

    private static final String TAG = "DownloadManager";
    private static DownloadManager instance;
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, DownloadTask> activeDownloads = new ConcurrentHashMap<>();

    public interface DownloadCallback {
        void onProgress(int progress, String eta);
        void onSuccess(File file);
        void onError(String error);
        void onCancel();
    }

    private DownloadManager() {}

    public static synchronized DownloadManager getInstance() {
        if (instance == null) {
            instance = new DownloadManager();
        }
        return instance;
    }

    public void startDownload(Context context, String videoUrl, String quality, DownloadCallback callback) {
        String processId = String.valueOf(System.currentTimeMillis());
        DownloadTask task = new DownloadTask(context, videoUrl, quality, processId, callback);
        activeDownloads.put(processId, task);
        task.start();
    }

    public void cancelDownload(String processId) {
        DownloadTask task = activeDownloads.get(processId);
        if (task != null) {
            task.cancel();
            activeDownloads.remove(processId);
        }
        YoutubeDL.getInstance().destroyProcessById(processId);
        NotificationHelper.hideDownloadNotification(App.getContext());
    }

    public static void cancelDownload(Context context, String processId) {
        DownloadManager.getInstance().cancelDownload(processId);
        mainHandler.post(() -> {
            Toast.makeText(context, "Загрузка отменена", Toast.LENGTH_SHORT).show();
        });
    }

    private class DownloadTask {
        private final Context context;
        private final String videoUrl;
        private final String quality;
        private final String processId;
        private final DownloadCallback callback;
        private boolean isCancelled = false;
        private File tempFile;

        DownloadTask(Context context, String videoUrl, String quality, String processId, DownloadCallback callback) {
            this.context = context;
            this.videoUrl = videoUrl;
            this.quality = quality;
            this.processId = processId;
            this.callback = callback;
        }

        void start() {
            mainHandler.post(() -> {
                if (callback != null) callback.onProgress(0, "Подготовка...");
            });

            NotificationHelper.showDownloadProgress(context, "Подготовка...", 0, processId);

            new Thread(() -> {
                try {
                    String fileName = "video_" + System.currentTimeMillis() + ".mp4";
                    tempFile = FileHelper.createTempFile(context, fileName);

                    // Получаем информацию
                    YoutubeDLRequest infoRequest = new YoutubeDLRequest(videoUrl);
                    infoRequest.addOption("--no-playlist");
                    infoRequest.addOption("-J");
                    YoutubeDLResponse infoJson = YoutubeDL.getInstance().execute(infoRequest);
                    String videoTitle = extractTitleFromJson(infoJson.toString());
                    if (videoTitle == null) videoTitle = "Видео";

                    // Запрос на скачивание
                    YoutubeDLRequest downloadRequest = new YoutubeDLRequest(videoUrl);
                    downloadRequest.addOption("--no-playlist");
                    downloadRequest.addOption("-o", tempFile.getAbsolutePath());
                    downloadRequest.addOption("-f", getFormatForQuality(quality));
                    downloadRequest.addOption("--merge-output-format", "mp4");

                    final String finalVideoTitle = videoTitle;
                    NotificationHelper.showDownloadProgress(context, finalVideoTitle, 0, processId);

                    YoutubeDLResponse response = YoutubeDL.getInstance().execute(
                            downloadRequest,
                            processId,
                            false,
                            (progress, eta, output) -> {
                                if (isCancelled) {
                                    YoutubeDL.getInstance().destroyProcessById(processId);
                                    return null;
                                }

                                int progressInt = progress != null ? progress.intValue() : 0;
                                String etaText = eta != null && eta > 0 ? " осталось " + eta + "с" : "";

                                mainHandler.post(() -> {
                                    if (callback != null) callback.onProgress(progressInt, etaText);
                                });

                                NotificationHelper.showDownloadProgress(context, finalVideoTitle, progressInt, processId);
                                return null;
                            }
                    );

                    if (isCancelled) {
                        FileHelper.deleteTempFile(tempFile);
                        mainHandler.post(() -> {
                            if (callback != null) callback.onCancel();
                        });
                        return;
                    }

                    if (response != null && response.getExitCode() == 0) {
                        // Если tempFile не найден, проверяем, не добавил ли yt-dlp другое расширение
                        if (!tempFile.exists() || tempFile.length() == 0) {
                            File parentDir = tempFile.getParentFile();
                            if (parentDir != null) {
                                String baseName = tempFile.getName();
                                if (baseName.contains(".")) {
                                    baseName = baseName.substring(0, baseName.lastIndexOf('.'));
                                }
                                final String searchPrefix = baseName;
                                File[] matchingFiles = parentDir.listFiles((dir, name) -> name.startsWith(searchPrefix));

                                if (matchingFiles != null && matchingFiles.length > 0) {
                                    for (File f : matchingFiles) {
                                        if (f.exists() && f.length() > 0) {
                                            tempFile = f;
                                            break;
                                        }
                                    }
                                }
                            }
                        }

                        if (!tempFile.exists() || tempFile.length() == 0) {
                            throw new IOException("Файл не был создан или пустой");
                        }

                        String finalFileName = sanitizeFileName(videoTitle) + ".mp4";
                        Uri savedUri = FileHelper.saveVideoToDownloads(context, tempFile, finalFileName);

                        final File resultFile = tempFile;

                        mainHandler.post(() -> {
                            NotificationHelper.showDownloadProgress(context, finalVideoTitle, 100, processId);
                            if (callback != null) callback.onSuccess(resultFile);

                            // Удаляем временный файл ПОСЛЕ вызова onSuccess
                            FileHelper.deleteTempFile(resultFile);
                        });

                        mainHandler.postDelayed(() -> {
                            NotificationHelper.hideDownloadNotification(context);
                        }, 3000);

                    } else {
                        String error = response != null ? response.getErr() : "Неизвестная ошибка";
                        throw new IOException("Ошибка скачивания: " + error);
                    }

                } catch (Exception e) {
                    Log.e(TAG, "Ошибка загрузки", e);
                    FileHelper.deleteTempFile(tempFile);
                    NotificationHelper.hideDownloadNotification(context);
                    mainHandler.post(() -> {
                        String errorMsg = e.getMessage() != null ? e.getMessage() : "Неизвестная ошибка";
                        NotificationHelper.showErrorNotification(context, "Ошибка загрузки", errorMsg);
                        if (callback != null) callback.onError(errorMsg);
                    });
                } finally {
                    activeDownloads.remove(processId);
                }
            }).start();
        }

        void cancel() {
            isCancelled = true;
            YoutubeDL.getInstance().destroyProcessById(processId);
            FileHelper.deleteTempFile(tempFile);
            NotificationHelper.hideDownloadNotification(context);
        }

        private String extractTitleFromJson(String json) {
            try {
                int titleIndex = json.indexOf("\"title\":\"");
                if (titleIndex != -1) {
                    int start = titleIndex + 9;
                    int end = json.indexOf("\"", start);
                    if (end != -1) {
                        return json.substring(start, end).replace("\\", "");
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Ошибка парсинга названия", e);
            }
            return "Видео";
        }

        private String getFormatForQuality(String quality) {
            switch (quality) {
                case "720p":
                    return "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/best[height<=720][ext=mp4]/best";
                case "1080p":
                    return "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080][ext=mp4]/best";
                case "Лучшее":
                default:
                    return "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best";
            }
        }

        private String sanitizeFileName(String fileName) {
            String sanitized = fileName.replaceAll("[^a-zA-Zа-яА-Я0-9\\s\\-]", "")
                    .replaceAll("\\s+", "_")
                    .trim();
            return sanitized.isEmpty() ? "video_" + System.currentTimeMillis() : sanitized;
        }
    }
}