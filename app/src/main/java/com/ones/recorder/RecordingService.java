package com.ones.recorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RecordingService extends Service {

    public static final String ACTION_FILE_SAVED = "com.ones.recorder.FILE_SAVED";

    private static final String TAG = "OnesRecorder";
    private static final String CHANNEL_ID = "ones_recording";
    private static final int NOTIFICATION_ID = 1;

    public static final String ACTION_START = "com.ones.recorder.START";
    public static final String ACTION_STOP = "com.ones.recorder.STOP";

    public static final int SLICE_MS = 60 * 60 * 1000;  // 1 hour
    public static final int BITRATE = 48_000;

    private MediaRecorder recorder;
    private File currentFile;
    private PowerManager.WakeLock wakeLock;
    private volatile boolean running;
    private Thread sliceThread;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ones:recording");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            stopRecording();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running) {
            startForegroundWithNotification();
            running = true;
            wakeLock.acquire(SLICE_MS + 10_000L);
            startSliceLoop();
        }
        return START_STICKY;
    }

    private void startSliceLoop() {
        sliceThread = new Thread(() -> {
            while (running) {
                try {
                    currentFile = makeOutputFile();
                    startRecorder(currentFile);
                    Log.i(TAG, "Recording: " + currentFile.getName());
                    Thread.sleep(SLICE_MS);
                    stopRecorder();
                    notifyFileSaved(currentFile);
                } catch (InterruptedException e) {
                    Log.i(TAG, "Slice loop interrupted");
                    break;
                } catch (Exception e) {
                    Log.e(TAG, "Record error", e);
                    stopRecorder();
                    try { Thread.sleep(3000); } catch (InterruptedException ignored) { break; }
                }
            }
            stopRecorder();
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        }, "ones-slice");
        sliceThread.start();
    }

    private void startRecorder(File file) throws Exception {
        recorder = new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setAudioEncodingBitRate(BITRATE);
        recorder.setAudioSamplingRate(16000);
        recorder.setOutputFile(file.getAbsolutePath());
        recorder.prepare();
        recorder.start();
    }

    private void stopRecording() {
        running = false;
        if (sliceThread != null) sliceThread.interrupt();
        stopRecorder();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
    }

    private void stopRecorder() {
        if (recorder != null) {
            try { recorder.stop(); } catch (Exception ignored) {}
            try { recorder.release(); } catch (Exception ignored) {}
            recorder = null;
        }
    }

    private File makeOutputFile() {
        File dir = new File(Environment.getExternalStorageDirectory(), "Recordings/ones");
        if (!dir.exists()) dir.mkdirs();
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        return new File(dir, ts + "_phone.m4a");
    }

    private void notifyFileSaved(File file) {
        long size = file.exists() ? file.length() : 0;
        Log.i(TAG, "Saved: " + file.getName() + " (" + size / 1024 + " KB)");
        Intent broadcast = new Intent(ACTION_FILE_SAVED);
        broadcast.putExtra("file_path", file.getAbsolutePath());
        sendBroadcast(broadcast);
    }

    private void startForegroundWithNotification() {
        Intent stopIntent = new Intent(this, RecordingService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 0, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notif = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("ones 录音中")
                .setContentText("每小时自动切片保存")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_media_pause, "停止", stopPi)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE))
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, notif);
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "ones 录音", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("录音服务运行通知");
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (sliceThread != null) sliceThread.interrupt();
        stopRecorder();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}