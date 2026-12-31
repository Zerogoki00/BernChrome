// Copyright 2026 The BernChrome Authors
// Use of this source code is governed by a BSD-style license that can be
// found in the LICENSE file.

package org.chromium.chrome.browser.settings;

import android.content.Context;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.chromium.build.annotations.NullMarked;
import org.chromium.build.annotations.Nullable;
import org.chromium.chrome.R;
import org.chromium.chrome.browser.settings.ProxySettingsBridge.ProxyType;
import org.chromium.ui.widget.ButtonCompat;

import java.nio.charset.StandardCharsets;

/** Custom proxy configuration form supporting HTTP, HTTPS, SOCKS4, SOCKS5, and PAC URL. */
@NullMarked
public class ProxyCustomConfigPreference extends Preference {
    /** Listener invoked when the user taps Apply with validated form values. */
    public interface OnApplyListener {
        boolean onApplyFixed(
                @ProxyType int type,
                String host,
                int port,
                String bypassList,
                String username,
                String password);

        boolean onApplyPac(
                String pacUrl,
                boolean mandatory,
                String username,
                String password);
    }

    private static final int[] PROXY_TYPES = {
        ProxyType.HTTP,
        ProxyType.HTTPS,
        ProxyType.SOCKS4,
        ProxyType.SOCKS5,
        ProxyType.PAC
    };

    private @Nullable OnApplyListener mListener;

    // Draft form state preserved across RecyclerView view-holder rebinds.
    private @ProxyType int mType = ProxyType.HTTP;
    private String mHost = "";
    private String mPortText = "";
    private String mBypassList = "";
    private String mPacUrl = "";
    private boolean mPacMandatory;
    private String mUsername = "";
    private String mPassword = "";
    private boolean mControlsEnabled = true;
    private String mStatusText = "";
    private boolean mIsBinding;

    // Bound views.
    private @Nullable View mRootView;
    private @Nullable TextInputLayout mTypeLayout;
    private @Nullable AutoCompleteTextView mTypeDropdown;
    private @Nullable View mFixedContainer;
    private @Nullable View mPacContainer;
    private @Nullable View mAuthContainer;
    private @Nullable TextInputLayout mHostLayout;
    private @Nullable TextInputEditText mHostInput;
    private @Nullable TextInputLayout mPortLayout;
    private @Nullable TextInputEditText mPortInput;
    private @Nullable TextInputLayout mBypassLayout;
    private @Nullable TextInputEditText mBypassInput;
    private @Nullable TextInputLayout mPacUrlLayout;
    private @Nullable TextInputEditText mPacUrlInput;
    private @Nullable MaterialSwitch mPacMandatorySwitch;
    private @Nullable TextInputLayout mUsernameLayout;
    private @Nullable TextInputEditText mUsernameInput;
    private @Nullable TextInputLayout mPasswordLayout;
    private @Nullable TextInputEditText mPasswordInput;
    private @Nullable TextView mStatusTextView;
    private @Nullable ButtonCompat mApplyButton;

