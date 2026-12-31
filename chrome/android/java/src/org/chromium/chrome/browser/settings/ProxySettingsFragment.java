// Copyright 2026 The BernChrome Authors
// Use of this source code is governed by a BSD-style license that can be
// found in the LICENSE file.

package org.chromium.chrome.browser.settings;

import android.os.Bundle;
import android.text.TextUtils;

import org.chromium.base.supplier.MonotonicObservableSupplier;
import org.chromium.base.supplier.ObservableSuppliers;
import org.chromium.base.supplier.SettableMonotonicObservableSupplier;
import org.chromium.build.annotations.NullMarked;
import org.chromium.build.annotations.Nullable;
import org.chromium.chrome.R;
import org.chromium.chrome.browser.profiles.Profile;
import org.chromium.chrome.browser.settings.ProxySettingsBridge.ControlState;
import org.chromium.chrome.browser.settings.ProxySettingsBridge.ProxyMode;
import org.chromium.chrome.browser.settings.ProxySettingsBridge.ProxyType;
import org.chromium.chrome.browser.settings.search.ChromeBaseSearchIndexProvider;
import org.chromium.components.browser_ui.settings.SettingsFragment;
import org.chromium.components.browser_ui.settings.SettingsUtils;
import org.chromium.components.browser_ui.settings.TextMessagePreference;
import org.chromium.components.prefs.PrefChangeRegistrar;
import org.chromium.components.user_prefs.UserPrefs;
import org.chromium.ui.widget.Toast;

