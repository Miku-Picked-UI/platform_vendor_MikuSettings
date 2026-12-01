/*
 * SPDX-FileCopyrightText: 2026 Miku-Picked UI
 * SPDX-License-Identifier: Apache-2.0
 */

package com.miku.exsettings.fragments;

import android.os.Bundle;
import android.provider.Settings;

import androidx.preference.Preference;

import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.miku.exsettings.preferences.CustomSeekBarPreference;

/**
 * Settings > Picked features > Search Pill: iOS 26 search pill above the Launcher3 dock
 * (Settings.Secure picked_search_pill*, read by Launcher3 SearchPillController).
 */
public class PickedSearchPill extends SettingsPreferenceFragment {

    private static final String KEY_OFFSET_Y = "picked_search_pill_offset_y";
    private static final String KEY_RESET = "picked_search_pill_reset";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.picked_search_pill);

        final Preference reset = findPreference(KEY_RESET);
        if (reset != null) {
            reset.setOnPreferenceClickListener(p -> {
                Settings.Secure.putInt(getContentResolver(), KEY_OFFSET_Y, 0);
                final CustomSeekBarPreference seek = findPreference(KEY_OFFSET_Y);
                if (seek != null) seek.refresh(0);
                return true;
            });
        }
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.MIKU;
    }
}
