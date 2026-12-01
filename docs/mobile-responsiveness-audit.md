# Mobile responsiveness audit

## Scope and confidence

This is a source-level audit of the Android app as it exists in this checkout. It identifies likely risk areas for device-size, font-scale, keyboard, system-bar, and window-resizing problems. These are investigation priorities, not confirmed visual defects: there are no supplied device screenshots, dimensions, or reproduction steps, and source inspection alone cannot prove clipping or overlap.

The app is predominantly Jetpack Compose, with some custom Android `View` screens. There are 285 Kotlin files under the app package and only two XML layouts, so fixing XML alone would miss most screens. The module targets SDK 36 and supports API 28+ (`app/build.gradle.kts`).

## Highest-priority investigation areas

1. **System bars and cutouts across Activities.** Many Activities explicitly call `WindowCompat.setDecorFitsSystemWindows(window, true)` while some screens use `false` and add Compose inset modifiers. With target SDK 36, Android 15+ forces edge-to-edge and Android 16 removes the opt-out. Audit each Activity root for status/navigation/cutout protection, especially bottom actions, full-bleed headers, and screens using Android Views. Relevant examples include `MainActivity` (false; custom Views and explicit inset handling), `ProfileActivity` (false; status/navigation padding), `Step_OneCreateClubActivity` (false), and `ScorecardActivity` / `StartMatchActivity` (true). Do not assume the per-Activity setting alone guarantees safe layout on current Android versions.

2. **Short-height and keyboard behavior in multi-step forms.** The tournament registration and requirements screens use vertical scrolling and `imePadding`, which is a useful base pattern. Other input flows need the same audit, including club creation/verification, team creation/player addition, signup/phone auth, and match setup. Check that focused fields scroll into view, submit controls remain reachable, and bottom navigation/actions do not consume the reduced keyboard viewport. Only the launcher Activity declares `windowSoftInputMode="adjustResize"` in the manifest, so verify the actual behavior in each Activity rather than presuming a shared setting.

3. **Large fixed-height visual blocks.** Several screens contain sizable fixed-height cards or spacers. These may be intentional art proportions but are high risk on compact or landscape windows: `ClubLandingActivity` uses 350dp and 250dp blocks; `TournamentRegistrationActivity` uses 156dp hero content; `TournamentRequirementsActivity` uses 178dp hero content; `TossActivity` includes 120dp spacer and 140dp/128dp visual blocks; `XtremeMediaScreen` uses a 186dp feature block. Check these under 640dp window height, large font settings, and landscape before changing them.

4. **Custom-drawn onboarding/auth screens.** `OnboardingScreenView` is a custom Canvas-style Android `View` and responds to size changes, but its hand-positioned artwork and text layouts need visual checks at narrow widths, short heights, display cutouts, and increased font scale. Review `SignupScreenView`, `LoginScreenView`, `OtpVerificationScreenView`, and `SportSelectionView` similarly because these use native view-based composition/insets.

5. **Dense data and horizontal content.** Scoring tables, leaderboard columns, tournament/team stats, and pill filters can overflow at narrow widths or larger font scales. Some content intentionally uses `horizontalScroll` (for example leaderboard data and tournament form options); verify that essential labels and controls remain discoverable and that there is a clear affordance for scrolling. Prefer a responsive reflow or intentionally scrollable table where information density requires it.

6. **Legacy width calculations.** `HomeScreenView.kt` computes available card width from `resources.displayMetrics.widthPixels` and clamps it to a 280dp minimum. Verify this in split-screen, foldable panes, and large-screen windows: physical display width is not always the current app window width, and a 280dp minimum may exceed a narrow pane.

## Recommended remediation sequence

1. Build an Activity-to-root-screen inventory and classify each root as Compose, custom View, or mixed. Record scroll containers, bottom actions, text fields, and inset strategy.
2. Establish shared rules for insets and viewport sizing. For Compose, use available constraints/window size rather than physical display dimensions; keep scrollable content scrollable; account for IME and system bars at the correct container boundary.
3. Fix and validate one representative flow in each family (auth, forms, match setup, scoring/data, profile/home), then apply the verified pattern to sibling screens.
4. Test compact phone, standard phone, large phone, tablet/foldable, split-screen/resized window, portrait and landscape where supported, gesture and three-button navigation, keyboard open, and font/display scale at 1.0x and 1.3x. Record device/API, window dp size, density, font scale, and screenshots for each issue.
5. Prioritize verified blocked actions, clipped content, overlap, or unreachable controls; treat aesthetic spacing differences as lower severity.

## Evidence to collect before editing individual screens

For each reported defect, capture the screen name and navigation path, device/model or emulator profile, Android API, orientation, app-window width/height in dp, font scale, navigation mode, keyboard state, and a screenshot. This avoids treating intentional fixed-size art or horizontal tables as bugs and makes fixes reproducible.

## Platform references

- Android's [edge-to-edge guide](https://developer.android.com/develop/ui/views/layout/edge-to-edge) says target SDK 35+ apps run edge-to-edge on Android 15+, requiring inset handling.
- The [Compose window insets guide](https://developer.android.com/develop/ui/compose/system/insets) explains protecting content from system UI and IME using insets.
- Android's [adaptive app guidance](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes) recommends using the current window size class as the window changes, including rotation, fold/unfold, and multi-window.
- Android's [Android 16 behavior changes](https://developer.android.com/about/versions/16/behavior-changes-16) state that the edge-to-edge opt-out is disabled for apps targeting API 36.
