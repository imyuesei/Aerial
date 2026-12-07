package com.aerial.game;

import android.app.Activity;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import com.aerial.game.core.Game;

/** Native host: a full-screen game surface plus the audio stream. No web view. */
public class MainActivity extends Activity {
    private GameView view;
    private AudioOut audio;
    private Game game;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 28) w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        final SharedPreferences prefs = getSharedPreferences("aerial", MODE_PRIVATE);
        game = new Game(new Game.Store() {
            @Override public int getInt(String key, int def) { return prefs.getInt(key, def); }
            @Override public void putInt(String key, int v) { prefs.edit().putInt(key, v).apply(); }
        }, AudioOut.nativeRate(this));
        view = new GameView(this, game);
        setContentView(view);
        audio = new AudioOut(this, game.sfx.S);
        immersive();
    }

    @SuppressWarnings("deprecation")
    private void immersive() {
        view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    @Override protected void onResume() {
        super.onResume();
        view.onResume();
        audio.start();
    }

    @Override protected void onPause() {
        view.onPause();
        audio.stop();
        super.onPause();
    }

    @Override protected void onDestroy() {
        view.onDestroy();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        // pause / resume a running game, close the menu; otherwise leave
        boolean handled = game.mode == Game.PLAY || game.paused;
        if (handled) view.runOnGame(game::back);
        else super.onBackPressed();
    }
}
