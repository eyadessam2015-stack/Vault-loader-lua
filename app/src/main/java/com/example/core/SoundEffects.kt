package com.example.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.R

enum class VaultSfx {
    TAP,
    DOWNLOAD_OK,
    UPLOAD_OK,
    ENCRYPT,
    ERROR
}

class SoundEffects(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)
    var isEnabled: Boolean
        get() = prefs.getBoolean("sound_enabled", true)
        set(value) = prefs.edit().putBoolean("sound_enabled", value).apply()

    private val soundPool: SoundPool
    private val soundIds = mutableMapOf<VaultSfx, Int>()

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attrs)
            .build()

        val appCtx = context.applicationContext
        soundIds[VaultSfx.TAP] = soundPool.load(appCtx, R.raw.sfx_tap, 1)
        soundIds[VaultSfx.DOWNLOAD_OK] = soundPool.load(appCtx, R.raw.sfx_download_ok, 1)
        soundIds[VaultSfx.UPLOAD_OK] = soundPool.load(appCtx, R.raw.sfx_upload_ok, 1)
        soundIds[VaultSfx.ENCRYPT] = soundPool.load(appCtx, R.raw.sfx_encrypt, 1)
        soundIds[VaultSfx.ERROR] = soundPool.load(appCtx, R.raw.sfx_error, 1)
    }

    fun play(sfx: VaultSfx) {
        if (!isEnabled) return
        val id = soundIds[sfx] ?: return
        val volume = if (sfx == VaultSfx.TAP) 0.5f else 0.85f
        soundPool.play(id, volume, volume, 1, 0, 1.0f)
    }

    fun release() {
        soundPool.release()
    }
}
