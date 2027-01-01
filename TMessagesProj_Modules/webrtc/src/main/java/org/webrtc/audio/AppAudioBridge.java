package org.webrtc.audio;

import java.nio.ByteBuffer;

public class AppAudioBridge {
    public static volatile boolean isCapturing = false;
    public static final byte[] latestAudioBuffer = new byte[1920];

    public static void updateAudio(byte[] data, int length) {
        synchronized (latestAudioBuffer) {
            int len = Math.min(length, latestAudioBuffer.length);
            System.arraycopy(data, 0, latestAudioBuffer, 0, len);
        }
    }

    public static void replaceWithAppAudio(ByteBuffer micBuffer, int length) {
        if (!isCapturing || micBuffer == null) return;
        synchronized (latestAudioBuffer) {
            int copyLen = Math.min(length, latestAudioBuffer.length);
            micBuffer.position(0);
            micBuffer.put(latestAudioBuffer, 0, copyLen);
        }
    }
}
