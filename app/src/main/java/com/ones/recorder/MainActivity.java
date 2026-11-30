package com.ones.recorder;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_PERMS = 100;
    private static final String TAG = "OnesRecorder";

    private TextView statusText;
    private TextView summaryText;
    private LinearLayout listContainer;
    private ScrollView scrollView;

    private android.media.MediaPlayer player;
    private Button currentPlayBtn;

    private Handler pollHandler;
    private Runnable pollRunnable;
    private int lastFileCount = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 64, 48, 48);

        statusText = new TextView(this);
        statusText.setTextSize(16);
        statusText.setPadding(0, 0, 0, 16);
        root.addView(statusText);

        summaryText = new TextView(this);
        summaryText.setTextSize(13);
        summaryText.setTextColor(0xFF66706A);
        summaryText.setPadding(0, 0, 0, 24);
        root.addView(summaryText);

        TextView pathText = new TextView(this);
        pathText.setTextSize(11);
        pathText.setTextColor(0xFF999999);
        pathText.setText("保存路径: " + getRecordDir().getAbsolutePath());
        pathText.setPadding(0, 0, 0, 24);
        root.addView(pathText);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, 0, 0, 32);

        Button startBtn = new Button(this);
        startBtn.setText("开始录音");
        startBtn.setOnClickListener(v -> {
            Log.d(TAG, "Start button clicked, perms=" + checkPerms());
            if (checkPerms()) startRecording();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(0, 0, 16, 0);
        startBtn.setLayoutParams(lp);
        btnRow.addView(startBtn);

        Button stopBtn = new Button(this);
        stopBtn.setText("停止录音");
        stopBtn.setOnClickListener(v -> stopRecording());
        lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        stopBtn.setLayoutParams(lp);
        btnRow.addView(stopBtn);

        root.addView(btnRow);

        TextView listTitle = new TextView(this);
        listTitle.setText("已保存的录音");
        listTitle.setTextSize(15);
        listTitle.setTypeface(listTitle.getTypeface(), android.graphics.Typeface.BOLD);
        listTitle.setPadding(0, 16, 0, 12);
        root.addView(listTitle);

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        svLp.weight = 1;
        scrollView.setLayoutParams(svLp);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer);
        root.addView(scrollView);

        setContentView(root);

        updateStatus(false);
        refreshList();

        if (!checkPerms()) {
            ActivityCompat.requestPermissions(this, getRequiredPerms(), REQ_PERMS);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        startPolling();
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopPolling();
    }

    private void startPolling() {
        pollHandler = new Handler(Looper.getMainLooper());
        pollRunnable = new Runnable() {
            @Override
            public void run() {
                int count = getFileCount();
                if (count != lastFileCount) {
                    Log.d(TAG, "File count changed: " + lastFileCount + " -> " + count);
                    lastFileCount = count;
                    refreshList();
                }
                pollHandler.postDelayed(pollRunnable, 3000);
            }
        };
        pollHandler.post(pollRunnable);
    }

    private void stopPolling() {
        if (pollHandler != null && pollRunnable != null) {
            pollHandler.removeCallbacks(pollRunnable);
        }
    }

    private int getFileCount() {
        File dir = getRecordDir();
        if (!dir.exists()) return 0;
        File[] arr = dir.listFiles((d, name) -> name.endsWith(".m4a"));
        return arr != null ? arr.length : 0;
    }

    private String[] getRequiredPerms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return new String[]{
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.POST_NOTIFICATIONS
            };
        }
        return new String[]{Manifest.permission.RECORD_AUDIO};
    }

    private boolean checkPerms() {
        for (String p : getRequiredPerms()) {
            if (ContextCompat.checkSelfPermission(this, p)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int code, @NonNull String[] perms,
                                           @NonNull int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_PERMS) {
            if (checkPerms()) {
                startRecording();
            } else {
                statusText.setText("需要麦克风权限才能录音");
            }
        }
    }

    private void startRecording() {
        Intent intent = new Intent(this, RecordingService.class);
        intent.setAction(RecordingService.ACTION_START);
        ContextCompat.startForegroundService(this, intent);
        updateStatus(true);
    }

    private void stopRecording() {
        Intent intent = new Intent(this, RecordingService.class);
        intent.setAction(RecordingService.ACTION_STOP);
        startService(intent);
        updateStatus(false);
        refreshList();
    }

    private void updateStatus(boolean recording) {
        statusText.setText(recording ? "录音中 · 每小时自动切片" : "未录音 · 点击「开始录音」");
        statusText.setTextColor(recording ? 0xFF176B4D : 0xFF66706A);
    }

    private File getRecordDir() {
        return new File(Environment.getExternalStorageDirectory(), "Recordings/ones");
    }

    private void refreshList() {
        List<File> files = new ArrayList<>();
        File dir = getRecordDir();
        if (dir.exists() && dir.isDirectory()) {
            File[] arr = dir.listFiles((d, name) -> name.endsWith(".m4a"));
            if (arr != null) Collections.addAll(files, arr);
        }
        Collections.sort(files, Collections.reverseOrder());

        long total = 0;
        for (File f : files) total += f.length();
        summaryText.setText(files.size() + " 个录音 · 共 " + formatSize(total));

        listContainer.removeAllViews();
        if (files.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无录音文件");
            empty.setTextColor(0xFF999999);
            empty.setPadding(0, 32, 0, 32);
            listContainer.addView(empty);
            return;
        }

        for (int i = 0; i < files.size(); i++) {
            listContainer.addView(createFileRow(files.get(i), i));
        }
    }

    private View createFileRow(File file, int index) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        if (index > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(0xFFD9DFDA);
            LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1);
            wrapper.addView(divider, dvLp);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, 20, 0, 20);

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        infoLp.setMargins(0, 0, 16, 0);
        infoCol.setLayoutParams(infoLp);

        TextView nameView = new TextView(this);
        nameView.setTextSize(14);
        nameView.setText(file.getName());
        infoCol.addView(nameView);

        TextView pathView = new TextView(this);
        pathView.setTextSize(10);
        pathView.setTextColor(0xFF999999);
        pathView.setText(file.getAbsolutePath());
        pathView.setPadding(0, 4, 0, 0);
        infoCol.addView(pathView);

        TextView metaView = new TextView(this);
        metaView.setTextSize(11);
        metaView.setTextColor(0xFF66706A);
        metaView.setText(parseTimestamp(file.getName()) + " · " + formatSize(file.length()));
        metaView.setPadding(0, 4, 0, 0);
        infoCol.addView(metaView);

        row.addView(infoCol);

        Button playBtn = new Button(this);
        playBtn.setText("播放");
        playBtn.setMinimumWidth(160);
        playBtn.setOnClickListener(v -> {
            if (player != null) {
                player.release();
                player = null;
                if (currentPlayBtn != null) currentPlayBtn.setText("播放");
                if (currentPlayBtn == playBtn) {
                    currentPlayBtn = null;
                    return;
                }
            }
            try {
                player = new android.media.MediaPlayer();
                player.setDataSource(file.getAbsolutePath());
                player.setOnCompletionListener(mp -> {
                    playBtn.setText("播放");
                    player.release();
                    player = null;
                    currentPlayBtn = null;
                });
                player.prepare();
                player.start();
                playBtn.setText("停止");
                currentPlayBtn = playBtn;
            } catch (Exception e) {
                playBtn.setText("失败");
            }
        });
        row.addView(playBtn);

        Button deleteBtn = new Button(this);
        deleteBtn.setText("删除");
        deleteBtn.setMinimumWidth(160);
        deleteBtn.setOnClickListener(v -> {
            if (player != null) {
                player.release();
                player = null;
                if (currentPlayBtn != null) {
                    currentPlayBtn.setText("播放");
                    currentPlayBtn = null;
                }
            }
            boolean deleted = file.delete();
            if (deleted) {
                Toast.makeText(this, "已删除: " + file.getName(), Toast.LENGTH_SHORT).show();
                lastFileCount = -1;
                refreshList();
            } else {
                Toast.makeText(this, "删除失败", Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(deleteBtn);

        wrapper.addView(row);
        return wrapper;
    }

    @Override
    protected void onResume() {
        super.onResume();
        lastFileCount = -1;
        refreshList();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private String parseTimestamp(String filename) {
        String base = filename.replace(".m4a", "");
        String[] parts = base.split("_");
        if (parts.length >= 2 && parts[0].length() == 8 && parts[1].length() >= 6) {
            String d = parts[0], t = parts[1];
            return d.substring(0,4) + "-" + d.substring(4,6) + "-" + d.substring(6,8)
                    + " " + t.substring(0,2) + ":" + t.substring(2,4) + ":" + t.substring(4,6);
        }
        return base;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0);
    }
}