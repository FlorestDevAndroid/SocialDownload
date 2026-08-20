package ru.florestdev.socialdownload;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

public class NotificationHelper {

    public static final String CHANNEL_ID_DOWNLOAD = "download_channel";
    public static final String CHANNEL_ID_ERROR = "error_channel";
    public static final int NOTIFICATION_ID_DOWNLOAD = 1001;
    public static final int NOTIFICATION_ID_ERROR = 1002;

    /**
     * Создает все каналы уведомлений для Android 8.0+
     */
    public static void createNotificationChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;

            // Канал для загрузок
            NotificationChannel downloadChannel = new NotificationChannel(
                    CHANNEL_ID_DOWNLOAD,
                    "Загрузки видео",
                    NotificationManager.IMPORTANCE_LOW
            );
            downloadChannel.setDescription("Уведомления о ходе скачивания");
            downloadChannel.setSound(null, null);
            downloadChannel.enableVibration(false);
            downloadChannel.setShowBadge(false);
            manager.createNotificationChannel(downloadChannel);

            // Канал для ошибок
            NotificationChannel errorChannel = new NotificationChannel(
                    CHANNEL_ID_ERROR,
                    "Ошибки",
                    NotificationManager.IMPORTANCE_HIGH
            );
            errorChannel.setDescription("Уведомления об ошибках");
            errorChannel.enableVibration(true);
            errorChannel.setShowBadge(true);
            manager.createNotificationChannel(errorChannel);
        }
    }

    /**
     * Показывает уведомление о прогрессе загрузки
     */
    public static void showDownloadProgress(Context context, String videoTitle, int progress, String processId) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        // Intent при клике на уведомление
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        // Intent для кнопки "Отмена"
        Intent cancelIntent = new Intent(context, DownloadReceiver.class);
        cancelIntent.setAction(DownloadReceiver.ACTION_CANCEL);
        cancelIntent.putExtra(DownloadReceiver.EXTRA_PROCESS_ID, processId);
        PendingIntent cancelPendingIntent = PendingIntent.getBroadcast(
                context,
                1,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID_DOWNLOAD)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Скачивание видео")
                .setContentText(videoTitle != null ? videoTitle : "Подготовка...")
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setAutoCancel(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);

        if (progress >= 0 && progress < 100) {
            builder.setProgress(100, progress, false);
            builder.setContentText(videoTitle + " - " + progress + "%");
        } else if (progress == -1) {
            builder.setProgress(0, 0, true); // Бесконечный индикатор
            builder.setContentText("Подготовка...");
        } else {
            // Завершено
            builder.setProgress(0, 0, false);
            builder.setOngoing(false);
            builder.setAutoCancel(true);
            builder.setSmallIcon(android.R.drawable.stat_sys_download_done);
            builder.setContentText("✅ Загрузка завершена!");
        }

        // Добавляем кнопку отмены только если загрузка активна
        if (progress >= 0 && progress < 100) {
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Отмена", cancelPendingIntent);
        }

        manager.notify(NOTIFICATION_ID_DOWNLOAD, builder.build());
    }

    /**
     * Показывает уведомление об ошибке
     */
    public static void showErrorNotification(Context context, String title, String message) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle("❌ " + title)
                .setContentText(message)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build();

        manager.notify(NOTIFICATION_ID_ERROR, notification);
    }

    /**
     * Скрывает уведомление о загрузке
     */
    public static void hideDownloadNotification(Context context) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID_DOWNLOAD);
        }
    }
}