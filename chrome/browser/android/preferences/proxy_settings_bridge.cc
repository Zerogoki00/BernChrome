// Copyright 2026 The BernChrome Authors
// Use of this source code is governed by a BSD-style license that can be
// found in the LICENSE file.

#include <cstdint>
#include <string>

#include "base/android/jni_string.h"
#include "base/strings/string_util.h"
#include "base/values.h"
#include "chrome/browser/profiles/profile.h"
#include "components/prefs/pref_service.h"
#include "components/prefs/scoped_user_pref_update.h"
#include "components/proxy_config/proxy_config_dictionary.h"
#include "components/proxy_config/proxy_config_pref_names.h"
#include "components/proxy_config/proxy_prefs.h"
#include "net/base/proxy_chain.h"
#include "net/base/proxy_server.h"
#include "net/base/proxy_string_util.h"
#include "net/proxy_resolution/proxy_config.h"
#include "url/gurl.h"

// Must come after all headers that specialize FromJniType() / ToJniType().
#include "chrome/android/chrome_jni_headers/ProxySettingsBridge_jni.h"

namespace {

constexpr char kCustomProxySettingsPref[] = "bernchrome.proxy.custom_settings";
constexpr char kKeyType[] = "type";
constexpr char kKeyHost[] = "host";
constexpr char kKeyPort[] = "port";
constexpr char kKeyBypassList[] = "bypass_list";
constexpr char kKeyPacUrl[] = "pac_url";
constexpr char kKeyPacMandatory[] = "pac_mandatory";
constexpr char kKeyUsername[] = "username";
constexpr char kKeyPassword[] = "password";

constexpr char kDefaultBypassList[] = "localhost, 127.0.0.1, <local>";

// Must stay in sync with ProxySettingsBridge.ProxyMode.
constexpr int kModeSystem = 0;
constexpr int kModeDirect = 1;
constexpr int kModeCustom = 2;

// Must stay in sync with ProxySettingsBridge.ProxyType.
constexpr int kTypeHttp = 0;
constexpr int kTypeHttps = 1;
constexpr int kTypeSocks4 = 2;
constexpr int kTypeSocks5 = 3;
constexpr int kTypePac = 4;

// Must stay in sync with ProxySettingsBridge.ControlState.
constexpr int kControlledByUser = 0;
constexpr int kControlledByExtension = 1;
constexpr int kControlledByPolicy = 2;

struct CustomProxyFields {
  int type = kTypeHttp;
  std::string host;
  int port = 0;
  std::string bypass_list = kDefaultBypassList;
  std::string pac_url;
  bool pac_mandatory = false;
  std::string username;
  std::string password;
};

net::ProxyServer::Scheme ProxyTypeToScheme(int proxy_type) {
  switch (proxy_type) {
    case kTypeHttp:
      return net::ProxyServer::SCHEME_HTTP;
    case kTypeHttps:
      return net::ProxyServer::SCHEME_HTTPS;
    case kTypeSocks4:
      return net::ProxyServer::SCHEME_SOCKS4;
    case kTypeSocks5:
      return net::ProxyServer::SCHEME_SOCKS5;
    default:
      return net::ProxyServer::SCHEME_INVALID;
  }
}

int SchemeToProxyType(net::ProxyServer::Scheme scheme) {
  switch (scheme) {
    case net::ProxyServer::SCHEME_HTTPS:
      return kTypeHttps;
    case net::ProxyServer::SCHEME_SOCKS4:
      return kTypeSocks4;
    case net::ProxyServer::SCHEME_SOCKS5:
      return kTypeSocks5;
    case net::ProxyServer::SCHEME_HTTP:
    default:
      return kTypeHttp;
  }
}

bool ExtractFirstValidServer(const net::ProxyList& list,
                             net::ProxyServer* out_server) {
  for (const net::ProxyChain& chain : list.AllChains()) {
    if (chain.IsValid() && !chain.is_direct() && chain.length() >= 1) {
      const net::ProxyServer& server = chain.First();
      if (server.is_valid()) {
        *out_server = server;
        return true;
      }
    }
  }
  return false;
}

CustomProxyFields ReadCustomFields(PrefService* prefs) {
  CustomProxyFields fields;
  if (!prefs) {
    return fields;
  }

  // Start with remembered custom settings.
  const base::DictValue& saved = prefs->GetDict(kCustomProxySettingsPref);
  if (std::optional<int> saved_type = saved.FindInt(kKeyType)) {
    fields.type = *saved_type;
  }
  if (const std::string* saved_host = saved.FindString(kKeyHost)) {
    fields.host = *saved_host;
  }
  if (std::optional<int> saved_port = saved.FindInt(kKeyPort)) {
    fields.port = *saved_port;
  }
  if (const std::string* saved_bypass = saved.FindString(kKeyBypassList)) {
    fields.bypass_list = *saved_bypass;
  }
  if (const std::string* saved_pac = saved.FindString(kKeyPacUrl)) {
    fields.pac_url = *saved_pac;
  }
  if (std::optional<bool> saved_mandatory = saved.FindBool(kKeyPacMandatory)) {
    fields.pac_mandatory = *saved_mandatory;
  }
  if (const std::string* saved_user = saved.FindString(kKeyUsername)) {
    fields.username = *saved_user;
  }
  if (const std::string* saved_pass = saved.FindString(kKeyPassword)) {
    fields.password = *saved_pass;
  }

  // If kProxy is currently active in fixed or PAC mode, overlay the active
  // values so the UI always mirrors the live configuration.
  const PrefService::Preference* pref =
      prefs->FindPreference(proxy_config::prefs::kProxy);
  if (!pref || pref->IsDefaultValue() || !pref->GetValue()->is_dict()) {
    return fields;
  }

  ProxyConfigDictionary dict(pref->GetValue()->GetDict().Clone());
  ProxyPrefs::ProxyMode mode = ProxyPrefs::MODE_SYSTEM;
  if (!dict.GetMode(&mode)) {
    return fields;
  }

  if (mode == ProxyPrefs::MODE_FIXED_SERVERS) {
    std::string server_spec;
    if (dict.GetProxyServer(&server_spec)) {
      net::ProxyConfig::ProxyRules rules;
      rules.ParseFromString(server_spec);
      net::ProxyServer server;
      bool found = false;
      if (rules.type == net::ProxyConfig::ProxyRules::Type::PROXY_LIST) {
        found = ExtractFirstValidServer(rules.single_proxies, &server);
      } else if (rules.type ==
                 net::ProxyConfig::ProxyRules::Type::PROXY_LIST_PER_SCHEME) {
        found = ExtractFirstValidServer(rules.proxies_for_http, &server) ||
                ExtractFirstValidServer(rules.proxies_for_https, &server) ||
                ExtractFirstValidServer(rules.fallback_proxies, &server);
      }
      if (found) {
        fields.type = SchemeToProxyType(server.scheme());
        fields.host = server.host_port_pair().host();
        fields.port = server.host_port_pair().port();
      }
    }
    std::string bypass;
    dict.GetBypassList(&bypass);
    fields.bypass_list = bypass;
    std::string user;
    dict.GetUsername(&user);
    fields.username = user;
    std::string pass;
    dict.GetPassword(&pass);
    fields.password = pass;
  } else if (mode == ProxyPrefs::MODE_PAC_SCRIPT) {
    fields.type = kTypePac;
    std::string pac_url;
    if (dict.GetPacUrl(&pac_url)) {
      fields.pac_url = pac_url;
    }
    bool mandatory = false;
    dict.GetPacMandatory(&mandatory);
    fields.pac_mandatory = mandatory;
    std::string user;
    dict.GetUsername(&user);
    fields.username = user;
    std::string pass;
    dict.GetPassword(&pass);
    fields.password = pass;
  }

  return fields;
}

}  // namespace

