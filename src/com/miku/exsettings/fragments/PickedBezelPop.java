/*
 * SPDX-FileCopyrightText: 2026 Miku-Picked UI
 * SPDX-License-Identifier: Apache-2.0
 */

package com.miku.exsettings.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;

import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.miku.exsettings.preferences.CustomSecureDecimalSeekBarPreference;
import com.miku.exsettings.preferences.CustomSeekBarPreference;

/**
 * Settings > Picked features > Bezel Pop: hardware button bezel bulge configuration and live
 * edge previews (Settings.Secure picked_bezel_pop*, read by SystemUI BezelPopController).
 */
public class PickedBezelPop extends SettingsPreferenceFragment {

    private static final String ACTION_PREVIEW = "com.android.systemui.picked.bezelpop.PREVIEW";
    private static final String EXTRA_PREVIEW = "preview";
    private static final String EXTRA_HOLD = "hold";
    private static final int PREVIEW_ALL = -2;

    // key, default, preview button (-1 = none, 0 = up, 1 = down, 2 = side)
    private static final Object[][] DEFAULTS = {
        {"picked_bezel_pop_hide_panel", 1, -1},
        {"picked_bezel_pop_up_on", 1, -1},
        {"picked_bezel_pop_up_edge", 1, 0},
        {"picked_bezel_pop_up_pos", 230, 0},
        {"picked_bezel_pop_up_len", 56, 0},
        {"picked_bezel_pop_down_on", 1, -1},
        {"picked_bezel_pop_down_edge", 1, 1},
        {"picked_bezel_pop_down_pos", 330, 1},
        {"picked_bezel_pop_down_len", 56, 1},
        {"picked_bezel_pop_side_on", 1, -1},
        {"picked_bezel_pop_side_edge", 1, 2},
        {"picked_bezel_pop_side_pos", 460, 2},
        {"picked_bezel_pop_side_len", 80, 2},
        {"picked_bezel_pop_depth", 6, 0},
        {"picked_bezel_pop_round", 200, 0},
        {"picked_bezel_pop_foot", 50, 0},
        {"picked_bezel_pop_bounce", 45, 0},
        {"picked_bezel_pop_speed", 100, 0},
        {"picked_bezel_pop_squeeze", 30, 0},
        {"picked_bezel_pop_linger", 120, 0},
    };

    private static final String[] DECIMAL_POS_KEYS = {
        "picked_bezel_pop_up_pos",
        "picked_bezel_pop_down_pos",
        "picked_bezel_pop_side_pos",
    };

    private final Handler mMainHandler = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.picked_bezel_pop);

        for (String key : DECIMAL_POS_KEYS) {
            final CustomSecureDecimalSeekBarPreference p = findPreference(key);
            if (p != null) p.setDivisor(10);
        }

        for (Object[] entry : DEFAULTS) {
            final String key = (String) entry[0];
            final int previewButton = (Integer) entry[2];
            if (previewButton < 0) continue;
            final Preference pref = findPreference(key);
            if (pref != null) {
                pref.setOnPreferenceChangeListener((p, newValue) -> {
                    mMainHandler.post(() -> sendPreview(previewButton, false));
                    return true;
                });
            }
        }

        final Preference showAll = findPreference("picked_bezel_pop_show_all");
        if (showAll != null) {
            showAll.setOnPreferenceClickListener(p -> {
                sendPreview(PREVIEW_ALL, false);
                return true;
            });
        }

        final Preference reset = findPreference("picked_bezel_pop_reset");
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
                    } else if (pref instanceof ListPreference list) {
                        list.setValue(Integer.toString(def));
                    }
                }
                sendPreview(PREVIEW_ALL, false);
                return true;
            });
        }
    }

    private void sendPreview(int button, boolean hold) {
        final Intent intent = new Intent(ACTION_PREVIEW)
                .setPackage("com.android.systemui")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(EXTRA_PREVIEW, button)
                .putExtra(EXTRA_HOLD, hold);
        getContext().sendBroadcast(intent);
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.MIKU;
    }
}
