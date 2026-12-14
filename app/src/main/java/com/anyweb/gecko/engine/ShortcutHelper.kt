package com.anyweb.gecko.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.webapp.WebAppActivity

object ShortcutHelper {

    private const val PREFIX = "webapp-"

    fun shortcutId(appId: Long): String = "$PREFIX$appId"

    fun isPinSupported(context: Context): Boolean =
        ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun requestPin(context: Context, app: WebAppEntity, containerColor: Int) {
        ShortcutManagerCompat.requestPinShortcut(context, buildShortcut(context, app, containerColor), null)
    }

    /** Refreshes label/icon when the app was renamed after pinning. */
    fun update(context: Context, app: WebAppEntity, containerColor: Int) {
        runCatching {
            ShortcutManagerCompat.updateShortcuts(
                context,
                listOf(buildShortcut(context, app, containerColor)),
            )
        }
    }

    /** Pinned shortcuts cannot be deleted outright; disable so they open nothing. */
    fun disable(context: Context, appId: Long, reason: String) {
        runCatching {
            ShortcutManagerCompat.disableShortcuts(context, listOf(shortcutId(appId)), reason)
        }
    }

    fun pinnedShortcutIds(context: Context): Set<String> =
        ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
            .mapTo(mutableSetOf()) { it.id }

    private fun buildShortcut(
        context: Context,
        app: WebAppEntity,
        containerColor: Int,
    ): ShortcutInfoCompat = ShortcutInfoCompat.Builder(context, shortcutId(app.id))
        .setShortLabel(app.name.take(40))
        .setLongLabel(app.name)
        .setIcon(iconFor(app, containerColor))
        .setIntent(WebAppActivity.intent(context, app.id))
        .build()

    private fun iconFor(app: WebAppEntity, containerColor: Int): IconCompat {
        val storedIcon = app.iconPath?.let { path -> BitmapFactory.decodeFile(path) }
        if (storedIcon != null) return IconCompat.createWithBitmap(storedIcon)

        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = containerColor }
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 48f, 48f, background)

        val label = app.name.trim().take(1).uppercase().ifBlank { "?" }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = size * 0.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val baseline = size / 2f - (text.descent() + text.ascent()) / 2f
        canvas.drawText(label, size / 2f, baseline, text)

        return IconCompat.createWithBitmap(bitmap)
    }
}
