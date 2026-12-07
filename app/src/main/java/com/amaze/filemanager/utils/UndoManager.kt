/*
 * Copyright (C) 2014-2026 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.utils

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.amaze.filemanager.R
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.fileoperations.filesystem.OpenMode
import com.amaze.filemanager.filesystem.HybridFile
import com.amaze.filemanager.filesystem.files.MediaConnectionUtils
import com.amaze.filemanager.ui.activities.MainActivity
import com.google.android.material.snackbar.Snackbar
import org.slf4j.LoggerFactory
import java.io.File
import java.lang.ref.WeakReference
import kotlin.concurrent.thread

/**
 * Offers a short-lived "Undo" snackbar after a copy, move or delete of local files. Only the last
 * action can be undone.
 */
object UndoManager {
    private const val UNDO_DURATION_MS = 8000
    private val log = LoggerFactory.getLogger(UndoManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var host = WeakReference<MainActivity>(null)
    private var snackbar: Snackbar? = null

    fun attach(activity: MainActivity) {
        host = WeakReference(activity)
    }

    fun detach(activity: MainActivity) {
        if (host.get() === activity) {
            snackbar?.dismiss()
            snackbar = null
            host = WeakReference(null)
        }
    }

    /** Source/destination path of one item that was moved or copied. */
    data class Transfer(val source: String, val destination: String)

    fun offerUndoDelete(
        context: Context,
        originalPaths: List<String>,
    ) {
        if (originalPaths.isEmpty()) return
        offer(context, R.string.undo_deleted) { restoreFromBin(originalPaths) }
    }

    fun offerUndoMove(
        context: Context,
        transfers: List<Transfer>,
    ) {
        if (transfers.isEmpty()) return
        offer(context, R.string.undo_moved) { moveBack(transfers) }
    }

    fun offerUndoCopy(
        context: Context,
        transfers: List<Transfer>,
    ) {
        if (transfers.isEmpty()) return
        offer(context, R.string.undo_copied) { binCopies(transfers) }
    }

    private fun offer(
        context: Context,
        message: Int,
        undo: () -> Set<String>?,
    ) {
        val appContext = context.applicationContext
        mainHandler.post {
            val activity = host.get() ?: return@post
            snackbar?.dismiss()
            snackbar =
                Snackbar.make(
                    // a CoordinatorLayout parent is what lets the banner be swiped away
                    (activity.getFAB().parent as? CoordinatorLayout)
                        ?: activity.findViewById<View>(android.R.id.content),
                    message,
                    UNDO_DURATION_MS,
                ).setAction(R.string.undo) {
                    thread {
                        val changedFolders = runCatching { undo() }.getOrNull()
                        mainHandler.post {
                            AppConfig.toast(
                                appContext,
                                if (changedFolders != null) R.string.undo_done else R.string.undo_failed,
                            )
                        }
                        changedFolders?.forEach { refresh(appContext, it) }
                    }
                }.also { it.show() }
        }
    }

    private fun refresh(
        context: Context,
        folder: String,
    ) {
        val intent = Intent(MainActivity.KEY_INTENT_LOAD_LIST)
        intent.putExtra(MainActivity.KEY_INTENT_LOAD_LIST_FILE, folder)
        intent.setPackage(context.packageName)
        context.sendBroadcast(intent)
    }

    /** @return folders to refresh, or null if nothing could be undone */
    private fun restoreFromBin(originalPaths: List<String>): Set<String>? {
        val trashBin = AppConfig.getInstance().trashBinInstance ?: return null
        val entries =
            trashBin.listFilesInBin()?.filter { it.path in originalPaths } ?: return null
        if (entries.isEmpty()) return null
        val folders = mutableSetOf<String>()
        trashBin.restore(entries, true) { source, dest ->
            val destFile = File(dest)
            if (destFile.exists()) return@restore false
            destFile.parentFile?.mkdirs()
            val restored = File(source).renameTo(destFile)
            if (restored) {
                destFile.parent?.let { folders.add(it) }
                MediaConnectionUtils.scanFiles(
                    AppConfig.getInstance(),
                    arrayOf(HybridFile(OpenMode.FILE, dest)),
                )
            }
            restored
        }
        return folders.ifEmpty { null }
    }

    private fun moveBack(transfers: List<Transfer>): Set<String>? {
        val folders = mutableSetOf<String>()
        var movedAny = false
        transfers.forEach {
            val source = File(it.source)
            val destination = File(it.destination)
            if (destination.exists() && !source.exists() && destination.renameTo(source)) {
                movedAny = true
                source.parent?.let { parent -> folders.add(parent) }
                destination.parent?.let { parent -> folders.add(parent) }
            } else {
                log.warn("could not move {} back to {}", it.destination, it.source)
            }
        }
        return if (movedAny) folders else null
    }

    /** Copies go to the trash bin instead of being erased, so even this undo is recoverable. */
    private fun binCopies(transfers: List<Transfer>): Set<String>? {
        val folders = mutableSetOf<String>()
        var binnedAny = false
        transfers.forEach {
            val copy = HybridFile(OpenMode.FILE, it.destination)
            if (copy.exists() && copy.canMoveToBin() && copy.moveToBin(AppConfig.getInstance())) {
                binnedAny = true
                File(it.destination).parent?.let { parent -> folders.add(parent) }
            }
        }
        return if (binnedAny) folders else null
    }
}
