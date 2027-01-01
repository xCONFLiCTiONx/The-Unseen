package com.burrowbound.theunseen

import android.media.AudioManager
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import com.burrowbound.theunseen.game.UnseenGLSurfaceView

class MainActivity : AppCompatActivity() {
    private lateinit var gameView: UnseenGLSurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()
        val debugStartX = intent.getFloatExtra("start_x", -1f)
        val debugVision = intent.getStringExtra("debug_vision") ?: ""
        gameView = UnseenGLSurfaceView(this, debugStartX, debugVision) {
            runOnUiThread {
                gameView.onPause()
                gameView.onHostDestroy()
                finishAndRemoveTask()
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
        setContentView(gameView)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (gameView.handleKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val src = event.source
        if ((src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (src and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
        ) {
            if (gameView.handleGenericMotion(event)) {
                return true
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onPause() {
        super.onPause()
        gameView.onPause()
        gameView.onHostPause()
    }

    override fun onResume() {
        super.onResume()
        gameView.onResume()
        gameView.onHostResume()
    }

    override fun onDestroy() {
        super.onDestroy()
        gameView.onHostDestroy()
    }
}
