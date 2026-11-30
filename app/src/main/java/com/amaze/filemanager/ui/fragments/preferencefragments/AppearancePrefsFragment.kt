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

package com.amaze.filemanager.ui.fragments.preferencefragments

import android.os.Bundle
import androidx.preference.Preference
import com.afollestad.materialdialogs.MaterialDialog
import com.amaze.filemanager.R
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_GRID_COLUMNS
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_GRID_COLUMNS_DEFAULT
import com.amaze.filemanager.ui.theme.AppThemePreference
import java.util.Objects

class AppearancePrefsFragment : BasePrefsFragment() {
    override val title = R.string.appearance

    /**
     * The actual value saved for the preference, to see the localized strings see [R.array.columns]
     */
    private val savedPreferenceValues =
        listOf(
            PREFERENCE_GRID_COLUMNS_DEFAULT,
            "2",
            "3",
            "4",
            "5",
            "6",
        )
    private var currentTheme = 0

    // Themes offered in the dialog (ids of AppThemePreference): Light, Dark, System.
    // Black is now the "Pure black (OLED)" toggle and Daytime is no longer offered.
    private val themeChoiceIds = intArrayOf(0, 1, 4)
    private var gridColumnPref: Preference? = null

    private val onClickTheme =
        Preference.OnPreferenceClickListener {
            val builder = MaterialDialog.Builder(activity)
            val all = resources.getStringArray(R.array.theme)
            builder.items(*themeChoiceIds.map { all[it] }.toTypedArray())
                .itemsCallbackSingleChoice(themeChoiceIds.indexOf(currentTheme)) { dialog, _, which, _ ->
                    val id = themeChoiceIds[which]
                    val editor = activity.prefs.edit()
                    editor.putString(PreferencesConstants.FRAGMENT_THEME, id.toString())
                    editor.apply()

                    activity.utilsProvider.themeManager.setAppThemePreference(
                        AppThemePreference.getTheme(id),
                    )
                    activity.recreate()

                    dialog.dismiss()
                    true
                }
                .title(R.string.theme)
                .build()
                .show()

            true
        }

    private val onClickGridColumn =
        Preference.OnPreferenceClickListener {
            val dialog =
                MaterialDialog.Builder(activity).also { builder ->
                    builder.theme(activity.utilsProvider.appTheme.getMaterialDialogTheme())
                    builder.title(R.string.gridcolumnno)
                    val columnsPreference =
                        activity
                            .prefs
                            .getString(PREFERENCE_GRID_COLUMNS, PREFERENCE_GRID_COLUMNS_DEFAULT)

                    Objects.requireNonNull(columnsPreference)
                    val current =
                        when (columnsPreference) {
                            null -> {
                                PREFERENCE_GRID_COLUMNS_DEFAULT.toInt()
                            }
                            else -> {
                                columnsPreference.toInt() - 1
                            }
                        }

                    builder
                        .items(R.array.columns)
                        .itemsCallbackSingleChoice(current) { dialog, _, which, _ ->
                            val editor = activity.prefs.edit()
                            editor.putString(
                                PREFERENCE_GRID_COLUMNS,
                                savedPreferenceValues[which],
                            )
                            editor.apply()
                            dialog.dismiss()
                            updateGridColumnSummary()
                            true
                        }
                }.build()
            dialog.show()

            true
        }

    private val onClickFollowBatterySaver =
        Preference.OnPreferenceClickListener {
            // recreate the activity since the theme could have changed with this preference change
            activity.recreate()
            true
        }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        setPreferencesFromResource(R.xml.appearance_prefs, rootKey)

        val themePref = findPreference<Preference>(PreferencesConstants.FRAGMENT_THEME)
        val themes = resources.getStringArray(R.array.theme)
        currentTheme =
            activity
                .prefs
                .getString(PreferencesConstants.FRAGMENT_THEME, "4")!!
                .toInt()

        if (currentTheme == AppThemePreference.BLACK_INDEX) {
            // the old "Black" theme is now Dark plus the pure black toggle
            currentTheme = AppThemePreference.DARK_INDEX
            activity.prefs.edit()
                .putString(PreferencesConstants.FRAGMENT_THEME, currentTheme.toString())
                .putBoolean(PreferencesConstants.PREFERENCE_AMOLED_BLACK, true)
                .apply()
            activity.utilsProvider.themeManager.setAppThemePreference(
                AppThemePreference.getTheme(currentTheme),
            )
            findPreference<androidx.preference.CheckBoxPreference>(
                PreferencesConstants.PREFERENCE_AMOLED_BLACK,
            )?.isChecked = true
        }

        themePref?.summary = themes[currentTheme]

        findPreference<Preference>(PreferencesConstants.PREFERENCE_SHOW_DIVIDERS)
            ?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                // redraw this screen's own divider lines right away
                listView.invalidate()
                true
            }

        findPreference<Preference>(PreferencesConstants.PREFERENCE_AMOLED_BLACK)
            ?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                // the theme changes with this preference, so rebuild the activity
                activity.recreate()
                true
            }
        themePref?.onPreferenceClickListener = onClickTheme

        val batterySaverPref =
            findPreference<Preference>(
                PreferencesConstants.FRAGMENT_FOLLOW_BATTERY_SAVER,
            )

        val currentThemeEnum = AppThemePreference.getTheme(currentTheme)
        batterySaverPref?.isVisible = currentThemeEnum.canBeLight
        batterySaverPref?.onPreferenceClickListener = onClickFollowBatterySaver

        findPreference<Preference>(PreferencesConstants.PREFERENCE_COLORED_NAVIGATION)
            ?.let {
                it.isEnabled = true
                it.onPreferenceClickListener =
                    Preference.OnPreferenceClickListener {
                        activity.invalidateNavBar()

                        true
                    }
            }

        findPreference<Preference>(
            PreferencesConstants.PREFERENCE_SELECT_COLOR_CONFIG,
        )?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                activity.pushFragment(ColorPrefsFragment())

                true
            }

        gridColumnPref = findPreference(PREFERENCE_GRID_COLUMNS)
        updateGridColumnSummary()
        gridColumnPref?.onPreferenceClickListener = onClickGridColumn
    }

    private fun updateGridColumnSummary() {
        val preferenceColumns =
            activity.prefs.getString(
                PREFERENCE_GRID_COLUMNS,
                PREFERENCE_GRID_COLUMNS_DEFAULT,
            )
        gridColumnPref?.summary = preferenceColumns
    }
}
