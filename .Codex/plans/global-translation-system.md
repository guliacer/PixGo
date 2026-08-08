# Global Translation System for PixGo

## Status
Implemented

## Problem
PixGo currently has a lightweight `AppLanguage` composition local and many direct `localizedText(chinese, english, japanese)` calls. Some strings also remain in Android XML resources, ViewModels, core managers, services, notifications, and recently touched FTP UI code as hard-coded text. This makes it hard to guarantee complete coverage, consistent terminology, idiomatic translations, and dynamic switching across all pages and user flows.

The existing `app/src/main/res/values*` string resources are limited in scope and some entries display mojibake in the local shell output. The Compose UI mostly bypasses resource strings, so changing Android locale alone would not translate the full app. The app preference already stores `language`, so the safest implementation is to build on that state instead of adding a new dependency or changing system locale behavior.

## Impact
- UI pages: onboarding, permissions, home, FTP receive, file browser, transfer, transfer history, photo/video preview, scene presets, troubleshoot, feedback, logs, settings, dialogs, shared components, empty states, and error cards.
- ViewModel/core user-facing messages: connection, transfer, FTP, photo viewer, feedback, troubleshooting, battery optimization guidance.
- Services and notifications: transfer foreground notification and FTP foreground notification.
- Tests: unit tests for translation completeness and targeted Compose tests for dynamic language switching.
- No Room schema change.
- No new Android permission.
- No new third-party dependency.

## Decision
Implement a project-owned translation catalog with stable keys and typed accessors. Keep the current `AppLanguage` preference and `ProvideAppLanguage` composition local, but replace ad hoc inline text with calls into the catalog. For non-Compose code, provide a language-aware resolver that accepts `AppLanguage` or reads the current language through existing settings flows.

## Implementation Plan
1. Create a centralized translation model.
   - Add `ui/localization/AppStrings.kt` with stable keys grouped by domain, for example `Common.Back`, `Home.NoCamera`, `Ftp.Start`, `Transfer.ErrorNoFiles`.
   - Store translations as `LocalizedString(zh, en, ja)` values.
   - Provide:
     - `@Composable fun t(key: AppStringKey, vararg args: Any): String`
     - `fun resolveString(language: AppLanguage, key: AppStringKey, vararg args: Any): String`
   - Support formatted strings through Kotlin formatting, with tests ensuring placeholder counts match in Chinese, English, and Japanese.

2. Normalize language metadata.
   - Extend `AppLanguage` with display names:
     - Chinese: `简体中文`
     - English: `English`
     - Japanese: `日本語`
   - Validate `SettingsRepository.setLanguage(value)` so unsupported codes fall back to the default language.
   - Keep `DEFAULT_APP_LANGUAGE` unchanged unless current product behavior requires a different default.

3. Migrate Compose screens and shared components.
   - Replace `localizedText(...)` and hard-coded user-visible text in UI with translation keys.
   - Preserve stable `PixGoTestTags`; tests must not rely on translated visible text for critical controls.
   - Prioritize core flows first:
     - Permission and onboarding
     - Home and connection troubleshoot
     - FTP receive
     - File browser and transfer gallery
     - Transfer history and photo/video preview
     - Settings, feedback, logs, theme dialogs
   - Keep layout stable for longer English/Japanese strings by using max lines, wrapping, or existing responsive constraints where needed.

4. Migrate ViewModel/core user-facing text.
   - Replace `resolveText(language, ...)` with `resolveString(language, key, args...)`.
   - Keep core managers free of Compose imports.
   - For errors, prefer structured error objects or keys where existing boundaries allow it; otherwise resolve strings at the ViewModel boundary.

5. Migrate services and notifications.
   - For foreground services, resolve notification text from the stored app language instead of Android system locale.
   - Keep Android XML `strings.xml` for manifest/app label and notification channel fallback, but align values in `values`, `values-en`, and `values-ja`.

6. Translation quality pass.
   - Build a terminology glossary:
     - import / transfer / receive / camera / original / thumbnail / storage / permission / retry / diagnostic logs
   - Review all three languages for natural phrasing:
     - Chinese: concise Simplified Chinese product UI wording.
     - English: natural app UI copy, not literal Chinese structure.
     - Japanese: polite but compact Japanese UI phrasing, avoiding machine-translation word order.
   - Avoid mixing Chinese punctuation or unexplained English technical words into Japanese unless the camera/Android term is conventionally used.

7. Add validation.
   - Unit tests:
     - every key has Chinese, English, Japanese.
     - formatted placeholders are consistent across languages.
     - unsupported language codes normalize safely.
     - representative error messages resolve in all languages.
   - Compose/instrumented tests:
     - changing language preference recomposes at least Settings, Home, FTP, and Permission pages.
     - controls remain findable by test tags after language changes.
   - Static check:
     - add a lightweight test or script that fails on new `localizedText(` calls and selected hard-coded `Text("...")` patterns in `ui/screens`, except allowlisted constants/tests.

## Translation Review Criteria
- No visible fallback from Japanese to Chinese except intentionally untranslated brand names such as PixGo.
- No direct literal translations that sound unnatural to native speakers.
- Consistent labels for repeated actions such as Back, Cancel, Retry, Start, Stop, Save, Import, Transfer, Receive.
- Error messages explain what happened and what the user can do next.
- Help text stays concise and camera-user focused.

## Completion Criteria
- All application pages and shared UI components use the centralized translation catalog or Android resources for user-visible text.
- The selected app language dynamically updates visible UI without restarting the app.
- ViewModel/core user-facing messages resolve according to the selected app language.
- Notifications and foreground-service text follow the selected app language where feasible.
- Chinese, English, and Japanese translations are complete and reviewed against the glossary.
- `.\gradlew.bat :app:testDebugUnitTest --no-configuration-cache` passes.
- `.\gradlew.bat :app:assembleDebug --no-configuration-cache` passes.
- Targeted connected Android tests for language switching pass on an available device, or the final report explains why they were not run.
- Full `connectedDebugAndroidTest` status is reported honestly; known unrelated failures such as missing Room schema assets are called out separately if still present.

## Dependency Review
No new or upgraded third-party dependencies are planned. The implementation uses existing Kotlin, Compose, DataStore, Hilt, and Android resource tooling.

## Risks
- The migration touches many user-facing surfaces and can create merge conflicts or broad diffs.
- Some existing files show encoding damage in shell output; edits must use UTF-8-safe tooling and avoid partial string rewrites in corrupted sections.
- Full linguistic verification is larger than a normal coding pass; the first implementation should include a glossary and tests, then perform a focused copy review pass by domain.
