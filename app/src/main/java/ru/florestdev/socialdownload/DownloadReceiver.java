package ru.florestdev.socialdownload;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.yausername.youtubedl_android.YoutubeDL;

public class DownloadReceiver extends BroadcastReceiver {

    public static final String ACTION_CANCEL = "ru.florestdev.socialdownload";
    public static final String EXTRA_PROCESS_ID = "1";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_CANCEL.equals(intent.getAction())) {
            String processId = intent.getStringExtra(EXTRA_PROCESS_ID);
            if (processId != null) {
                // Останавливаем загрузку
                YoutubeDL.getInstance().destroyProcessById(processId);
                // Скрываем уведомление
                NotificationHelper.hideDownloadNotification(context);
                // Показываем Toast через Handler (т.к. мы в BroadcastReceiver)
                DownloadManager.cancelDownload(context, processId);
            }
        }
    }
}