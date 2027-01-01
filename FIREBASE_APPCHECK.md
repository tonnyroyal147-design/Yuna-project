# Firebase App Check release checklist

The app installs `DebugAppCheckProviderFactory` only from the Android `debug`
source set. The debug provider dependency is a `debugImplementation` dependency;
the release source set does not package it. Release builds use the configured
reCAPTCHA provider and the `recaptcha_site_key` resource.

This repository cannot verify the Firebase project's App Check settings or
traffic metrics. Installing a provider in the app does **not** mean that Firebase
enforcement is enabled.

Before enabling enforcement in Firebase Console:

1. Confirm the Android app entry uses package ID `com.aistudio.yuna.kzvprq`.
2. Confirm the configured reCAPTCHA site key is registered for the production
   domain and intended Firebase project.
3. Register debug tokens only for development installs; never commit or embed
   those values in an APK, resource, Gradle property, or source file.
4. Review App Check request metrics for every Firebase product Yuna uses and
   verify legitimate production traffic is attested.
5. Enable enforcement per product only after the metrics and release app have
   been verified. Keep debug and release projects/configuration separated where
   practical.

The repository's `firebase_applet_config.xml` contains a public reCAPTCHA site
key, not a debug token or secret. Its Firebase Console registration and
enforcement status must be checked by a project administrator.
