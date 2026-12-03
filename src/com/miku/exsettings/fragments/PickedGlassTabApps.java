/*
 * SPDX-FileCopyrightText: 2026 Miku-Picked UI
 * SPDX-License-Identifier: Apache-2.0
 */

package com.miku.exsettings.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.preference.ListPreference;
import androidx.preference.PreferenceScreen;

import com.android.internal.logging.nano.MetricsProto;
import com.android.internal.penguin.glass.LiquidButtons;
import com.android.internal.penguin.glass.LiquidTabBars;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Per-app control for Liquid Glass tab bars in apps:
 * <ul>
 *   <li>{@code auto}: standard smart detection (default for regular apps)</li>
 *   <li>{@code force}: aggressive structural bottom-bar hook + floating glass capsule for apps
 *       with custom/obfuscated bars (stored in {@link LiquidTabBars#SETTING_FORCED})</li>
 *   <li>{@code off}: completely excluded from both {@link LiquidTabBars} and {@link LiquidButtons}
 *       (default for protected banking apps like OTP Bank)</li>
 * </ul>
 */
public class PickedGlassTabApps extends SettingsPreferenceFragment {

    private static final String MODE_AUTO = "auto";
    private static final String MODE_FORCE = "force";
    private static final String MODE_OFF = "off";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Context context = getPrefContext();
        final PreferenceScreen screen =
                getPreferenceManager().createPreferenceScreen(context);
        screen.setTitle(R.string.picked_glass_tab_apps_title);
        setPreferenceScreen(screen);

        final Set<String> forced = readSet(LiquidTabBars.SETTING_FORCED);
        final Set<String> excluded = readSet(LiquidTabBars.SETTING_EXCLUDED);

        final CharSequence[] entries = new CharSequence[] {
                getString(R.string.picked_glass_tab_app_mode_auto),
                getString(R.string.picked_glass_tab_app_mode_force),
                getString(R.string.picked_glass_tab_app_mode_off),
        };
        final CharSequence[] values = new CharSequence[] {
                MODE_AUTO, MODE_FORCE, MODE_OFF,
        };

        final PackageManager pm = context.getPackageManager();
        final Intent launcher = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER);
        final List<ResolveInfo> activities = pm.queryIntentActivities(launcher, 0);

        final List<ResolveInfo> apps = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        for (ResolveInfo info : activities) {
            if (info.activityInfo != null && seen.add(info.activityInfo.packageName)) {
                apps.add(info);
            }
        }
        final Collator collator = Collator.getInstance();
        apps.sort((a, b) -> collator.compare(
                String.valueOf(a.loadLabel(pm)), String.valueOf(b.loadLabel(pm))));

        for (ResolveInfo info : apps) {
            final String pkg = info.activityInfo.packageName;
            final boolean isProtected = LiquidTabBars.isProtectedApp(pkg);
            final String currentMode;
            if (excluded.contains(pkg)) {
                currentMode = MODE_OFF;
            } else if (forced.contains(pkg)) {
                currentMode = MODE_FORCE;
            } else if (isProtected) {
                currentMode = MODE_OFF;
            } else {
                currentMode = MODE_AUTO;
            }

            final ListPreference pref = new ListPreference(context);
            pref.setKey(pkg);
            pref.setPersistent(false);
            pref.setTitle(info.loadLabel(pm));
            pref.setDialogTitle(info.loadLabel(pm));
            pref.setIcon(info.loadIcon(pm));
            pref.setEntries(entries);
            pref.setEntryValues(values);
            pref.setValue(currentMode);
            pref.setSummary(summaryFor(pkg, currentMode, isProtected));
            pref.setOnPreferenceChangeListener((p, newValue) -> {
                final String rawMode = String.valueOf(newValue);
                final String effectiveMode =
                        (isProtected && MODE_AUTO.equals(rawMode)) ? MODE_OFF : rawMode;
                applyMode(pkg, effectiveMode, isProtected);
                pref.setValue(effectiveMode);
                pref.setSummary(summaryFor(pkg, effectiveMode, isProtected));
                return false;
            });
            screen.addPreference(pref);
        }
    }

    private CharSequence summaryFor(String pkg, String mode, boolean isProtected) {
        final int labelRes;
        if (MODE_FORCE.equals(mode)) {
            labelRes = R.string.picked_glass_tab_app_summary_force;
        } else if (MODE_OFF.equals(mode)) {
            labelRes = isProtected
                    ? R.string.picked_glass_tab_app_summary_protected
                    : R.string.picked_glass_tab_app_summary_off;
        } else {
            labelRes = R.string.picked_glass_tab_app_summary_auto;
        }
        return pkg + " \u2022 " + getString(labelRes);
    }

    private void applyMode(String pkg, String mode, boolean isProtected) {
        final Set<String> forced = readSet(LiquidTabBars.SETTING_FORCED);
        final Set<String> excludedTabs = readSet(LiquidTabBars.SETTING_EXCLUDED);
        final Set<String> excludedButtons = readSet(LiquidButtons.SETTING_EXCLUDED);

        forced.remove(pkg);
        excludedTabs.remove(pkg);
        excludedButtons.remove(pkg);

        if (MODE_FORCE.equals(mode)) {
            forced.add(pkg);
        } else if (MODE_OFF.equals(mode)) {
            if (!isProtected) {
                excludedTabs.add(pkg);
                excludedButtons.add(pkg);
            }
        } else if (isProtected) {
            // Protected banking apps stay skipped in Auto unless explicitly forced.
            excludedTabs.add(pkg);
            excludedButtons.add(pkg);
        }

        writeSet(LiquidTabBars.SETTING_FORCED, forced);
        writeSet(LiquidTabBars.SETTING_EXCLUDED, excludedTabs);
        writeSet(LiquidButtons.SETTING_EXCLUDED, excludedButtons);
    }

    private Set<String> readSet(String key) {
        final String value = Settings.Secure.getString(getContentResolver(), key);
        final Set<String> set = new HashSet<>();
        if (!TextUtils.isEmpty(value)) {
            for (String item : value.split(",")) {
                final String trimmed = item.trim();
                if (!trimmed.isEmpty()) {
                    set.add(trimmed);
                }
            }
        }
        return set;
    }

    private void writeSet(String key, Set<String> set) {
        Settings.Secure.putString(getContentResolver(), key, String.join(",", set));
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.MIKU;
    }
}
