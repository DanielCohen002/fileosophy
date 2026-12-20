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

package com.amaze.filemanager.ui.views.appbar;

import static com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_CHANGEPATHS;

import java.util.ArrayList;
import java.util.Objects;

import com.amaze.filemanager.R;
import com.amaze.filemanager.fileoperations.filesystem.OpenMode;
import com.amaze.filemanager.filesystem.HybridFile;
import com.amaze.filemanager.filesystem.files.FileUtils;
import com.amaze.filemanager.ui.activities.MainActivity;
import com.amaze.filemanager.ui.dialogs.GeneralDialogCreation;
import com.amaze.filemanager.ui.fragments.CompressedExplorerFragment;
import com.amaze.filemanager.ui.fragments.MainFragment;
import com.amaze.filemanager.ui.fragments.TabFragment;
import com.amaze.filemanager.utils.BottomBarButtonPath;
import com.amaze.filemanager.utils.MainActivityHelper;
import com.amaze.filemanager.utils.Utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.CountDownTimer;
import android.os.Environment;
import android.os.Handler;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.fragment.app.Fragment;

/**
 * layout_appbar.xml contains the layout for AppBar and BottomBar
 *
 * <p>BottomBar, it lays under the toolbar, used to show data of what is being displayed in the
 * MainFragment, for example directory, folder and file amounts, etc.
 *
 * @author Emmanuel on 2/8/2017, at 23:31.
 */
public class BottomBar implements View.OnTouchListener {
  private static final int PATH_ANIM_START_DELAY = 0;
  private static final int PATH_ANIM_END_DELAY = 0;

  private MainActivity mainActivity;
  private AppBar appbar;
  private String newPath;
  private String builtButtonsKey;

  private FrameLayout frame;
  private LinearLayout pathLayout;
  private LinearLayout buttons;
  private HorizontalScrollView scroll, pathScroll;
  private AppCompatTextView pathText, fullPathText, fullPathAnim;

  private LinearLayout.LayoutParams buttonParams;
  private AppCompatImageButton buttonRoot;
  private AppCompatImageButton buttonStorage;
  private ArrayList<AppCompatImageView> arrowButtons = new ArrayList<>();
  private int lastUsedArrowButton = 0;
  private ArrayList<AppCompatButton> folderButtons = new ArrayList<>();
  private int lastUsedFolderButton = 0;
  private Drawable arrow;

  private CountDownTimer timer;
  private GestureDetector gestureDetector;