    public ProxyCustomConfigPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.proxy_custom_config_preference);
    }

    public void setOnApplyListener(@Nullable OnApplyListener listener) {
        mListener = listener;
    }

    public void setValues(
            @ProxyType int type,
            String host,
            int port,
            String bypassList,
            String pacUrl,
            boolean pacMandatory,
            String username,
            String password) {
        mType = type;
        mHost = host;
        mPortText = port > 0 ? String.valueOf(port) : "";
        mBypassList = bypassList;
        mPacUrl = pacUrl;
        mPacMandatory = pacMandatory;
        mUsername = username;
        mPassword = password;
        syncViews();
    }

    public void setControlsEnabled(boolean enabled) {
        mControlsEnabled = enabled;
        syncEnabledState();
    }

    public void setStatusText(String statusText) {
        mStatusText = statusText;
        if (mStatusTextView != null) {
            mStatusTextView.setText(mStatusText);
        }
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        mRootView = holder.itemView;

        mTypeLayout = (TextInputLayout) holder.findViewById(R.id.proxy_type_layout);
        mTypeDropdown = (AutoCompleteTextView) holder.findViewById(R.id.proxy_type_dropdown);
        mFixedContainer = holder.findViewById(R.id.proxy_fixed_fields_container);
        mPacContainer = holder.findViewById(R.id.proxy_pac_fields_container);
        mAuthContainer = holder.findViewById(R.id.proxy_auth_fields_container);

        mHostLayout = (TextInputLayout) holder.findViewById(R.id.proxy_host_layout);
        mHostInput = (TextInputEditText) holder.findViewById(R.id.proxy_host_input);
        mPortLayout = (TextInputLayout) holder.findViewById(R.id.proxy_port_layout);
        mPortInput = (TextInputEditText) holder.findViewById(R.id.proxy_port_input);
        mBypassLayout = (TextInputLayout) holder.findViewById(R.id.proxy_bypass_layout);
        mBypassInput = (TextInputEditText) holder.findViewById(R.id.proxy_bypass_input);

        mPacUrlLayout = (TextInputLayout) holder.findViewById(R.id.proxy_pac_url_layout);
        mPacUrlInput = (TextInputEditText) holder.findViewById(R.id.proxy_pac_url_input);
        mPacMandatorySwitch = (MaterialSwitch) holder.findViewById(R.id.proxy_pac_mandatory_switch);

        mUsernameLayout = (TextInputLayout) holder.findViewById(R.id.proxy_username_layout);
        mUsernameInput = (TextInputEditText) holder.findViewById(R.id.proxy_username_input);
        mPasswordLayout = (TextInputLayout) holder.findViewById(R.id.proxy_password_layout);
        mPasswordInput = (TextInputEditText) holder.findViewById(R.id.proxy_password_input);

        mStatusTextView = (TextView) holder.findViewById(R.id.proxy_status_text);
        mApplyButton = (ButtonCompat) holder.findViewById(R.id.proxy_apply_button);

        if (mTypeDropdown != null) {
            Context context = getContext();
            String[] labels = getTypeDropdownLabels(context);
            ArrayAdapter<String> adapter =
                    new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, labels);
            mTypeDropdown.setAdapter(adapter);
            mTypeDropdown.setOnItemClickListener(
                    (parent, view, position, id) -> {
                        if (mIsBinding || position < 0 || position >= PROXY_TYPES.length) return;
                        mType = PROXY_TYPES[position];
                        clearErrors();
                        updateSectionVisibility();
                        markUnsaved();
                    });
        }

        attachDraftWatcher(mHostInput, text -> {
            mHost = text;
            if (mHostLayout != null) mHostLayout.setError(null);
            markUnsaved();
        });
        attachDraftWatcher(mPortInput, text -> {
            mPortText = text;
            if (mPortLayout != null) mPortLayout.setError(null);
            markUnsaved();
        });
        attachDraftWatcher(mBypassInput, text -> {
            mBypassList = text;
            markUnsaved();
        });
        attachDraftWatcher(mPacUrlInput, text -> {
            mPacUrl = text;
            if (mPacUrlLayout != null) mPacUrlLayout.setError(null);
            markUnsaved();
        });
        attachDraftWatcher(mUsernameInput, text -> {
            mUsername = text;
            if (mUsernameLayout != null) mUsernameLayout.setError(null);
            markUnsaved();
        });
        attachDraftWatcher(mPasswordInput, text -> {
            mPassword = text;
            if (mPasswordLayout != null) mPasswordLayout.setError(null);
            markUnsaved();
        });

        if (mPacMandatorySwitch != null) {
            mPacMandatorySwitch.setOnCheckedChangeListener(
                    (buttonView, isChecked) -> {
                        if (mIsBinding) return;
                        mPacMandatory = isChecked;
                        markUnsaved();
                    });
        }

        if (mPasswordInput != null) {
            mPasswordInput.setOnEditorActionListener(
                    (v, actionId, event) -> {
                        if (actionId == EditorInfo.IME_ACTION_DONE) {
                            handleApplyClicked();
                            return true;
                        }
                        return false;
                    });
        }

        if (mApplyButton != null) {
            mApplyButton.setOnClickListener(v -> handleApplyClicked());
        }

        syncViews();
    }

    private void syncViews() {
        if (mTypeDropdown == null) return;
        mIsBinding = true;

        String[] labels = getTypeDropdownLabels(getContext());
        int typeIndex = getTypeIndex(mType);
        mTypeDropdown.setText(labels[typeIndex], /* filter= */ false);

        setTextIfDifferent(mHostInput, mHost);
        setTextIfDifferent(mPortInput, mPortText);
        setTextIfDifferent(mBypassInput, mBypassList);
        setTextIfDifferent(mPacUrlInput, mPacUrl);
        if (mPacMandatorySwitch != null) {
            mPacMandatorySwitch.setChecked(mPacMandatory);
        }
        setTextIfDifferent(mUsernameInput, mUsername);
        setTextIfDifferent(mPasswordInput, mPassword);

        if (mStatusTextView != null) {
            mStatusTextView.setText(mStatusText);
        }

        updateSectionVisibility();
        syncEnabledState();
        clearErrors();

        mIsBinding = false;
    }

    private void updateSectionVisibility() {
        boolean isPac = mType == ProxyType.PAC;
        boolean supportsAuth = mType != ProxyType.SOCKS4;

        if (mFixedContainer != null) {
            mFixedContainer.setVisibility(isPac ? View.GONE : View.VISIBLE);
        }
        if (mPacContainer != null) {
            mPacContainer.setVisibility(isPac ? View.VISIBLE : View.GONE);
        }
        if (mAuthContainer != null) {
            mAuthContainer.setVisibility(supportsAuth ? View.VISIBLE : View.GONE);
        }
    }

    private void syncEnabledState() {
        if (mRootView != null) {
            mRootView.setAlpha(mControlsEnabled ? 1.0f : 0.5f);
        }
        if (mTypeLayout != null) mTypeLayout.setEnabled(mControlsEnabled);
        if (mTypeDropdown != null) mTypeDropdown.setEnabled(mControlsEnabled);
        if (mHostLayout != null) mHostLayout.setEnabled(mControlsEnabled);
        if (mHostInput != null) mHostInput.setEnabled(mControlsEnabled);
        if (mPortLayout != null) mPortLayout.setEnabled(mControlsEnabled);
        if (mPortInput != null) mPortInput.setEnabled(mControlsEnabled);
        if (mBypassLayout != null) mBypassLayout.setEnabled(mControlsEnabled);
        if (mBypassInput != null) mBypassInput.setEnabled(mControlsEnabled);
        if (mPacUrlLayout != null) mPacUrlLayout.setEnabled(mControlsEnabled);
        if (mPacUrlInput != null) mPacUrlInput.setEnabled(mControlsEnabled);
        if (mPacMandatorySwitch != null) mPacMandatorySwitch.setEnabled(mControlsEnabled);
        if (mUsernameLayout != null) mUsernameLayout.setEnabled(mControlsEnabled);
        if (mUsernameInput != null) mUsernameInput.setEnabled(mControlsEnabled);
        if (mPasswordLayout != null) mPasswordLayout.setEnabled(mControlsEnabled);
        if (mPasswordInput != null) mPasswordInput.setEnabled(mControlsEnabled);
        if (mApplyButton != null) mApplyButton.setEnabled(mControlsEnabled);
    }

    private void clearErrors() {
        if (mHostLayout != null) mHostLayout.setError(null);
        if (mPortLayout != null) mPortLayout.setError(null);
        if (mPacUrlLayout != null) mPacUrlLayout.setError(null);
        if (mUsernameLayout != null) mUsernameLayout.setError(null);
        if (mPasswordLayout != null) mPasswordLayout.setError(null);
    }

    private void markUnsaved() {
        if (!mControlsEnabled) return;
        mStatusText = getContext().getString(R.string.proxy_status_unsaved);
        if (mStatusTextView != null) {
            mStatusTextView.setText(mStatusText);
        }
    }

    private void handleApplyClicked() {
        if (mListener == null || !mControlsEnabled) return;
        clearErrors();

        Context context = getContext();
        String username = mUsername.trim();
        String password = mPassword;

        if (mType == ProxyType.PAC) {
            String pacUrl = mPacUrl.trim();
            if (TextUtils.isEmpty(pacUrl)) {
                if (mPacUrlLayout != null) {
                    mPacUrlLayout.setError(context.getString(R.string.proxy_error_invalid_pac_url));
                }
                return;
            }
            if (!validateCredentialLengths(username, password)) {
                return;
            }
            if (!mListener.onApplyPac(pacUrl, mPacMandatory, username, password)) {
                if (mPacUrlLayout != null) {
                    mPacUrlLayout.setError(context.getString(R.string.proxy_error_invalid_pac_url));
                }
                return;
            }
            hideKeyboard();
            return;
        }

        String host = mHost.trim();
        boolean valid = true;
        if (TextUtils.isEmpty(host)) {
            if (mHostLayout != null) {
                mHostLayout.setError(context.getString(R.string.proxy_error_invalid_host));
            }
            valid = false;
        }

        int port = -1;
        String portStr = mPortText.trim();
        try {
            if (!TextUtils.isEmpty(portStr)) {
                port = Integer.parseInt(portStr);
            }
        } catch (NumberFormatException ignored) {
            port = -1;
        }
        if (port < 1 || port > 65535) {
            if (mPortLayout != null) {
                mPortLayout.setError(context.getString(R.string.proxy_error_invalid_port));
            }
            valid = false;
        }

        if (mType == ProxyType.SOCKS5 && !validateCredentialLengths(username, password)) {
            valid = false;
        }

        if (!valid) return;

        String effectiveUser = mType == ProxyType.SOCKS4 ? "" : username;
        String effectivePass = mType == ProxyType.SOCKS4 ? "" : password;
        if (!mListener.onApplyFixed(
                mType, host, port, mBypassList.trim(), effectiveUser, effectivePass)) {
            if (mHostLayout != null) {
                mHostLayout.setError(context.getString(R.string.proxy_error_invalid_host));
            }
            return;
        }
        hideKeyboard();
    }

    private boolean validateCredentialLengths(String username, String password) {
        boolean valid = true;
        Context context = getContext();
        if (username.getBytes(StandardCharsets.UTF_8).length > 255) {
            if (mUsernameLayout != null) {
                mUsernameLayout.setError(context.getString(R.string.proxy_error_credential_too_long));
            }
            valid = false;
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 255) {
            if (mPasswordLayout != null) {
                mPasswordLayout.setError(context.getString(R.string.proxy_error_credential_too_long));
            }
            valid = false;
        }
        return valid;
    }

    private void hideKeyboard() {
        View focusView = mApplyButton;
        if (focusView == null) return;
        InputMethodManager imm =
                (InputMethodManager)
                        getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(focusView.getWindowToken(), 0);
        }
    }

    private static String[] getTypeDropdownLabels(Context context) {
        return new String[] {
            context.getString(R.string.proxy_type_http),
            context.getString(R.string.proxy_type_https),
            context.getString(R.string.proxy_type_socks4),
            context.getString(R.string.proxy_type_socks5),
            context.getString(R.string.proxy_type_pac)
        };
    }

    private static int getTypeIndex(@ProxyType int type) {
        for (int i = 0; i < PROXY_TYPES.length; i++) {
            if (PROXY_TYPES[i] == type) return i;
        }
        return 0;
    }

    private static void setTextIfDifferent(@Nullable EditText editText, String text) {
        if (editText == null) return;
        Editable existing = editText.getText();
        String existingStr = existing == null ? "" : existing.toString();
        if (!existingStr.equals(text)) {
            editText.setText(text);
        }
    }

    private interface TextConsumer {
        void onText(String text);
    }

    private void attachDraftWatcher(@Nullable EditText editText, TextConsumer consumer) {
        if (editText == null) return;
        Object oldWatcher = editText.getTag(R.id.proxy_apply_button);
        if (oldWatcher instanceof TextWatcher) {
            editText.removeTextChangedListener((TextWatcher) oldWatcher);
        }
        TextWatcher watcher =
                new TextWatcher() {
                    @Override
                    public void beforeTextChanged(
                            CharSequence s, int start, int count, int after) {}

                    @Override
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}

                    @Override
                    public void afterTextChanged(Editable s) {
                        if (mIsBinding) return;
                        consumer.onText(s == null ? "" : s.toString());
                    }
                };
        editText.setTag(R.id.proxy_apply_button, watcher);
        editText.addTextChangedListener(watcher);
    }
}
