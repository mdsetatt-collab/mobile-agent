# Mobile Agent

A greenfield Kotlin/Jetpack Compose Android prototype that combines a native chat UI with Android Accessibility automation.

## MVP capabilities
- Enables/disables onboarding for the Android Accessibility service.
- Inspects visible controls and produces a redacted screen summary.
- Opens installed apps by visible label or a common app alias.
- Finds controls by text and taps or scrolls the current screen.
- Uses a confirmation gate for consequential actions.
- Provides redacted execution messages and a stop control.

## Build
Open the project in Android Studio with Android SDK 35 and JDK 17. Connect a device or start an emulator, then run the `app` configuration.

Pushing to `main` or selecting **Actions > Build Android APK > Run workflow** builds the debug APK on a GitHub-hosted runner and runs JVM unit tests. Download `mobile-agent-debug-apk` from the successful workflow run's **Artifacts** section, then install `app-debug.apk` on an Android phone. Device/emulator testing is optional for building the APK.

The first launch opens Settings for Accessibility activation. Enable **Mobile Agent** from **Settings > Accessibility > Installed apps**.

An instrumentation UI Automator test is included at `app/src/androidTest`. Run it on a device with the app installed; it validates launch and visible entry points.

## Safety
- Password and editable sensitive fields are masked from the screen model.
- OTP, PIN, password-like values, and numeric 6-12 digit sequences are redacted.
- Send, pay, buy, delete, post, transfer, and call requests require confirmation.
- Set `MOBILE_AGENT_API_URL` and `MOBILE_AGENT_API_TOKEN` build settings to enable the redacted HTTP planner. The included `HeuristicPlanner` remains the no-network fallback.

## Android limitations
Accessibility services cannot operate securely protected fields, some system surfaces, or apps that explicitly block automation. Biometric, password, OTP, payment, and account operations require device and app-level policy controls.
