// Copyright 2026 The BernChrome Authors
// Use of this source code is governed by a BSD-style license that can be
// found in the LICENSE file.

package org.chromium.chrome.browser.settings;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.IntDef;

import org.jni_zero.JniType;
import org.jni_zero.NativeMethods;

import org.chromium.build.annotations.NullMarked;
import org.chromium.chrome.R;
import org.chromium.chrome.browser.profiles.Profile;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** JNI bridge for reading and updating Chromium proxy settings. */
@NullMarked
public final class ProxySettingsBridge {
    /** Native preference key matching {@code proxy_config::prefs::kProxy}. */
    public static final String PREF_PROXY_NATIVE_KEY = "proxy";

    @IntDef({ProxyMode.SYSTEM, ProxyMode.DIRECT, ProxyMode.CUSTOM})
    @Retention(RetentionPolicy.SOURCE)
    public @interface ProxyMode {
        int SYSTEM = 0;
        int DIRECT = 1;
        int CUSTOM = 2;
    }

    @IntDef({
        ProxyType.HTTP,
        ProxyType.HTTPS,
        ProxyType.SOCKS4,
        ProxyType.SOCKS5,
        ProxyType.PAC
    })
    @Retention(RetentionPolicy.SOURCE)
    public @interface ProxyType {
        int HTTP = 0;
        int HTTPS = 1;
        int SOCKS4 = 2;
        int SOCKS5 = 3;
        int PAC = 4;
    }

    @IntDef({
        ControlState.USER,
        ControlState.EXTENSION,
        ControlState.POLICY
    })
    @Retention(RetentionPolicy.SOURCE)
    public @interface ControlState {
        int USER = 0;
        int EXTENSION = 1;
        int POLICY = 2;
    }

    private ProxySettingsBridge() {}

    public static @ProxyMode int getEffectiveMode(Profile profile) {
        return ProxySettingsBridgeJni.get().getEffectiveMode(profile);
    }

    public static @ControlState int getControlState(Profile profile) {
        return ProxySettingsBridgeJni.get().getControlState(profile);
    }

    public static @ProxyType int getCustomType(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomType(profile);
    }

    public static String getCustomHost(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomHost(profile);
    }

    public static int getCustomPort(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomPort(profile);
    }

    public static String getCustomBypassList(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomBypassList(profile);
    }

    public static String getCustomPacUrl(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomPacUrl(profile);
    }

    public static boolean getCustomPacMandatory(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomPacMandatory(profile);
    }

    public static String getCustomUsername(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomUsername(profile);
    }

    public static String getCustomPassword(Profile profile) {
        return ProxySettingsBridgeJni.get().getCustomPassword(profile);
    }

    public static void setSystemProxy(Profile profile) {
        ProxySettingsBridgeJni.get().setSystemProxy(profile);
    }

    public static void setDirectProxy(Profile profile) {
        ProxySettingsBridgeJni.get().setDirectProxy(profile);
    }

    public static boolean setFixedProxy(
            Profile profile,
            @ProxyType int proxyType,
            String host,
            int port,
            String bypassList,
            String username,
            String password) {
        return ProxySettingsBridgeJni.get()
                .setFixedProxy(profile, proxyType, host, port, bypassList, username, password);
    }

    public static boolean setPacProxy(
            Profile profile,
            String pacUrl,
            boolean mandatory,
            String username,
            String password) {
        return ProxySettingsBridgeJni.get()
                .setPacProxy(profile, pacUrl, mandatory, username, password);
    }

    public static String getProxyTypeLabel(Context context, @ProxyType int type) {
        switch (type) {
            case ProxyType.HTTPS:
                return context.getString(R.string.proxy_type_https);
            case ProxyType.SOCKS4:
                return context.getString(R.string.proxy_type_socks4);
            case ProxyType.SOCKS5:
                return context.getString(R.string.proxy_type_socks5);
            case ProxyType.PAC:
                return context.getString(R.string.proxy_type_pac_short);
            case ProxyType.HTTP:
            default:
                return context.getString(R.string.proxy_type_http);
        }
    }

    /** Formats a concise human-readable summary of the active proxy configuration. */
    public static String formatSummary(Context context, Profile profile) {
        @ControlState int controlState = getControlState(profile);
        if (controlState == ControlState.POLICY) {
            return context.getString(R.string.proxy_settings_managed_by_policy_summary);
        }
        if (controlState == ControlState.EXTENSION) {
            return context.getString(R.string.proxy_settings_controlled_by_extension_summary);
        }

        @ProxyMode int mode = getEffectiveMode(profile);
        if (mode == ProxyMode.DIRECT) {
            return context.getString(R.string.proxy_mode_direct_title);
        }
        if (mode == ProxyMode.CUSTOM) {
            @ProxyType int type = getCustomType(profile);
            if (type == ProxyType.PAC) {
                String pacUrl = getCustomPacUrl(profile);
                if (!TextUtils.isEmpty(pacUrl)) {
                    return context.getString(R.string.proxy_summary_pac_url, pacUrl);
                }
                return context.getString(R.string.proxy_type_pac_short);
            }
            String host = getCustomHost(profile);
            int port = getCustomPort(profile);
            if (!TextUtils.isEmpty(host) && port > 0) {
                String formattedHost = host.contains(":") ? "[" + host + "]" : host;
                return context.getString(
                        R.string.proxy_summary_fixed,
                        getProxyTypeLabel(context, type),
                        formattedHost,
                        port);
            }
            return context.getString(R.string.proxy_mode_custom_title);
        }
        return context.getString(R.string.proxy_mode_system_title);
    }

    @NativeMethods
    interface Natives {
        int getEffectiveMode(@JniType("Profile*") Profile profile);

        int getControlState(@JniType("Profile*") Profile profile);

        int getCustomType(@JniType("Profile*") Profile profile);

        @JniType("std::string")
        String getCustomHost(@JniType("Profile*") Profile profile);

        int getCustomPort(@JniType("Profile*") Profile profile);

        @JniType("std::string")
        String getCustomBypassList(@JniType("Profile*") Profile profile);

        @JniType("std::string")
        String getCustomPacUrl(@JniType("Profile*") Profile profile);

        boolean getCustomPacMandatory(@JniType("Profile*") Profile profile);

        @JniType("std::string")
        String getCustomUsername(@JniType("Profile*") Profile profile);

        @JniType("std::string")
        String getCustomPassword(@JniType("Profile*") Profile profile);

        void setSystemProxy(@JniType("Profile*") Profile profile);

        void setDirectProxy(@JniType("Profile*") Profile profile);

        boolean setFixedProxy(
                @JniType("Profile*") Profile profile,
                int proxyType,
                @JniType("std::string") String host,
                int port,
                @JniType("std::string") String bypassList,
                @JniType("std::string") String username,
                @JniType("std::string") String password);

        boolean setPacProxy(
                @JniType("Profile*") Profile profile,
                @JniType("std::string") String pacUrl,
                boolean mandatory,
                @JniType("std::string") String username,
                @JniType("std::string") String password);
    }
}
