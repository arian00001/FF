# GOOGLE_RESEARCH

## Sources consulted

1. https://developer.android.com/develop/connectivity/vpn - read during this audit.
2. https://developer.android.com/reference/android/net/VpnService
3. https://developer.android.com/reference/android/net/VpnService.Builder
4. https://developer.android.com/develop/background-work/services/fgs
5. https://developer.android.com/develop/background-work/services/fgs/service-types
6. https://ai.google.dev/gemini-api/docs

## Findings that changed or confirmed the implementation

- VpnService exists since API 14. Only one VPN service can be active per user or profile; starting another stops the first. This is why a second capture start silently replaces the previous session and why sessions must be finalised on start.
- prepare() must be called every time, not once. MainActivity already does this before starting the service.
- The documented order is prepare -> protect -> Builder -> establish. protect() keeps the relay socket outside the tunnel and prevents a loop; the relay socket is protected.
- Per-app VPN uses addAllowedApplication(). When allowed applications are set, only those applications use the tunnel and everything else uses the normal network. Allowed and disallowed lists must not be combined; the code uses only addAllowedApplication.
- The active VPN must show a non-dismissible notification; the service starts foreground with the specialUse type on API 34+, which matches the declared manifest property.
- Foreground service types: specialUse requires the PROPERTY_SPECIAL_USE_FGS_SUBTYPE declaration, present in the manifest.
- POST_NOTIFICATIONS (API 33+) is runtime; the app requests it before showing capture notifications.
- The VpnService docs do not provide a userspace TCP stack. A TUN interface hands raw IP packets to the app, so forwarding TCP requires terminating the connection in userspace. That is the documented reason this build routes only the resolvers and relays DNS, keeping the device online.
- getConnectionOwnerUid (API 29+) is the supported way to attribute a socket to a UID. It is used for attribution and can legitimately return INVALID_UID, which is why attribution may read UNKNOWN.
- Gemini: the official SDK is google-genai. No Gemini code exists yet in this repository; when added it must use that SDK and the user's own key.

## Deprecated or avoided

- No hidden or undocumented APIs are used.
- No certificate pinning bypass: the platform offers none and the project does not attempt it.
- No use of the retired UploadFile style integration names on the Android side.
