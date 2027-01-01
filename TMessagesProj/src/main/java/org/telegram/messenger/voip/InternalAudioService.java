package org.telegram.messenger.voip;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.IBinder;
import androidx.annotation.Nullable;
import java.nio.ByteBuffer;

public class InternalAudioService extends Service {
    public static MediaProjection mediaProjection;
    public static AudioRecord internalAudioRecord;
    public static volatile boolean isCapturing = false;
    public static final byte[] latestAudioBuffer = new byte[1920];

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannel();
        Notification notification = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification = new Notification.Builder(this, "internal_audio_ch")
                    .setContentTitle("Internal Audio Active")
                    .setContentText("Sending microphone app audio to Voice Chat")
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .build();
        }
        startForeground(9921, notification);

        if (intent != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            int resultCode = intent.getIntExtra("resultCode", -1);
            Intent data = intent.getParcelableExtra("data");
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            if (mpm != null && data != null) {
                mediaProjection = mpm.getMediaProjection(resultCode, data);
                startAudioCapture();
            }
        }
        return START_STICKY;
    }

    private void startAudioCapture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || mediaProjection == null) return;

        AudioPlaybackCaptureConfiguration config = new AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build();

        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(48000)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build();

        internalAudioRecord = new AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(3840)
                .setAudioPlaybackCaptureConfig(config)
                .build();

        internalAudioRecord.startRecording();
        isCapturing = true;

        new Thread(() -> {
            byte[] temp = new byte[1920];
            while (isCapturing && internalAudioRecord != null) {
                int read = internalAudioRecord.read(temp, 0, temp.length);
                if (read > 0) {
                    synchronized (latestAudioBuffer) {
                        System.arraycopy(temp, 0, latestAudioBuffer, 0, read);
                    }
                }
            }
        }).start();
    }

    public static void replaceWithAppAudio(ByteBuffer micBuffer, int length) {
        if (!isCapturing || micBuffer == null) return;
        synchronized (latestAudioBuffer) {
            int copyLen = Math.min(length, latestAudioBuffer.length);
            micBuffer.position(0);
            micBuffer.put(latestAudioBuffer, 0, copyLen);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    "internal_audio_ch", "Internal Audio Capture", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onDestroy() {
        isCapturing = false;
        if (internalAudioRecord != null) {
            internalAudioRecord.stop();
            internalAudioRecord.release();
        }
        if (mediaProjection != null) mediaProjection.stop();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