  public BottomBar(AppBar appbar, MainActivity a) {
    mainActivity = a;
    this.appbar = appbar;

    frame = a.findViewById(R.id.buttonbarframe);

    scroll = a.findViewById(R.id.scroll);
    buttons = a.findViewById(R.id.buttons);

    pathLayout = a.findViewById(R.id.pathbar);
    pathScroll = a.findViewById(R.id.scroll1);
    fullPathText = a.findViewById(R.id.fullpath);
    fullPathAnim = a.findViewById(R.id.fullpath_anim);

    pathText = a.findViewById(R.id.pathname);

    scroll.setSmoothScrollingEnabled(true);
    pathScroll.setSmoothScrollingEnabled(true);

    pathScroll.setOnKeyListener(
        (v, keyCode, event) -> {
          if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN) {
              mainActivity.findViewById(R.id.content_frame).requestFocus();
            } else if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT) {
              mainActivity.getDrawer().getDonateImageView().requestFocus();
            } else if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
              mainActivity.onBackPressed();
            } else {
              return false;
            }
          }
          return true;
        });

    buttonParams =
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    buttonParams.gravity = Gravity.CENTER_VERTICAL;

    buttonRoot = new AppCompatImageButton(a);
    buttonRoot.setBackgroundColor(Color.TRANSPARENT);
    buttonRoot.setLayoutParams(buttonParams);
    buttonRoot.setPadding(dp(a, 8), 0, dp(a, 8), 0);

    buttonStorage = new AppCompatImageButton(a);
    buttonStorage.setImageDrawable(
        a.getResources().getDrawable(R.drawable.ic_sd_storage_white_24dp));
    buttonStorage.setBackgroundColor(Color.TRANSPARENT);
    buttonStorage.setLayoutParams(buttonParams);
    buttonStorage.setPadding(dp(a, 8), 0, dp(a, 8), 0);

    arrow = mainActivity.getResources().getDrawable(R.drawable.ic_keyboard_arrow_right_white_24dp);

    timer =
        new CountDownTimer(5000, 1000) {
          @Override
          public void onTick(long l) {}

          @Override
          public void onFinish() {
            // the folder buttons stay up so one tap navigates; no revert to the plain path text
          }
        };

    gestureDetector =
        new GestureDetector(
            a.getApplicationContext(),
            new GestureDetector.SimpleOnGestureListener() {
              @Override
              public boolean onDown(MotionEvent e) {
                return true;
              }

              @Override
              public boolean onSingleTapConfirmed(MotionEvent e) {
                Fragment fragmentAtFrame = mainActivity.getFragmentAtFrame();
                if (fragmentAtFrame instanceof TabFragment) {
                  final MainFragment mainFragment = mainActivity.getCurrentMainFragment();
                  Objects.requireNonNull(mainFragment);
                  if (mainFragment.getMainFragmentViewModel() != null
                      && OpenMode.CUSTOM != mainFragment.getMainFragmentViewModel().getOpenMode()
                      && OpenMode.TRASH_BIN
                          != mainFragment.getMainFragmentViewModel().getOpenMode()) {
                    FileUtils.crossfade(buttons, pathLayout);
                    timer.cancel();
                    timer.start();
                    showButtons(mainFragment);
                  }
                } else if (fragmentAtFrame instanceof CompressedExplorerFragment) {
                  FileUtils.crossfade(buttons, pathLayout);
                  timer.cancel();
                  timer.start();
                  showButtons((BottomBarButtonPath) fragmentAtFrame);
                }
                return false;
              }

              @Override
              public void onLongPress(MotionEvent e) {
                final MainFragment mainFragment = mainActivity.getCurrentMainFragment();
                if (mainActivity.getBoolean(PREFERENCE_CHANGEPATHS)
                    && (mainFragment != null && mainFragment.getMainFragmentViewModel() != null
                        || buttons.getVisibility() == View.VISIBLE)) {
                  GeneralDialogCreation.showChangePathsDialog(
                      mainActivity, mainActivity.getPrefs());
                }
              }
            });
  }

  public void
      setClickListener() { // TODO: 15/8/2017 this is a horrible hack, if you see this, correct it
    frame.setOnTouchListener(this);
    scroll.setOnTouchListener(this);
    buttons.setOnTouchListener(this);
    pathLayout.setOnTouchListener(this);
    pathScroll.setOnTouchListener(this);
    fullPathText.setOnTouchListener(this);
    pathText.setOnTouchListener(this);
    scroll.setOnTouchListener(this);
    pathScroll.setOnTouchListener(this);
  }

  public void resetClickListener() {
    frame.setOnTouchListener(null);
  }

  private static int dp(MainActivity a, int v) {
    return (int) (v * a.getResources().getDisplayMetrics().density);
  }

  public void setPathText(String text) {
    pathText.setText(text);
  }

  public void setFullPathText(String text) {
    fullPathText.setText(text);
  }

  public String getFullPathText() {
    return fullPathText.getText().toString();
  }

  public boolean areButtonsShowing() {
    return buttons.getVisibility() == View.VISIBLE;
  }

  public void showButtons(final BottomBarButtonPath buttonPathInterface) {
    final String path = buttonPathInterface.getPath();
    if (buttons.getVisibility() == View.VISIBLE) {
      // Rebuilding identical buttons mid-touch swallows the tap, which happens a lot while a
      // folder is still loading, so leave them alone when nothing changed
      final String key = path + "|" + buttonPathInterface.getRootDrawable();
      if (key.equals(builtButtonsKey) && buttons.getChildCount() > 0) {
        timer.cancel();
        timer.start();
        return;
      }
      builtButtonsKey = key;
      lastUsedArrowButton = 0;
      lastUsedFolderButton = 0;
      buttons.removeAllViews();
      buttons.setMinimumHeight(
          Math.max(
              Math.max(pathLayout.getHeight(), frame.getHeight()),
              (int) (52 * mainActivity.getResources().getDisplayMetrics().density)));

      buttonRoot.setImageDrawable(
          mainActivity.getResources().getDrawable(buttonPathInterface.getRootDrawable()));

      String[] names = FileUtils.getFolderNamesInPath(path);
      final String[] paths = FileUtils.getPathsInPath(path);
      View view = new View(mainActivity);
      LinearLayout.LayoutParams params1 =
          new LinearLayout.LayoutParams(
              dp(mainActivity, 8), LinearLayout.LayoutParams.WRAP_CONTENT);
      view.setLayoutParams(params1);
      buttons.addView(view);

      // start the bar at the storage ("Home") instead of listing /storage/emulated
      int firstShown = 0;
      for (int i = 1; i < paths.length; i++) {
        if (FileUtils.isStorage(paths[i])) {
          firstShown = i;
          break;
        }
      }

      for (int i = firstShown; i < names.length; i++) {
        final int k = i;
        if (i == 0) {
          buttonRoot.setOnClickListener(
              p1 -> {
                if (paths.length != 0) {
                  buttonPathInterface.changePath(paths[k]);
                  timer.cancel();
                  timer.start();
                }
              });
          buttons.addView(buttonRoot);
        } else if (FileUtils.isStorage(paths[i])) {
          final String internal = Environment.getExternalStorageDirectory().getAbsolutePath();
          buttonStorage.setImageResource(
              paths[i].equals(internal)
                  ? R.drawable.ic_home_white_24dp
                  : R.drawable.ic_sd_storage_white_24dp);
          buttonStorage.setOnClickListener(
              p1 -> {
                buttonPathInterface.changePath(paths[k]);
                timer.cancel();
                timer.start();
              });
          buttons.addView(buttonStorage);
        } else {
          AppCompatButton button = createFolderButton(names[i]);
          button.setOnClickListener(
              p1 -> {
                buttonPathInterface.changePath(paths[k]);
                timer.cancel();
                timer.start();
              });
          buttons.addView(button);
        }

        if (names.length - i != 1) {
          buttons.addView(createArrow());
        }
      }

      scroll.post(
          () -> {
            sendScroll(scroll);
            sendScroll(pathScroll);
          });

      if (buttons.getVisibility() == View.VISIBLE) {
        timer.cancel();
        timer.start();
      }
    }
  }

  private String replaceInternalStorageWithHome(String path) {
    final String internal = Environment.getExternalStorageDirectory().getAbsolutePath();
    if (path.equals(internal) || path.startsWith(internal + "/")) {
      return mainActivity.getString(R.string.home) + path.substring(internal.length());
    }
    return path;
  }

  public FrameLayout getPathLayout() {
    return this.frame;
  }

  private AppCompatImageView createArrow() {
    AppCompatImageView buttonArrow;

    if (lastUsedArrowButton >= arrowButtons.size()) {
      buttonArrow = new AppCompatImageView(mainActivity);
      buttonArrow.setImageDrawable(arrow);
      buttonArrow.setLayoutParams(buttonParams);
      buttonArrow.setPadding(0, 0, 0, 0);
      arrowButtons.add(buttonArrow);
    } else {
      buttonArrow = arrowButtons.get(lastUsedArrowButton);
    }

    lastUsedArrowButton++;

    return buttonArrow;
  }

  private AppCompatButton createFolderButton(String text) {
    AppCompatButton button;

    if (lastUsedFolderButton >= folderButtons.size()) {
      button = new AppCompatButton(mainActivity);
      button.setTextColor(Utils.getColor(mainActivity, android.R.color.white));
      button.setTextSize(13);
      button.setMinWidth(0);
      button.setMinimumWidth(0);
      button.setMinHeight(0);
      button.setMinimumHeight(0);
      final int pad = (int) (6 * mainActivity.getResources().getDisplayMetrics().density);
      button.setPadding(pad, 0, pad, 0);
      button.setLayoutParams(buttonParams);
      button.setBackgroundResource(0);
      folderButtons.add(button);
    } else {
      button = folderButtons.get(lastUsedFolderButton);
    }

    button.setText(text);

    lastUsedFolderButton++;

    return button;
  }

  public void setBackgroundColor(@ColorInt int color) {
    frame.setBackgroundColor(color);
  }

  public void setVisibility(int visibility) {
    frame.setVisibility(visibility);
  }

  public void updatePath(
      @NonNull final String news,
      OpenMode openmode,
      int folderCount,
      int fileCount,
      BottomBarButtonPath buttonPathInterface) {

    if (news.length() == 0) return;

    MainActivityHelper mainActivityHelper = mainActivity.mainActivityHelper;

    switch (openmode) {
      case SFTP:
      case SMB:
      case FTP:
        newPath = HybridFile.parseAndFormatUriForDisplay(news);
        break;
      case OTG:
        newPath = mainActivityHelper.parseOTGPath(news);
        break;
      case CUSTOM:
      case TRASH_BIN:
        newPath = mainActivityHelper.getIntegralNames(news);
        break;
      case DROPBOX:
      case BOX:
      case ONEDRIVE:
      case GDRIVE:
        newPath = mainActivityHelper.parseCloudPath(openmode, news);
        break;
      default:
        newPath = replaceInternalStorageWithHome(news);
    }

    pathText.setText(mainActivity.getString(R.string.folderfilecount, folderCount, fileCount));

    final String oldPath = fullPathText.getText().toString();

    // Folder buttons are the default view so navigating takes a single tap. Trash bin and custom
    // locations have no folder hierarchy, so they keep the plain path text.
    final boolean navigable = openmode != OpenMode.CUSTOM && openmode != OpenMode.TRASH_BIN;
    if (navigable && !areButtonsShowing()) {
      buttons.animate().cancel();
      pathLayout.animate().cancel();
      buttons.setAlpha(1f);
      buttons.setVisibility(View.VISIBLE);
      pathLayout.setVisibility(View.GONE);
      showButtons(buttonPathInterface);
    } else if (!navigable && areButtonsShowing()) {
      buttons.animate().cancel();
      pathLayout.animate().cancel();
      pathLayout.setAlpha(1f);
      pathLayout.setVisibility(View.VISIBLE);
      buttons.setVisibility(View.GONE);
      builtButtonsKey = null;
      // the bar was sized for the folder buttons, remeasure so the count line is not clipped
      frame.requestLayout();
      frame.post(() -> frame.getParent().requestLayout());
    }

    if (oldPath.equals(newPath)) return;

    if (!areButtonsShowing()) {
      final Animation slideIn = AnimationUtils.loadAnimation(mainActivity, R.anim.slide_in);
      Animation slideOut = AnimationUtils.loadAnimation(mainActivity, R.anim.slide_out);

      if (newPath.length() > oldPath.length()
          && newPath.contains(oldPath)
          && oldPath.length() != 0) {
        // navigate forward
        fullPathAnim.setAnimation(slideIn);
        fullPathAnim
            .animate()
            .setListener(
                new AnimatorListenerAdapter() {
                  @Override
                  public void onAnimationEnd(Animator animation) {
                    super.onAnimationEnd(animation);
                    new Handler()
                        .postDelayed(
                            () -> {
                              fullPathAnim.setVisibility(View.GONE);
                              fullPathText.setText(newPath);
                            },
                            PATH_ANIM_END_DELAY);
                  }

                  @Override
                  public void onAnimationStart(Animator animation) {
                    super.onAnimationStart(animation);
                    fullPathAnim.setVisibility(View.VISIBLE);
                    fullPathAnim.setText(Utils.differenceStrings(oldPath, newPath));
                    // fullPathText.setText(oldPath);

                    scroll.post(() -> pathScroll.fullScroll(View.FOCUS_RIGHT));
                  }

                  @Override
                  public void onAnimationCancel(Animator animation) {
                    super.onAnimationCancel(animation);
                    // onAnimationEnd(animation);
                  }
                })
            .setStartDelay(PATH_ANIM_START_DELAY)
            .start();
      } else if (newPath.length() < oldPath.length() && oldPath.contains(newPath)) {
        // navigate backwards
        fullPathAnim.setAnimation(slideOut);
        fullPathAnim
            .animate()
            .setListener(
                new AnimatorListenerAdapter() {
                  @Override
                  public void onAnimationEnd(Animator animation) {
                    super.onAnimationEnd(animation);
                    fullPathAnim.setVisibility(View.GONE);
                    fullPathText.setText(newPath);

                    scroll.post(() -> pathScroll.fullScroll(View.FOCUS_RIGHT));
                  }

                  @Override
                  public void onAnimationStart(Animator animation) {
                    super.onAnimationStart(animation);
                    fullPathAnim.setVisibility(View.VISIBLE);
                    fullPathAnim.setText(Utils.differenceStrings(newPath, oldPath));
                    fullPathText.setText(newPath);

                    scroll.post(() -> pathScroll.fullScroll(View.FOCUS_LEFT));
                  }
                })
            .setStartDelay(PATH_ANIM_START_DELAY)
            .start();
      } else if (oldPath.isEmpty()) {
        // case when app starts
        fullPathAnim.setAnimation(slideIn);
        fullPathAnim.setText(newPath);
        fullPathAnim
            .animate()
            .setListener(
                new AnimatorListenerAdapter() {
                  @Override
                  public void onAnimationStart(Animator animation) {
                    super.onAnimationStart(animation);
                    fullPathAnim.setVisibility(View.VISIBLE);
                    fullPathText.setText("");
                    scroll.post(() -> pathScroll.fullScroll(View.FOCUS_RIGHT));
                  }

                  @Override
                  public void onAnimationEnd(Animator animation) {
                    super.onAnimationEnd(animation);
                    new Handler()
                        .postDelayed(
                            () -> {
                              fullPathAnim.setVisibility(View.GONE);
                              fullPathText.setText(newPath);
                            },
                            PATH_ANIM_END_DELAY);
                  }

                  @Override
                  public void onAnimationCancel(Animator animation) {
                    super.onAnimationCancel(animation);
                    // onAnimationEnd(animation);
                  }
                })
            .setStartDelay(PATH_ANIM_START_DELAY)
            .start();
      } else {
        // completely different path
        // first slide out of old path followed by slide in of new path
        fullPathAnim.setAnimation(slideOut);
        fullPathAnim
            .animate()
            .setListener(
                new AnimatorListenerAdapter() {
                  @Override
                  public void onAnimationStart(Animator animator) {
                    super.onAnimationStart(animator);
                    fullPathAnim.setVisibility(View.VISIBLE);
                    fullPathAnim.setText(oldPath);
                    fullPathText.setText("");

                    scroll.post(() -> pathScroll.fullScroll(View.FOCUS_LEFT));
                  }

                  @Override
                  public void onAnimationEnd(Animator animator) {
                    super.onAnimationEnd(animator);

                    // fullPathAnim.setVisibility(View.GONE);
                    fullPathAnim.setText(newPath);
                    fullPathText.setText("");
                    fullPathAnim.setAnimation(slideIn);

                    fullPathAnim
                        .animate()
                        .setListener(
                            new AnimatorListenerAdapter() {
                              @Override
                              public void onAnimationEnd(Animator animation) {
                                super.onAnimationEnd(animation);
                                new Handler()
                                    .postDelayed(
                                        () -> {
                                          fullPathAnim.setVisibility(View.GONE);
                                          fullPathText.setText(newPath);
                                        },
                                        PATH_ANIM_END_DELAY);
                              }

                              @Override
                              public void onAnimationStart(Animator animation) {
                                super.onAnimationStart(animation);
                                // we should not be having anything here in path bar
                                fullPathAnim.setVisibility(View.VISIBLE);
                                fullPathText.setText("");
                                scroll.post(() -> pathScroll.fullScroll(View.FOCUS_RIGHT));
                              }
                            })
                        .start();
                  }

                  @Override
                  public void onAnimationCancel(Animator animation) {
                    super.onAnimationCancel(animation);
                    // onAnimationEnd(animation);
                  }
                })
            .setStartDelay(PATH_ANIM_START_DELAY)
            .start();
      }
    } else {
      showButtons(buttonPathInterface);
      fullPathText.setText(newPath);
    }
  }

  private void sendScroll(final HorizontalScrollView scrollView) {
    new Handler().postDelayed(() -> scrollView.fullScroll(View.FOCUS_RIGHT), 100);
  }

  @Override
  public boolean onTouch(View v, MotionEvent event) {
    return gestureDetector.onTouchEvent(event);
  }
}
