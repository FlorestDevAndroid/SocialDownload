package ru.florestdev.socialdownload;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;

import com.yausername.youtubedl_android.YoutubeDLOptions;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.*;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    public static final int REQUEST_CODE_PERMISSIONS = 100;
    private static final String CHANNEL_ID = "florestdev_download";
    private static final String CHANNEL_NAME = "Загрузки видео";

    // UI Elements
    private TextInputEditText etVideoUrl;
    private Spinner spinnerQuality;
    private TextView tvVideoTitle, tvVideoAuthor, tvVideoDuration, tvStatus, tvProgress;
    private ProgressBar progressBar;
    private MaterialCardView cardVideoInfo;
    private View layoutProgress;
    private com.google.android.material.button.MaterialButton btnGetInfo, btnDownload;

    private String currentVideoUrl = "";
    private String currentVideoTitle = "";
    private DownloadManager.DownloadCallback downloadCallback;
    private Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isYoutubeDLInitialized = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Инициализация UI
        initViews();

        // Создание канала уведомлений
        createNotificationChannel();

        // Проверка разрешений и инициализация YoutubeDL
        checkAndRequestPermissions();

        // Настройка слушателей
        setupListeners();

        // Установка дефолтных качеств
        setDefaultQualities();

        // Инициализация YoutubeDL в фоне
        initializeYoutubeDLAsync();

        updateYoutubeDL();
    }

    private void initViews() {
        etVideoUrl = findViewById(R.id.etVideoUrl);
        spinnerQuality = findViewById(R.id.spinnerQuality);
        tvVideoTitle = findViewById(R.id.tvVideoTitle);
        tvVideoAuthor = findViewById(R.id.tvVideoAuthor);
        tvVideoDuration = findViewById(R.id.tvVideoDuration);
        tvStatus = findViewById(R.id.tvStatus);
        tvProgress = findViewById(R.id.tvProgress);
        progressBar = findViewById(R.id.progressBar);
        cardVideoInfo = findViewById(R.id.cardVideoInfo);
        layoutProgress = findViewById(R.id.layoutProgress);
        btnGetInfo = findViewById(R.id.btnGetInfo);
        btnDownload = findViewById(R.id.btnDownload);

        // Изначально кнопки недоступны до инициализации
        btnGetInfo.setEnabled(false);
        btnDownload.setEnabled(false);
        tvStatus.setText("⏳ Инициализация загрузчика...");
    }

    private void setupListeners() {
        btnGetInfo.setOnClickListener(v -> getVideoInfo());
        btnDownload.setOnClickListener(v -> startDownload());
    }

    private void setDefaultQualities() {
        List<String> defaultQualities = Arrays.asList("Лучшее", "720p", "1080p");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                defaultQualities
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerQuality.setAdapter(adapter);
    }

    /**
     * Асинхронная инициализация YoutubeDL
     */
    private void initializeYoutubeDLAsync() {
        new Thread(() -> {
            try {
                Log.d(TAG, "Начинаем инициализацию YoutubeDL...");

                YoutubeDL.getInstance().init(getApplicationContext());
                isYoutubeDLInitialized = true;
                Log.d(TAG, "YoutubeDL инициализирован успешно");

                runOnUiThread(() -> {
                    btnGetInfo.setEnabled(true);
                    btnDownload.setEnabled(true);
                    tvStatus.setText("✅ Готов к работе");
                    Toast.makeText(MainActivity.this,
                            "Загрузчик инициализирован",
                            Toast.LENGTH_SHORT).show();
                });
            } catch (YoutubeDLException e) {
                Log.e(TAG, "Ошибка инициализации YoutubeDL", e);
                runOnUiThread(() -> {
                    btnGetInfo.setEnabled(false);
                    btnDownload.setEnabled(false);
                    tvStatus.setText("❌ Ошибка инициализации: " + e.getMessage());
                    Toast.makeText(MainActivity.this,
                            "Ошибка инициализации загрузчика. Перезапустите приложение.",
                            Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void getVideoInfo() {
        // Проверяем инициализацию
        if (!isYoutubeDLInitialized) {
            Toast.makeText(this, "Загрузчик еще не инициализирован. Подождите...", Toast.LENGTH_SHORT).show();
            return;
        }

        String url = etVideoUrl.getText().toString().trim();
        if (url.isEmpty()) {
            Toast.makeText(this, "Введите ссылку на видео", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, "Введите корректную ссылку", Toast.LENGTH_SHORT).show();
            return;
        }

        currentVideoUrl = url;
        btnGetInfo.setEnabled(false);
        btnGetInfo.setText("⏳ Загрузка...");
        tvStatus.setText("Получение информации...");
        cardVideoInfo.setVisibility(View.GONE);

        new Thread(() -> {
            try {
                // Получаем информацию о видео
                String info = getVideoInfoFromYoutubeDL(url);
                parseAndDisplayVideoInfo(info);

                // Получаем доступные качества
                List<String> qualities = getAvailableQualities(info);

                runOnUiThread(() -> {
                    updateQualitySpinner(qualities);
                    btnGetInfo.setEnabled(true);
                    btnGetInfo.setText("🔍 Получить информацию");
                    tvStatus.setText("✅ Информация получена");
                    cardVideoInfo.setVisibility(View.VISIBLE);
                    btnDownload.setEnabled(true);
                });

            } catch (Exception e) {
                Log.e(TAG, "Ошибка получения информации", e);
                runOnUiThread(() -> {
                    btnGetInfo.setEnabled(true);
                    btnGetInfo.setText("🔍 Получить информацию");
                    tvStatus.setText("❌ Ошибка: " + e.getMessage());
                    Toast.makeText(MainActivity.this,
                            "Не удалось получить информацию: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void updateYoutubeDL() {
        new Thread(() -> {
            try {
                // Синхронное обновление - выполняется в фоновом потоке
                YoutubeDL.UpdateStatus status = YoutubeDL.getInstance()
                        .updateYoutubeDL(MainActivity.this, YoutubeDL.UpdateChannel._STABLE);

                runOnUiThread(() -> {
                    if (status == YoutubeDL.UpdateStatus.DONE) {
                        Toast.makeText(MainActivity.this,
                                "yt-dlp успешно обновлён!", Toast.LENGTH_SHORT).show();
                    } else if (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) {
                        Toast.makeText(MainActivity.this,
                                "yt-dlp уже последней версии", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(MainActivity.this,
                                "Ошибка обновления", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this,
                            "Ошибка обновления: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private String getVideoInfoFromYoutubeDL(String url) throws Exception {
        com.yausername.youtubedl_android.YoutubeDLRequest request =
                new com.yausername.youtubedl_android.YoutubeDLRequest(url);
        request.addOption("--no-playlist");
        request.addOption("-J"); // Получить JSON
        com.yausername.youtubedl_android.YoutubeDLResponse response =
                YoutubeDL.getInstance().execute(request);

        return response.getOut();
    }

    private void parseAndDisplayVideoInfo(String json) throws Exception {
        JSONObject obj = new JSONObject(json);

        String title = obj.optString("title", "Без названия");
        String author = obj.optString("uploader", "Неизвестный автор");
        long duration = obj.optLong("duration", 0);

        currentVideoTitle = title;

        // Форматируем длительность
        String durationStr = formatDuration(duration);

        runOnUiThread(() -> {
            tvVideoTitle.setText("📹 " + title);
            tvVideoAuthor.setText("👤 " + author);
            tvVideoDuration.setText("⏱️ " + durationStr);
        });
    }

    private List<String> getAvailableQualities(String json) throws Exception {
        List<String> qualities = new ArrayList<>();
        Set<Integer> uniqueHeights = new HashSet<>();
        JSONObject obj = new JSONObject(json);
        JSONArray formats = obj.getJSONArray("formats");

        // Собираем все доступные высоты
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.getJSONObject(i);
            int height = format.optInt("height", 0);
            String acodec = format.optString("acodec", "none");
            String vcodec = format.optString("vcodec", "none");

            // Проверяем, что это видео с аудио
            if (!"none".equals(vcodec) && !"none".equals(acodec) && height > 0) {
                uniqueHeights.add(height);
            }
        }

        // Сортируем по убыванию (сначала самое высокое)
        List<Integer> sortedHeights = new ArrayList<>(uniqueHeights);
        Collections.sort(sortedHeights, Collections.reverseOrder());

        // Добавляем "Лучшее" в начало
        qualities.add("Лучшее");

        // Добавляем все качества
        for (int height : sortedHeights) {
            String quality = height + "p";
            qualities.add(quality);
        }

        return qualities;
    }

    private void updateQualitySpinner(List<String> qualities) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                qualities
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerQuality.setAdapter(adapter);

        // Выбираем лучшее качество по умолчанию
        if (!qualities.isEmpty()) {
            spinnerQuality.setSelection(0);
        }
    }

    private String formatDuration(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;

        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, secs);
        } else {
            return String.format("%02d:%02d", minutes, secs);
        }
    }

    private void startDownload() {
        // Проверяем инициализацию
        if (!isYoutubeDLInitialized) {
            Toast.makeText(this, "Загрузчик еще не инициализирован. Подождите...", Toast.LENGTH_SHORT).show();
            return;
        }

        String url = etVideoUrl.getText().toString().trim();
        if (url.isEmpty()) {
            Toast.makeText(this, "Введите ссылку", Toast.LENGTH_SHORT).show();
            return;
        }

        String quality = spinnerQuality.getSelectedItem().toString();

        // Показываем прогресс
        layoutProgress.setVisibility(View.VISIBLE);
        progressBar.setProgress(0);
        tvProgress.setText("0%");
        btnDownload.setEnabled(false);
        btnGetInfo.setEnabled(false);
        tvStatus.setText("⏳ Скачивание...");

        // Создаем callback для отслеживания прогресса
        downloadCallback = new DownloadManager.DownloadCallback() {
            @Override
            public void onProgress(int progress, String eta) {
                runOnUiThread(() -> {
                    progressBar.setProgress(progress);
                    String progressText = progress + "%";
                    if (eta != null && !eta.isEmpty()) {
                        progressText += " " + eta;
                    }
                    tvProgress.setText(progressText);
                    tvStatus.setText("Скачивание: " + progress + "%");
                });
            }

            @Override
            public void onSuccess(File file) {
                runOnUiThread(() -> {
                    progressBar.setProgress(100);
                    tvProgress.setText("100% ✅");
                    tvStatus.setText("✅ Скачивание завершено!");
                    btnDownload.setEnabled(true);
                    btnGetInfo.setEnabled(true);

                    Toast.makeText(MainActivity.this,
                            "Видео сохранено в папку Movies.",
                            Toast.LENGTH_LONG).show();

                    // Скрываем прогресс через 3 секунды
                    mainHandler.postDelayed(() -> {
                        layoutProgress.setVisibility(View.GONE);
                    }, 3000);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    tvStatus.setText("❌ Ошибка: " + error);
                    btnDownload.setEnabled(true);
                    btnGetInfo.setEnabled(true);
                    layoutProgress.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this,
                            "Ошибка: " + error,
                            Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onCancel() {
                runOnUiThread(() -> {
                    tvStatus.setText("⏹️ Загрузка отменена");
                    btnDownload.setEnabled(true);
                    btnGetInfo.setEnabled(true);
                    layoutProgress.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this,
                            "Загрузка отменена",
                            Toast.LENGTH_SHORT).show();
                });
            }
        };

        // Запускаем скачивание
        DownloadManager.getInstance().startDownload(
                this,
                url,
                quality,
                downloadCallback
        );
    }

    // ========== Разрешения ==========

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Уведомления о загрузке видео");
            channel.setSound(null, null);
            channel.enableVibration(false);

            NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }

        // Также создаем каналы для NotificationHelper
        NotificationHelper.createNotificationChannels(this);
    }

    private void checkAndRequestPermissions() {
        String[] permissions;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions = new String[]{
                    Manifest.permission.POST_NOTIFICATIONS,
                    Manifest.permission.READ_MEDIA_VIDEO
            };
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            permissions = new String[]{
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE
            };
        } else {
            permissions = new String[]{};
        }

        List<String> missingPermissions = new ArrayList<>();
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(permission);
            }
        }

        if (!missingPermissions.isEmpty()) {
            ActivityCompat.requestPermissions(
                    this,
                    missingPermissions.toArray(new String[0]),
                    REQUEST_CODE_PERMISSIONS
            );
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }

            if (!allGranted) {
                // Показываем диалог с объяснением
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Требуются разрешения")
                        .setMessage("Для работы приложения необходимы разрешения на сохранение файлов и показ уведомлений.")
                        .setPositiveButton("Настройки", (dialog, which) -> {
                            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            intent.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(intent);
                        })
                        .setNegativeButton("Закрыть", null)
                        .show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Отменяем загрузку если активна
        NotificationHelper.hideDownloadNotification(this);
    }
}