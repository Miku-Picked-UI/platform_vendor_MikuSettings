/*
 * SPDX-FileCopyrightText: 2026 Miku-Picked UI
 * SPDX-License-Identifier: Apache-2.0
 */

package com.miku.exsettings.fragments;

import android.os.Bundle;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;

import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.miku.exsettings.preferences.CustomSeekBarPreference;

/**
 * Settings > Picked features > iOS App Motion (iOneUi): ba31k iOS 27 and CPI Genie app open &amp;
 * close spring settings (Settings.Secure picked_ios_app_*, read live by Launcher3 IosAppMotion).
 */
public class PickedIosAppMotion extends SettingsPreferenceFragment {

    private static final Object[][] DEFAULTS = {
        {"picked_ios_app_open_speed", 100},
        {"picked_ios_app_close_speed", 100},
        {"picked_ios_app_damping", 88},
        {"picked_ios_app_droplet", 1},
        {"picked_ios_app_arc", 1},
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.picked_ios_app_motion);

        final Preference reset = findPreference("picked_ios_app_motion_reset");
        if (reset != null) {
            reset.setOnPreferenceClickListener(p -> {
                for (Object[] entry : DEFAULTS) {
                    final String key = (String) entry[0];
                    final int def = (Integer) entry[1];
                    Settings.Secure.putInt(getContentResolver(), key, def);
                    final Preference pref = findPreference(key);
                    if (pref instanceof CustomSeekBarPreference seek) {
                        seek.refresh(def);
                    } else if (pref instanceof TwoStatePreference toggle) {
                        toggle.setChecked(def != 0);
                    }
                }
                return true;
            });
        }
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.MIKU;
    }
}
