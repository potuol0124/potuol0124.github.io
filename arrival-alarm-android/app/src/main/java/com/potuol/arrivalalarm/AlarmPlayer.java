package com.potuol.arrivalalarm;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** 알람/미리듣기 소리 재생. 소리 파일은 res/raw 의 wav (웹 미리보기와 같은 소리). */
final class AlarmPlayer {
    private static MediaPlayer player;
    private static Vibrator vibrator;

    static int resFor(String id) {
        switch (id == null ? "" : id) {
            case "beep": return R.raw.beep;
            case "chime": return R.raw.chime;
            case "marimba": return R.raw.marimba;
            case "siren": return R.raw.siren;
            default: return R.raw.bell;
        }
    }

    static synchronized void play(Context ctx, String id, float vol, boolean loop, boolean alarmStream) {
        stopSound();
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(alarmStream ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            try (AssetFileDescriptor fd = ctx.getResources().openRawResourceFd(resFor(id))) {
                mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            }
            mp.setLooping(loop);
            float v = Math.max(0.05f, Math.min(1f, vol));
            mp.setVolume(v, v);
            mp.setOnCompletionListener(m -> { if (!loop) { m.release(); if (player == m) player = null; } });
            mp.prepare();
            mp.start();
            player = mp;
        } catch (Exception ignored) { }
    }

    static synchronized void vibrate(Context ctx, boolean repeat) {
        try {
            vibrator = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) return;
            long[] pattern = {0, 500, 300, 500, 300, 500, 900};
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, repeat ? 0 : -1));
        } catch (Exception ignored) { }
    }

    static synchronized void stopSound() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            try { player.release(); } catch (Exception ignored) { }
            player = null;
        }
    }

    static synchronized void stopAll() {
        stopSound();
        if (vibrator != null) { try { vibrator.cancel(); } catch (Exception ignored) { } }
    }
}
