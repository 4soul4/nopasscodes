# [NO]passcodes - Android Security Application

![Neon Gradient Theme](https://img.shields.io/badge/Theme-Neon%20Pink%20%E2%87%84%20Purple%20%E2%87%84%20Blue-FF10F0?style=for-the-badge)

A powerful Android security application combining Panic Mode, Nuke Mode, and Dead Man Switch (Canary) functionality. Designed for personal safety, device protection, and emergency data destruction.

## 🎨 Features

### 🔐 PANIC MODE (Two-Level Security)

**Level 1 - Secure Lockdown:**
- Terminates all active sessions (messaging, social media, banking apps)
- Suspends all notifications
- Revokes biometric authentication
- Suspends background tasks via WorkManager
- Displays fake "frozen" Android home screen
- Locks storage via `vdc volume lock` (AFU → BFU transition)
- Clears encryption keys from RAM
- Starts configurable timer for Level 2 escalation

**Level 2 - Destructive Wipe:**
- 7-pass data shredding on sensitive files
- Encryption header destruction (LUKS/Android metadata)
- Factory reset via DevicePolicyManager

### 💣 NUKE MODE
- Immediate full wipe (bypasses Level 1)
- Encryption header destruction
- Complete data partition wipe

### 🐦 DEAD MAN SWITCH / CANARY

**Canary System:**
- Configurable check-in interval (default: 12 hours)
- Fake "System Update" notifications at 60, 30, and 5 minutes
- Timer always visible on main screen
- Feeding requires PIN entry

**Staged Escalation:**
1. **Warning**: Vibration + notifications
2. **Lockdown**: Panic Level 1 activation
3. **Termination**: Panic Level 2 (Nuke)

### ⚙️ CONFIGURATION

| Feature | Options |
|---------|---------|
| **PINs** | Primary, Panic, Nuke, Canary, All Clear |
| **Triggers** | SMS keyword, Telegram/Signal/SimpleX |
| **Physical Detection** | USB connection, wrong passcode, power down |
| **Key Sequence** | 5-9 key pattern (with optional hold) |
| **Shortcuts** | 4 customizable buttons with icons |
| **Icons** | Lock, Warning, Calculator, Folder, Sync, etc. |

## 🛠️ Installation & Setup

### Prerequisites

- **Android Studio** Hedgehog (2023.1.1) or newer
- **Android SDK** 34 (API Level 34)
- **JDK** 17 or higher
- **Android Device** with USB debugging enabled (for testing)

### Step 1: Clone & Import

```bash
# Clone the repository
git clone https://github.com/yourusername/nopasscodes.git
cd nopasscodes
```

Open Android Studio → File → Open → Select the `nopasscodes` folder

### Step 2: Configure SDK

Create `local.properties` in the project root:

```properties
sdk.dir=/path/to/your/android/sdk
```

Or set environment variable:

```bash
export ANDROID_HOME=/path/to/your/android/sdk
```

### Step 3: Sync & Build

1. **Android Studio**: File → Sync Project with Gradle Files
2. Wait for dependency resolution
3. Build → Build Bundle(s) / APK(s) → Build APK(s)

### Step 4: Install on Device

```bash
# Connect device via USB and enable USB debugging
adb install app/build/outputs/apk/debug/app-debug.apk
```

### Step 5: Initial Setup

1. Launch **[NO]passcodes** from app drawer
2. Go to **Settings** (gear icon)
3. Set up PINs:
   - **Primary PIN**: Unlocks device / disables panic
   - **Panic PIN**: Triggers Panic Mode
   - **Nuke PIN**: Triggers immediate wipe
   - **Canary PIN**: Feeds the canary timer
4. Enable **Device Admin** when prompted
5. (Optional) Configure SMS triggers, canary settings, etc.

## 📱 Usage Guide

### Quick Actions (Main Screen)

| Button | Action |
|--------|--------|
| **Lock** | Activate Panic Mode (Level 1) |
| **Wipe** | Immediate Nuke (Level 2) |
| **Test** | Test mode (no destructive action) |
| **Timer** | Toggle Canary On/Off |

### PIN Entry

- **Primary PIN**: Enter from frozen screen to unlock
- **Panic PIN**: Enter twice to escalate to Level 2
- **Nuke PIN**: Immediate full wipe
- **Canary PIN**: Reset the check-in timer

### Canary Timer

- Timer displays on main screen when enabled
- Notifications appear at configured intervals
- Tap notification → Enter Canary PIN → Timer resets

### SMS Triggers

Send SMS with keyword:
```
secure panic    → Trigger Panic Mode
secure nuke     → Trigger Nuke Mode
secure feed     → Feed Canary
secure disable  → Disable Panic
```

## 🔒 Security Features

### AFU → BFU Transition
- Device moves from "After First Unlock" to "Before First Unlock"
- Encryption keys evicted from RAM
- Data becomes unreadable without Primary PIN

### Key Eviction
- Keys cleared from RAM and L3 cache
- Keys remain in TEE/Secure Element for recovery with Primary PIN

### Physical Interference Detection
- USB cable connected during Lockdown → Escalates to Level 2
- 2 wrong passcode attempts → Escalates to Level 2
- Power button hold → Escalates to Level 2

### Hidden Key Sequence
- Configure 5-9 key pattern on frozen screen
- Optional: Last key must be held
- Disables panic mode if entered correctly

## 🎨 Customization

### Icon Options

Camouflage icons available:
- Lock / Warning / Shield
- Calculator / Folder / Sync
- Camera / Calendar / Notes
- Settings / Tools

### App Name

Rename the app by changing:
1. `app_name` in `strings.xml`
2. Shortcut titles in settings

## ⚠️ Important Warnings

1. **Test First**: Always test on emulator before real device
2. **Root Access**: Full vold integration requires root
3. **Work Profile**: Android 9+ required for profile control
4. **No Recovery**: Once Nuke Mode executes, data cannot be recovered

## 📁 Project Structure

```
app/
├── src/main/
│   ├── java/com/securevault/
│   │   ├── SecureVaultApp.kt          # Application class
│   │   ├── di/                        # Hilt dependency injection
│   │   ├── config/                    # Settings management
│   │   ├── core/
│   │   │   ├── security/             # Vold, encryption, key management
│   │   │   ├── panic/                 # Panic Mode state machine
│   │   │   ├── nuke/                  # Nuke Protocol
│   │   │   └── canary/                # Dead Man Switch
│   │   ├── receivers/                  # SMS, USB, Boot receivers
│   │   ├── services/                  # Foreground services
│   │   └── ui/                        # Activities and layouts
│   └── res/
│       ├── layout/                    # UI layouts
│       ├── drawable/                  # Icons and backgrounds
│       ├── values/                    # Strings, colors, themes
│       └── xml/                       # Shortcuts, config files
├── build.gradle.kts
└── AndroidManifest.xml
```

## 🔧 Build Commands

```bash
# Debug build
./gradlew assembleDebug

# Release build (requires signing config)
./gradlew assembleRelease

# Clean build
./gradlew clean

# Build with dependencies
./gradlew assembleDebug --refresh-dependencies
```

## 📋 Requirements

| Component | Minimum | Recommended |
|-----------|---------|-------------|
| Android SDK | 26 (Android 8.0) | 34 (Android 14) |
| Kotlin | 1.9.x | 1.9.21 |
| Gradle | 8.2 | 8.2 |
| JDK | 17 | 17 |

## 🐛 Troubleshooting

### Build Fails - SDK Not Found
```bash
# Set ANDROID_HOME
export ANDROID_HOME=/opt/android-sdk
```

### App Crashes on Launch
- Check Logcat for errors: `adb logcat | grep [NO]passcodes`
- Ensure Device Admin is enabled in Settings

### Panic Mode Not Working
- Grant required permissions
- Enable Device Admin
- For full vold support, root device required

### Canary Notifications Not Appearing
- Check notification permissions
- Ensure app is not battery optimized
- Verify canary is enabled in settings

## 📄 License

This project is for **educational and personal security purposes only**. The developers are not responsible for misuse of this software.

## 🙏 Acknowledgments

- Inspired by Wasted and Duress Android applications
- Built with Material Design 3
- Uses AndroidX Security-Crypto for encrypted storage

---

**Stay Safe** 🛡️ | **Protect Your Data** 🔐 | **[NO]passcodes** 🚀
