// Copyright 2026 The BernChrome Authors
// Use of this source code is governed by a BSD-style license that can be
// found in the LICENSE file.

package org.chromium.chrome.browser.settings;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.RadioGroup;

import androidx.preference.PreferenceViewHolder;

import org.chromium.build.annotations.NullMarked;
import org.chromium.build.annotations.Nullable;
import org.chromium.chrome.R;
import org.chromium.chrome.browser.settings.ProxySettingsBridge.ProxyMode;
import org.chromium.components.browser_ui.settings.ContainedRadioButtonGroupPreference;
import org.chromium.components.browser_ui.widget.RadioButtonWithDescription;
import org.chromium.components.browser_ui.widget.RadioButtonWithDescriptionLayout;

/** Radio button group preference for choosing System, Direct, or Custom proxy mode. */
@NullMarked
public class RadioButtonGroupProxyModePreference extends ContainedRadioButtonGroupPreference
        implements RadioGroup.OnCheckedChangeListener {
    private @ProxyMode int mSelectedMode = ProxyMode.SYSTEM;
    private boolean mControlsEnabled = true;
    private boolean mIsUpdating;

    private @Nullable RadioButtonWithDescriptionLayout mGroup;
    private @Nullable RadioButtonWithDescription mSystemButton;
    private @Nullable RadioButtonWithDescription mDirectButton;
    private @Nullable RadioButtonWithDescription mCustomButton;

    public RadioButtonGroupProxyModePreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.radio_button_group_proxy_mode_preference);
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        mGroup = (RadioButtonWithDescriptionLayout) holder.findViewById(R.id.proxy_mode_radio_group);
        mSystemButton = (RadioButtonWithDescription) holder.findViewById(R.id.proxy_mode_system);
        mDirectButton = (RadioButtonWithDescription) holder.findViewById(R.id.proxy_mode_direct);
        mCustomButton = (RadioButtonWithDescription) holder.findViewById(R.id.proxy_mode_custom);

        if (mGroup != null) {
            mGroup.setOnCheckedChangeListener(this);
        }
        syncViews();
    }

    public void setSelectedMode(@ProxyMode int mode) {
        mSelectedMode = mode;
        syncViews();
    }

    public @ProxyMode int getSelectedMode() {
        return mSelectedMode;
    }

    public void setControlsEnabled(boolean enabled) {
        mControlsEnabled = enabled;
        syncViews();
    }

    private void syncViews() {
        if (mGroup == null
                || mSystemButton == null
                || mDirectButton == null
                || mCustomButton == null) {
            return;
        }
        mIsUpdating = true;
        mSystemButton.setChecked(mSelectedMode == ProxyMode.SYSTEM);
        mDirectButton.setChecked(mSelectedMode == ProxyMode.DIRECT);
        mCustomButton.setChecked(mSelectedMode == ProxyMode.CUSTOM);
        mGroup.setEnabled(mControlsEnabled);
        mSystemButton.setEnabled(mControlsEnabled);
        mDirectButton.setEnabled(mControlsEnabled);
        mCustomButton.setEnabled(mControlsEnabled);
        mIsUpdating = false;
    }

    @Override
    public void onCheckedChanged(RadioGroup group, int checkedId) {
        if (mIsUpdating) return;

        @ProxyMode int newMode;
        if (checkedId == R.id.proxy_mode_direct) {
            newMode = ProxyMode.DIRECT;
        } else if (checkedId == R.id.proxy_mode_custom) {
            newMode = ProxyMode.CUSTOM;
        } else {
            newMode = ProxyMode.SYSTEM;
        }
        if (newMode == mSelectedMode) return;

        mSelectedMode = newMode;
        callChangeListener(newMode);
    }
}
