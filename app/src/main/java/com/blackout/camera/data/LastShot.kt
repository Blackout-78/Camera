package com.blackout.camera.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore

/** The picture or video shown in the square next to the shutter. */
object LastShot {
    data class Shot(val uri: String, val video: Boolean, val date: Long)

    /** The newest of what you just took and what's already saved. Null: nothing yet, so the square opens Gallery itself. */
    fun pick(session: Shot?, saved: Shot?): Shot? = listOfNotNull(session, saved).maxByOrNull { it.date }

    /**
     * Camera's newest saved photo or video in DCIM/Camera. Without photo access Android only shows
     * an app its own files, so this finds what Camera took, even after it was closed.
     */
    fun newestSaved(context: Context): Shot? {
        fun newest(base: android.net.Uri, video: Boolean): Shot? = runCatching {
            context.contentResolver.query(
                base, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0", arrayOf("DCIM/Camera/%"),
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { c -> if (c.moveToFirst()) Shot(ContentUris.withAppendedId(base, c.getLong(0)).toString(), video, c.getLong(1) * 1000) else null }
        }.getOrNull()
        return pick(newest(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false), newest(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true))
    }
}
