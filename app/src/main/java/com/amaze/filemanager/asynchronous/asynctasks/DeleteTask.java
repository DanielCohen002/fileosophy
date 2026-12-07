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

package com.amaze.filemanager.asynchronous.asynctasks;

import static com.amaze.filemanager.ui.activities.MainActivity.TAG_INTENT_FILTER_FAILED_OPS;
import static com.amaze.filemanager.ui.activities.MainActivity.TAG_INTENT_FILTER_GENERAL;

import java.util.ArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.amaze.filemanager.R;
import com.amaze.filemanager.application.AppConfig;
import com.amaze.filemanager.database.CryptHandler;
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException;
import com.amaze.filemanager.fileoperations.filesystem.OpenMode;
import com.amaze.filemanager.filesystem.HybridFile;
import com.amaze.filemanager.filesystem.HybridFileParcelable;
import com.amaze.filemanager.filesystem.SafRootHolder;
import com.amaze.filemanager.filesystem.cloud.CloudUtil;
import com.amaze.filemanager.filesystem.files.CryptUtil;
import com.amaze.filemanager.filesystem.files.FileUtils;
import com.amaze.filemanager.filesystem.files.MediaConnectionUtils;
import com.amaze.filemanager.ui.activities.MainActivity;
import com.amaze.filemanager.ui.fragments.CompressedExplorerFragment;
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants;
import com.amaze.filemanager.ui.notifications.NotificationConstants;
import com.amaze.filemanager.utils.DataUtils;
import com.amaze.filemanager.utils.OTGUtil;
import com.cloudrail.si.interfaces.CloudStorage;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.documentfile.provider.DocumentFile;
import androidx.preference.PreferenceManager;

import com.afollestad.materialdialogs.MaterialDialog;
import com.amaze.filemanager.utils.UndoManager;
import com.amaze.filemanager.ui.activities.superclasses.ThemedActivity;
import com.amaze.filemanager.ui.dialogs.GeneralDialogCreation;
import java.lang.ref.WeakReference;

import jcifs.smb.SmbException;