/** Settings fragment for configuring Direct, System, or Custom proxy settings. */
@NullMarked
public class ProxySettingsFragment extends ChromeBaseSettingsFragment
        implements ProxyCustomConfigPreference.OnApplyListener {
    public static final ChromeBaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new ChromeBaseSearchIndexProvider(
                    ProxySettingsFragment.class.getName(),
                    ChromeBaseSearchIndexProvider.INDEX_OPT_OUT);

    private static final String PREF_CONTROL_NOTICE = "proxy_control_notice";
    private static final String PREF_MODE_RADIO_GROUP = "proxy_mode_radio_group";
    private static final String PREF_CUSTOM_CONFIG = "proxy_custom_config";

    private final SettableMonotonicObservableSupplier<String> mPageTitle =
            ObservableSuppliers.createMonotonic();

    private @Nullable TextMessagePreference mControlNotice;
    private @Nullable RadioButtonGroupProxyModePreference mModeRadioGroup;
    private @Nullable ProxyCustomConfigPreference mCustomConfigPref;
    private @Nullable PrefChangeRegistrar mPrefChangeRegistrar;
    private boolean mUpdatingProxyPref;

    @Override
    public MonotonicObservableSupplier<String> getPageTitle() {
        return mPageTitle;
    }

    @Override
    public @SettingsFragment.AnimationType int getAnimationType() {
        return SettingsFragment.AnimationType.PROPERTY;
    }

    @Override
    public @Nullable String getMainMenuKey() {
        return MainSettings.PREF_PROXY;
    }

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        mPageTitle.set(getString(R.string.prefs_proxy));
        SettingsUtils.addPreferencesFromResource(this, R.xml.proxy_preferences);

        mControlNotice = findPreference(PREF_CONTROL_NOTICE);
        mModeRadioGroup = findPreference(PREF_MODE_RADIO_GROUP);
        mCustomConfigPref = findPreference(PREF_CUSTOM_CONFIG);

        if (mModeRadioGroup != null) {
            mModeRadioGroup.setOnPreferenceChangeListener(
                    (preference, newValue) -> {
                        onModeSelected((int) newValue);
                        return true;
                    });
        }
        if (mCustomConfigPref != null) {
            mCustomConfigPref.setOnApplyListener(this);
        }

        loadFromProfile();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (mPrefChangeRegistrar == null) {
            mPrefChangeRegistrar = new PrefChangeRegistrar(UserPrefs.get(getProfile()));
            mPrefChangeRegistrar.addObserver(
                    ProxySettingsBridge.PREF_PROXY_NATIVE_KEY,
                    () -> {
                        if (!mUpdatingProxyPref) {
                            loadFromProfile();
                        }
                    });
        }
        refreshControlStateAndSummary();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (mPrefChangeRegistrar != null) {
            mPrefChangeRegistrar.destroy();
            mPrefChangeRegistrar = null;
        }
    }

    private void loadFromProfile() {
        Profile profile = getProfile();
        @ProxyMode int mode = ProxySettingsBridge.getEffectiveMode(profile);

        if (mModeRadioGroup != null) {
            mModeRadioGroup.setSelectedMode(mode);
        }
        if (mCustomConfigPref != null) {
            mCustomConfigPref.setValues(
                    ProxySettingsBridge.getCustomType(profile),
                    ProxySettingsBridge.getCustomHost(profile),
                    ProxySettingsBridge.getCustomPort(profile),
                    ProxySettingsBridge.getCustomBypassList(profile),
                    ProxySettingsBridge.getCustomPacUrl(profile),
                    ProxySettingsBridge.getCustomPacMandatory(profile),
                    ProxySettingsBridge.getCustomUsername(profile),
                    ProxySettingsBridge.getCustomPassword(profile));
            mCustomConfigPref.setVisible(mode == ProxyMode.CUSTOM);
        }
        refreshControlStateAndSummary();
    }

    private void refreshControlStateAndSummary() {
        Profile profile = getProfile();
        @ControlState int controlState = ProxySettingsBridge.getControlState(profile);
        boolean editable = controlState == ControlState.USER;

        if (mControlNotice != null) {
            if (controlState == ControlState.POLICY) {
                mControlNotice.setTitle(R.string.proxy_settings_managed_by_policy_notice);
                mControlNotice.setVisible(true);
            } else if (controlState == ControlState.EXTENSION) {
                mControlNotice.setTitle(R.string.proxy_settings_controlled_by_extension_notice);
                mControlNotice.setVisible(true);
            } else {
                mControlNotice.setVisible(false);
            }
        }

        if (mModeRadioGroup != null) {
            mModeRadioGroup.setControlsEnabled(editable);
        }
        if (mCustomConfigPref != null) {
            mCustomConfigPref.setControlsEnabled(editable);
            updateCustomStatusText();
        }
    }

    private void onModeSelected(@ProxyMode int newMode) {
        Profile profile = getProfile();
        if (ProxySettingsBridge.getControlState(profile) != ControlState.USER) {
            return;
        }

        mUpdatingProxyPref = true;
        try {
            if (newMode == ProxyMode.SYSTEM) {
                ProxySettingsBridge.setSystemProxy(profile);
                if (mCustomConfigPref != null) {
                    mCustomConfigPref.setVisible(false);
                }
            } else if (newMode == ProxyMode.DIRECT) {
                ProxySettingsBridge.setDirectProxy(profile);
                if (mCustomConfigPref != null) {
                    mCustomConfigPref.setVisible(false);
                }
            } else if (newMode == ProxyMode.CUSTOM) {
                // Re-apply valid remembered custom settings immediately for 1-tap switching;
                // otherwise reveal the form ready for user input.
                tryAutoApplyRememberedCustom(profile);
                if (mCustomConfigPref != null) {
                    mCustomConfigPref.setVisible(true);
                }
                updateCustomStatusText();
            }
        } finally {
            mUpdatingProxyPref = false;
        }
        if (getListView() != null) {
            getListView().invalidateItemDecorations();
        }
    }

    private void tryAutoApplyRememberedCustom(Profile profile) {
        @ProxyType int type = ProxySettingsBridge.getCustomType(profile);
        String username = ProxySettingsBridge.getCustomUsername(profile);
        String password = ProxySettingsBridge.getCustomPassword(profile);
        if (type == ProxyType.PAC) {
            String pacUrl = ProxySettingsBridge.getCustomPacUrl(profile);
            if (!TextUtils.isEmpty(pacUrl)) {
                ProxySettingsBridge.setPacProxy(
                        profile,
                        pacUrl,
                        ProxySettingsBridge.getCustomPacMandatory(profile),
                        username,
                        password);
            }
        } else {
            String host = ProxySettingsBridge.getCustomHost(profile);
            int port = ProxySettingsBridge.getCustomPort(profile);
            if (!TextUtils.isEmpty(host) && port >= 1 && port <= 65535) {
                ProxySettingsBridge.setFixedProxy(
                        profile,
                        type,
                        host,
                        port,
                        ProxySettingsBridge.getCustomBypassList(profile),
                        username,
                        password);
            }
        }
    }

    private void updateCustomStatusText() {
        if (mCustomConfigPref == null) return;
        Profile profile = getProfile();
        if (ProxySettingsBridge.getEffectiveMode(profile) == ProxyMode.CUSTOM) {
            mCustomConfigPref.setStatusText(
                    getString(
                            R.string.proxy_status_active,
                            ProxySettingsBridge.formatSummary(requireContext(), profile)));
        } else {
            mCustomConfigPref.setStatusText(getString(R.string.proxy_status_not_applied));
        }
    }

    @Override
    public boolean onApplyFixed(
            @ProxyType int type,
            String host,
            int port,
            String bypassList,
            String username,
            String password) {
        Profile profile = getProfile();
        boolean applied;
        mUpdatingProxyPref = true;
        try {
            applied =
                    ProxySettingsBridge.setFixedProxy(
                            profile, type, host, port, bypassList, username, password);
        } finally {
            mUpdatingProxyPref = false;
        }
        if (applied) {
            if (mModeRadioGroup != null) {
                mModeRadioGroup.setSelectedMode(ProxyMode.CUSTOM);
            }
            updateCustomStatusText();
            Toast.makeText(requireContext(), R.string.proxy_settings_applied, Toast.LENGTH_SHORT)
                    .show();
        }
        return applied;
    }

    @Override
    public boolean onApplyPac(
            String pacUrl, boolean mandatory, String username, String password) {
        Profile profile = getProfile();
        boolean applied;
        mUpdatingProxyPref = true;
        try {
            applied =
                    ProxySettingsBridge.setPacProxy(profile, pacUrl, mandatory, username, password);
        } finally {
            mUpdatingProxyPref = false;
        }
        if (applied) {
            if (mModeRadioGroup != null) {
                mModeRadioGroup.setSelectedMode(ProxyMode.CUSTOM);
            }
            updateCustomStatusText();
            Toast.makeText(requireContext(), R.string.proxy_settings_applied, Toast.LENGTH_SHORT)
                    .show();
        }
        return applied;
    }
}
