Fix my Android app LinePulse (Kotlin/Compose, repo 0i-aui/LinePulse) for Vodafone Egypt ZTE ZXHN H188A, firmware V2.1.1P9N3_VDF. Reply in Egyptian Arabic.

SYMPTOM
Login succeeds (no loginErrType, sess_token, login_need_refresh=true, SID_HTTPS_ cookie, GET / has no login form) but every section fails with "session expired":
[d3 dsl_interface_status data=xml/203 err=SessionTimeout home=191247(menuView+logout+SessionTimeout+location.+skipWizard+wizard+changepwd) view=html:1647(menuView+location.+404) ...]

ANALYSIS (verify in code)
1. menuView returns a 404 page, then menuData answers SessionTimeout. That is not necessarily an expired session.
2. validateReadBody(. re-logs in, and the snapshot relogin budget then fails all later sections.
3. docs/COMPATIBILITY.md shows the browser sent hiddenData/skipWizard_data and loginData/login_changepwd; the app never does. A post-login gate may be blocking menu pages (hypothesis).

TASKS
A) Errors: detect the 404 view page (e.g. "404 Not Found", tipLayer, blackMask). Mark that section unsupported, no relogin, continue with the others. On SessionTimeout, GET / first and relogin only if it returns the login form (Frm_Username).

B) Post-login gate: classify the GET / page (main / wizard / change password / another user) by real forms and element ids, not keywords alone.
- Wizard: copy the exact skip request from the HAR if attached, otherwise derive it from the page's own JS. Never guess fields.
- Password: never send a new password. Skip only if the page offers cancel; otherwise tell me to do it in the browser.
- Another user: tell me to close that session.

C) Discovery: read menuView ids from the post-login GET / (menuTreeObj, _type=menuView&_tag=) and .lua tags from each view's HTML. Try current tags first, then:
- status: statusMgr > devmgr_statusmgr_lua.lua
- wan: dslWanStatus or ethWanStatus > wan_internetstatus_lua.lua (TypeUplink=1 or 2, &pageType=1)
- wifi: wlanBasic or wlanConfig > wlan_wlansssidconf_lua.lua, wlan_wlanssidconf_lua.lua, wlan_wlanbasiconoff_lua.lua
- devices: localNetStatus > accessdev_ssiddev_lua.lua, accessdev_landevs_lua.lua; homePage > accessdev_homepage_lua.lua
- dns: lanMgrIpv4 > Localnet_LanMgrIpv4_DHCPBasicCfg_lua.lua
Update the parser for OBJ_ACCESSDEV_ID and OBJ_WLAN_AD_ID. Keep requests sequential.

D) Add a "نسخ التشخيص" button copying an LTR report: page type, title, element ids, discovered view ids, each view ok/404, each data tag result and XML object names. Names only: no passwords, tokens, cookie values, MACs, SSIDs or IPs.

E) Tests in FakeRouterServerTest: 404 view (one login, other sections load), wizard gate, real expiry (one relogin).

RULES
Stay read-only; the only new POST allowed is skipping the gate. One login attempt per user action (router lockout). Do not weaken TLS pinning. Show the full diff and say if you could not run the tests.