public class DeleteTask
    extends AsyncTask<ArrayList<HybridFileParcelable>, Integer, AsyncTaskResult<Boolean>> {

  private static final Logger LOG = LoggerFactory.getLogger(DeleteTask.class);

  private ArrayList<HybridFileParcelable> files;
  private final Context applicationContext;
  private final boolean rootMode;
  private CompressedExplorerFragment compressedExplorerFragment;

  private boolean doDeletePermanently;
  private WeakReference<Activity> activityRef = new WeakReference<>(null);
  private MaterialDialog progressDialog;
  private final DataUtils dataUtils = DataUtils.getInstance();

  public DeleteTask(@NonNull Context applicationContext, @NonNull boolean doDeletePermanently) {
    if (applicationContext instanceof Activity) {
      activityRef = new WeakReference<>((Activity) applicationContext);
    }
    this.applicationContext = applicationContext.getApplicationContext();
    this.doDeletePermanently = doDeletePermanently;
    rootMode =
        PreferenceManager.getDefaultSharedPreferences(applicationContext)
            .getBoolean(PreferencesConstants.PREFERENCE_ROOTMODE, false);
  }

  public DeleteTask(
      @NonNull Context applicationContext, CompressedExplorerFragment compressedExplorerFragment) {
    if (applicationContext instanceof Activity) {
      activityRef = new WeakReference<>((Activity) applicationContext);
    }
    this.applicationContext = applicationContext.getApplicationContext();
    this.doDeletePermanently = false;
    rootMode =
        PreferenceManager.getDefaultSharedPreferences(applicationContext)
            .getBoolean(PreferencesConstants.PREFERENCE_ROOTMODE, false);
    this.compressedExplorerFragment = compressedExplorerFragment;
  }

  @Override
  protected void onProgressUpdate(Integer... values) {
    super.onProgressUpdate(values);
    final Activity activity = activityRef.get();
    if (activity == null || activity.isFinishing() || files == null) return;
    if (progressDialog == null) {
      MaterialDialog.Builder builder = new MaterialDialog.Builder(activity);
      if (activity instanceof ThemedActivity) {
        ThemedActivity themed = (ThemedActivity) activity;
        GeneralDialogCreation.applyLeatherStyle(builder, themed.getAppTheme());
        builder
            .theme(themed.getAppTheme().getMaterialDialogTheme())
            .widgetColor(themed.getAccent())
            .negativeColor(themed.getAccent());
      }
      progressDialog =
          builder
              .title(R.string.deleting)
              .progress(false, files.size(), true)
              .negativeText(R.string.cancel)
              .cancelable(false)
              .onNegative((dialog, which) -> cancel(false))
              .show();
    }
    progressDialog.setProgress(values[0]);
  }

  private void dismissProgress() {
    if (progressDialog != null) {
      try {
        progressDialog.dismiss();
      } catch (IllegalArgumentException ignored) {
        // window already gone
      }
      progressDialog = null;
    }
  }

  @Override
  @SafeVarargs
  protected final AsyncTaskResult<Boolean> doInBackground(
      final ArrayList<HybridFileParcelable>... p1) {
    files = p1[0];
    boolean wasDeleted = true;
    if (files.size() == 0) return new AsyncTaskResult<>(true);

    int done = 0;
    for (HybridFileParcelable file : files) {
      if (isCancelled()) break;
      try {
        wasDeleted = doDeleteFile(file);
        if (!wasDeleted) break;
      } catch (Exception e) {
        return new AsyncTaskResult<>(e);
      }

      // delete file from media database (the whole batch is scanned once after the loop)
      if (!file.isSmb() && !file.isSftp()) {
        if (FileUtils.NOMEDIA_FILE.equals(file.getName()))
          MediaConnectionUtils.scanFile(applicationContext, file.getParent(applicationContext));
      }

      // delete file entry from encrypted database
      if (file.getName(applicationContext).endsWith(CryptUtil.CRYPT_EXTENSION)) {
        CryptHandler handler = CryptHandler.INSTANCE;
        handler.clear(file.getPath());
      }

      done++;
      if (files.size() > 1) publishProgress(done);
    }

    if (!files.get(0).isSmb() && !files.get(0).isSftp()) {
      MediaConnectionUtils.scanFiles(
          applicationContext, files.toArray(new HybridFile[files.size()]));
    }

    return new AsyncTaskResult<>(wasDeleted);
  }

  @Override
  public void onPostExecute(AsyncTaskResult<Boolean> result) {
    dismissProgress();

    if (files.size() > 0) {
      String path = files.get(0).getParent(applicationContext);
      Intent intent = new Intent(MainActivity.KEY_INTENT_LOAD_LIST);
      intent.putExtra(MainActivity.KEY_INTENT_LOAD_LIST_FILE, path);
      intent.setPackage(applicationContext.getPackageName());
      applicationContext.sendBroadcast(intent);
    }

    if (result.result == null || !result.result) {
      applicationContext.sendBroadcast(
          new Intent(TAG_INTENT_FILTER_GENERAL)
              .putParcelableArrayListExtra(TAG_INTENT_FILTER_FAILED_OPS, files));
    } else if (compressedExplorerFragment == null) {
      // the undo banner already confirms the delete
      if (!offerUndo()) {
        AppConfig.toast(applicationContext, R.string.done);
      }
    }

    if (compressedExplorerFragment != null) {
      compressedExplorerFragment.files.clear();
    }

    // cancel any processing notification because of cut/paste operation
    NotificationManager notificationManager =
        (NotificationManager) applicationContext.getSystemService(Context.NOTIFICATION_SERVICE);
    notificationManager.cancel(NotificationConstants.COPY_ID);
  }

  /** Offers to bring back the files that really went to the trash bin. */
  private boolean offerUndo() {
    if (doDeletePermanently) return false;
    ArrayList<String> binned = new ArrayList<>();
    for (HybridFileParcelable file : files) {
      if (OpenMode.FILE.equals(file.getMode()) && file.canMoveToBin()) {
        binned.add(file.getPath());
      }
    }
    UndoManager.INSTANCE.offerUndoDelete(applicationContext, binned);
    return !binned.isEmpty();
  }

  @Override
  protected void onCancelled(AsyncTaskResult<Boolean> result) {
    // deleted items are gone, so refresh the list even though the batch was stopped
    if (result != null) {
      onPostExecute(result);
    } else {
      dismissProgress();
    }
  }

  private boolean doDeleteFile(@NonNull HybridFileParcelable file) throws Exception {
    switch (file.getMode()) {
      case OTG:
        DocumentFile documentFile =
            OTGUtil.getDocumentFile(file.getPath(), applicationContext, false);
        return documentFile.delete();
      case DOCUMENT_FILE:
        documentFile =
            OTGUtil.getDocumentFile(
                file.getPath(),
                SafRootHolder.getUriRoot(),
                applicationContext,
                OpenMode.DOCUMENT_FILE,
                false);
        return documentFile.delete();
      case DROPBOX:
      case BOX:
      case GDRIVE:
      case ONEDRIVE:
        CloudStorage cloudStorage = dataUtils.getAccount(file.getMode());
        try {
          cloudStorage.delete(CloudUtil.stripPath(file.getMode(), file.getPath()));
          return true;
        } catch (Exception e) {
          LOG.warn("failed to delete cloud files", e);
          return false;
        }
      default:
        try {
          /* SMB and SFTP (or any remote files that may support in the future) should not be
           * supported by recycle bin. - TranceLove
           */
          if (!doDeletePermanently
              && !OpenMode.SMB.equals(file.getMode())
              && !OpenMode.SFTP.equals(file.getMode())
              && file.canMoveToBin()) {
            return file.moveToBin(applicationContext);
          }
          return file.delete(applicationContext, rootMode);
        } catch (ShellNotRunningException | SmbException e) {
          LOG.warn("failed to delete files", e);
          throw e;
        }
    }
  }
}
