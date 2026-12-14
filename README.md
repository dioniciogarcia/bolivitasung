# S Remote
Native Android remote for Samsung Tizen TVs, designed for the 2020 TU7000. Enter your TV's private IP in Preferences, then approve the pairing prompt on the TV. Secure port 8002 is default; port 8001 is optional for compatibility. HDMI 1/2 assignments can be swapped. The phone volume keys control the TV while the app is foregrounded. Enable quick controls in Preferences. Wake-on-LAN requires the TV's Wi-Fi MAC and standby network support. Direct HDMI keys and CEC behavior depend on firmware. No cloud or Samsung account is required.
## Build
GitHub Actions builds a debug APK on every push. Download the S-Remote-debug artifact from the Actions run, extract the APK and sideload it. Debug builds are for testing, not production releases. No TV hardware tests have been performed.

## v0.2.0
Refined compact remote layout, adaptive directional pad, touchpad and playback panels, grouped preferences, optional room label and updated quick-control widget. The network protocol and existing pairing preferences are unchanged. Input highlighting indicates the last requested input, not confirmed TV source. Android controls the notification shade appearance. Independently built debug APKs may have different signing keys; if Android rejects an update, uninstall the older debug version and pair again.

## v0.3.0
PlayStation brand silhouette from [Simple Icons](https://simpleicons.org/) (CC0 artwork; brand trademarks remain with their owners), custom Google TV Streamer and remote illustration inspired by Google's device, decoded TV display names and optional local alias, animated last-requested input highlighting, long-press input editing, and press-and-hold volume/channel/directional repeat. Source indicator is not live HDMI readback. No changes to the pairing protocol. Wear OS is the next separate milestone.

## v0.4.0
User-supplied launcher artwork. HDMI shortcuts open the local Source menu rather than silently sending ignored direct HDMI keys. Long-press either shortcut, configure and test the per-port navigation sequence in Preferences for one-tap operation. Empty sequences open Source for manual selection. Menu position and available inputs are firmware-dependent; no live source verification. The TV connection and token storage are unchanged.
