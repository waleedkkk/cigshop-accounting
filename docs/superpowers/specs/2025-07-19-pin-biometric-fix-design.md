# PIN Auto-Lock + Biometric Fallback Fix

**Date:** 2025-07-19
**Scope:** Bug fix — 2 files modified

## Problem

1. **PIN lock not enforced on resume:** `isPinLocked` is set once on startup via `LaunchedEffect(prefsLoaded)`. When the app goes to background and returns, the lock screen does not reappear. Any person with physical access can see the app data.

2. **Biometric has no PIN fallback:** `BiometricLockScreen` only shows "إعادة المحاولة". If biometric fails (wet fingers, hardware issue), the user is stuck — no way to enter PIN instead.

## Design

### Fix 1: Lifecycle Observer in AppNavigation.kt

Add a `DisposableEffect` with `LifecycleEventObserver` that watches for `Lifecycle.Event.ON_STOP`. When triggered, set `isPinLocked = true` if PIN or biometric is enabled.

**Behavior:**
- `ON_STOP` fires when app goes to background → `isPinLocked = true`
- On return, the existing PIN/biometric lock overlay shows immediately
- Normal in-app navigation (screen changes) does NOT trigger `ON_STOP`, so no false locks
- Only activates if `canPinLogin || canBiometricLogin` (respects user settings)

**Code location:** `AppNavigation.kt`, after `isPinLocked` declaration (~line 131), add:

```kotlin
val lifecycleOwner = LocalLifecycleOwner.current
DisposableEffect(lifecycleOwner, canPinLogin, canBiometricLogin) {
    val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP && (canPinLogin || canBiometricLogin)) {
            isPinLocked = true
        }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
}
```

**Imports needed:**
- `androidx.lifecycle.Lifecycle`
- `androidx.lifecycle.LifecycleEventObserver`
- `androidx.compose.ui.platform.LocalLifecycleOwner`

### Fix 2: Biometric Fallback to PIN

**BiometricLockScreen** (`PinLockScreen.kt`):
- Add `onFallbackToPin: () -> Unit` parameter
- Add "استخدم PIN بدلاً" button below the retry button
- Handle `onAuthenticationError` and `onAuthenticationFailed` in the biometric callback to show error message

**AppNavigation.kt** (lock overlay section):
- Add `var usePinFallback by remember { mutableStateOf(false) }` state
- Reset `usePinFallback = false` when `isPinLocked` becomes true
- When `canBiometricLogin && !canPinLogin` AND `usePinFallback`:
  - Show `PinLockScreen` with a temporary PIN (prompt user to set one? No — require `savedPin` to exist)
  - If user has no saved PIN but has biometric, the fallback shows a message to use phone/password login instead
- When `canBiometricLogin && canPinLogin` AND `usePinFallback`:
  - Show `PinLockScreen` directly (PIN already configured)

**Edge case:** User has biometric enabled but NO PIN set → fallback button shows `PinLockScreen` with a "set PIN in settings" message. Actually simpler: if no PIN exists, the fallback just calls `doAutoLogin()` directly (skip lock entirely since biometric was the only lock).

**Simplified logic:**

```
if (isPinLocked) {
    if (usePinFallback && savedPin.isNotEmpty()) {
        PinLockScreen(...)  // Always allow PIN fallback if PIN exists
    } else if (canBiometricLogin && !usePinFallback) {
        BiometricLockScreen(onFallbackToPin = {
            if (savedPin.isNotEmpty()) usePinFallback = true
            else { isPinLocked = false; doAutoLogin() }
        })
    } else if (canPinLogin) {
        PinLockScreen(showBiometric = canBiometricLogin, ...)
    }
}
```

## Files Changed

| File | Change |
|------|--------|
| `feature/pin/PinLockScreen.kt` | Add `onFallbackToPin` param to `BiometricLockScreen`, add fallback button, handle auth errors |
| `ui/navigation/AppNavigation.kt` | Add lifecycle observer for `ON_STOP`, add `usePinFallback` state, update lock overlay logic |

## Success Criteria

1. With PIN enabled: backgrounding app → returning shows PIN screen
2. With biometric enabled: backgrounding app → returning shows biometric prompt
3. Biometric screen shows "استخدم PIN بدلاً" button → tapping shows PIN screen
4. Normal navigation within app does NOT trigger lock
5. Build passes: `./gradlew assembleDebug`
