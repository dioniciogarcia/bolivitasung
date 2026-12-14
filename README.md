# S Remote
Native Android remote for Samsung Tizen TVs, designed for the 2020 TU7000. Enter your TV's private IP in Preferences, then approve the pairing prompt on the TV. Secure port 8002 is default; port 8001 is optional for compatibility. HDMI 1/2 assignments can be swapped. The phone volume keys control the TV while the app is foregrounded. Enable quick controls in Preferences. Wake-on-LAN requires the TV's Wi-Fi MAC and standby network support. Direct HDMI keys and CEC behavior depend on firmware. No cloud or Samsung account is required.
## Build
GitHub Actions builds a debug APK on every push. Download the S-Remote-debug artifact from the Actions run, extract the APK and sideload it. Debug builds are for testing, not production releases. No TV hardware tests have been performed.