static int32_t JNI_ProxySettingsBridge_GetEffectiveMode(Profile* profile) {
  if (!profile || !profile->GetPrefs()) {
    return kModeSystem;
  }
  const PrefService::Preference* pref =
      profile->GetPrefs()->FindPreference(proxy_config::prefs::kProxy);
  if (!pref || pref->IsDefaultValue() || !pref->GetValue()->is_dict()) {
    return kModeSystem;
  }

  ProxyConfigDictionary dict(pref->GetValue()->GetDict().Clone());
  ProxyPrefs::ProxyMode mode = ProxyPrefs::MODE_SYSTEM;
  if (!dict.GetMode(&mode)) {
    return kModeSystem;
  }
  switch (mode) {
    case ProxyPrefs::MODE_DIRECT:
      return kModeDirect;
    case ProxyPrefs::MODE_FIXED_SERVERS:
    case ProxyPrefs::MODE_PAC_SCRIPT:
      return kModeCustom;
    case ProxyPrefs::MODE_SYSTEM:
    case ProxyPrefs::MODE_AUTO_DETECT:
    case ProxyPrefs::kModeCount:
    default:
      return kModeSystem;
  }
}

static int32_t JNI_ProxySettingsBridge_GetControlState(Profile* profile) {
  if (!profile || !profile->GetPrefs()) {
    return kControlledByUser;
  }
  const PrefService::Preference* pref =
      profile->GetPrefs()->FindPreference(proxy_config::prefs::kProxy);
  if (!pref) {
    return kControlledByUser;
  }
  if (pref->IsManaged()) {
    return kControlledByPolicy;
  }
  if (pref->IsExtensionControlled()) {
    return kControlledByExtension;
  }
  return kControlledByUser;
}

static int32_t JNI_ProxySettingsBridge_GetCustomType(Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr).type;
}

static std::string JNI_ProxySettingsBridge_GetCustomHost(Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr).host;
}

static int32_t JNI_ProxySettingsBridge_GetCustomPort(Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr).port;
}

static std::string JNI_ProxySettingsBridge_GetCustomBypassList(
    Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr).bypass_list;
}

static std::string JNI_ProxySettingsBridge_GetCustomPacUrl(Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr).pac_url;
}

static bool JNI_ProxySettingsBridge_GetCustomPacMandatory(Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr)
      .pac_mandatory;
}

static std::string JNI_ProxySettingsBridge_GetCustomUsername(Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr).username;
}

static std::string JNI_ProxySettingsBridge_GetCustomPassword(Profile* profile) {
  return ReadCustomFields(profile ? profile->GetPrefs() : nullptr).password;
}

static void JNI_ProxySettingsBridge_SetSystemProxy(Profile* profile) {
  if (!profile || !profile->GetPrefs()) {
    return;
  }
  profile->GetPrefs()->ClearPref(proxy_config::prefs::kProxy);
}

static void JNI_ProxySettingsBridge_SetDirectProxy(Profile* profile) {
  if (!profile || !profile->GetPrefs()) {
    return;
  }
  profile->GetPrefs()->SetDict(proxy_config::prefs::kProxy,
                               ProxyConfigDictionary::CreateDirect());
}

static bool JNI_ProxySettingsBridge_SetFixedProxy(
    Profile* profile,
    int32_t proxy_type,
    const std::string& host,
    int32_t port,
    const std::string& bypass_list,
    const std::string& username,
    const std::string& password) {
  if (!profile || !profile->GetPrefs()) {
    return false;
  }
  if (port < 1 || port > 65535) {
    return false;
  }

  net::ProxyServer::Scheme scheme = ProxyTypeToScheme(proxy_type);
  if (scheme == net::ProxyServer::SCHEME_INVALID) {
    return false;
  }

  std::string trimmed_host;
  base::TrimWhitespaceASCII(host, base::TRIM_ALL, &trimmed_host);
  if (trimmed_host.empty()) {
    return false;
  }

  std::string trimmed_bypass;
  base::TrimWhitespaceASCII(bypass_list, base::TRIM_ALL, &trimmed_bypass);

  std::string trimmed_username;
  base::TrimWhitespaceASCII(username, base::TRIM_ALL, &trimmed_username);

  if (scheme == net::ProxyServer::SCHEME_SOCKS5 &&
      (trimmed_username.size() > 0xFF || password.size() > 0xFF)) {
    return false;
  }

  net::ProxyServer server = net::ProxyServer::FromSchemeHostAndPort(
      scheme, trimmed_host, static_cast<uint16_t>(port));
  if (!server.is_valid()) {
    return false;
  }

  PrefService* prefs = profile->GetPrefs();
  {
    ScopedDictPrefUpdate update(prefs, kCustomProxySettingsPref);
    update->Set(kKeyType, proxy_type);
    update->Set(kKeyHost, server.host_port_pair().host());
    update->Set(kKeyPort, static_cast<int>(server.host_port_pair().port()));
    update->Set(kKeyBypassList, trimmed_bypass);
    update->Set(kKeyUsername, trimmed_username);
    update->Set(kKeyPassword, password);
  }

  std::string proxy_uri = net::ProxyServerToProxyUri(server);
  std::string active_user =
      scheme == net::ProxyServer::SCHEME_SOCKS4 ? std::string() : trimmed_username;
  std::string active_pass =
      scheme == net::ProxyServer::SCHEME_SOCKS4 ? std::string() : password;

  prefs->SetDict(
      proxy_config::prefs::kProxy,
      ProxyConfigDictionary::CreateFixedServers(proxy_uri, trimmed_bypass,
                                                active_user, active_pass));
  return true;
}

static bool JNI_ProxySettingsBridge_SetPacProxy(Profile* profile,
                                                const std::string& pac_url,
                                                bool mandatory,
                                                const std::string& username,
                                                const std::string& password) {
  if (!profile || !profile->GetPrefs()) {
    return false;
  }

  std::string trimmed_pac_url;
  base::TrimWhitespaceASCII(pac_url, base::TRIM_ALL, &trimmed_pac_url);
  GURL url(trimmed_pac_url);
  if (!url.is_valid() || (!url.SchemeIsHTTPOrHTTPS() && !url.SchemeIs("data"))) {
    return false;
  }

  std::string trimmed_username;
  base::TrimWhitespaceASCII(username, base::TRIM_ALL, &trimmed_username);
  if (trimmed_username.size() > 0xFF || password.size() > 0xFF) {
    return false;
  }

  PrefService* prefs = profile->GetPrefs();
  {
    ScopedDictPrefUpdate update(prefs, kCustomProxySettingsPref);
    update->Set(kKeyType, kTypePac);
    update->Set(kKeyPacUrl, url.spec());
    update->Set(kKeyPacMandatory, mandatory);
    update->Set(kKeyUsername, trimmed_username);
    update->Set(kKeyPassword, password);
  }

  prefs->SetDict(proxy_config::prefs::kProxy,
                 ProxyConfigDictionary::CreatePacScript(
                     url.spec(), mandatory, trimmed_username, password));
  return true;
}

DEFINE_JNI(ProxySettingsBridge)
