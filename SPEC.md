# SecureVault - Android Security Application Specification

## Project Overview

**Project Name:** SecureVault
**Type:** Native Android Security Application
**Core Functionality:** A comprehensive security application combining Panic Mode (two-level lockdown and destructive wipe), Nuke Mode (immediate destructive wipe), and Dead Man Switch/Canary (timer-based automated escalation) for personal safety and data protection scenarios.

---

## Architecture Overview

### Technology Stack
- **Language:** Kotlin 1.9.x
- **Min SDK:** 26 (Android 8.0 Oreo)
- **Target SDK:** 34 (Android 14)
- **Build System:** Gradle 8.2 with Kotlin DSL
- **Architecture:** MVVM with Clean Architecture layers
- **Dependency Injection:** Hilt (Dagger)
- **State Management:** Kotlin Flow + StateFlow
- **Local Storage:** Encrypted SharedPreferences (AndroidX Security-Crypto)
- **Background Processing:** Foreground Services + WorkManager
- **Notifications:** NotificationManager with custom channels

### Core Components
1. **SecurityCore Module** - Encryption, vold integration, key management
2. **PanicEngine** - Two-level panic state machine
3. **NukeProtocol** - Immediate destructive wipe handler
4. **CanarySystem** - Dead man switch with timer-based escalation
5. **TriggerReceiver** - SMS, messaging app trigger handlers
6. **UIManager** - Fake UI, shortcuts, notifications
7. **ConfigManager** - Encrypted settings persistence

---

## Feature Specifications

### 1. PANIC MODE - Two-Level Security System

#### Level 1: Secure Lockdown State

**Purpose:** Move device from AFU (After First Unlock) to BFU (Before First Unlock) state while displaying fake frozen UI.

**Actions Performed:**
1. **Session Termination**
   - Kill all application processes using `SIGKILL` signals
   - Target packages: messaging apps, social media, banking apps, email clients
   - Clear app cached data via `pm clear <package>`

2. **Notification Suspension**
   - Disable all notification listeners
   - Set `NotificationManager.setInterruptionFilter()` to NONE
   - Cancel all pending notifications

3. **Biometric Revocation**
   - Disable Fingerprint/Face unlock via `KeyguardManager`
   - Force password-only authentication

4. **Background Task Suspension**
   - Cancel all `WorkManager` jobs
   - Disable background services via `adb shell appops`

5. **Storage Lock (vold Integration)**
   - Execute: `vdc volume lock primary`
   - Triggers TEE key eviction for FDE (Full Disk Encryption)
   - Device enters BFU state

6. **Fake Frozen UI Display**
   - Show generic Android home screen overlay
   - Disable all touch inputs except key sequence area
   - Display appears unresponsive/frozen
   - Animations frozen at specific frame

7. **Key Eviction**
   - Clear encryption keys from RAM
   - Evict L3 cache entries via `libcacheinfo`
   - Keys remain in TEE/Secure Element

8. **Userspace Reboot Trigger**
   - Restart system services without full hardware reboot
   - Command: `setprop ctl.restart surfaceflinger; setprop ctl.restartzygote`

9. **Work Profile Control (if available)**
   - Disable Work Profile via `DevicePolicyManager`
   - Kills all Work Profile apps instantly
   - Locks Work Profile encrypted storage

10. **Panic Timer Initialization**
    - Start configurable countdown timer (10-120 minutes)
    - When timer expires → escalate to Level 2

#### Level 2: Destructive Wipe State

**Purpose:** Irreversible cryptographic erasure of all data.

**Actions Performed:**
1. **Data Shredding**
   - Target high-value files: databases, SSH keys, session tokens
   - Use `shred` with 7-pass overwrite
   - Use `dd` with random data for sensitive directories

2. **Encryption Header Destruction**
   - Wipe LUKS/Android Metadata header
   - Command: `dd if=/dev/urandom of=/dev/block/by-name/metadata bs=512 count=2048`
   - Cryptographically erases all encrypted data

3. **Factory Reset Execution**
   - Command: `recovery --wipe_data --factory_reset`
   - Formats `/data` partition via bootloader
   - Clears all user partitions

**Escalation Triggers to Level 2:**
- Panic passcode entered twice in succession
- Nuke passcode entered
- Panic timer expires (configurable 10-120 minutes)
- USB cable detected during Level 1
- 2 incorrect passcode attempts during Level 1
- Manual power down attempt during Level 1
- Key sequence detected on fake UI

### 2. NUKE MODE - Immediate Destructive Protocol

**Purpose:** Bypass all intermediate steps, immediate full wipe.

**Actions Performed:**
1. Skip all Level 1 protocols
2. Execute immediately:
   - Encryption header wipe
   - Data partition shredding
   - Factory reset

**Triggers:**
- Nuke passcode entry
- External trigger via messaging/SMS

### 3. DEAD MAN SWITCH / CANARY SYSTEM

#### Canary Configuration
- **Check-in Interval:** Configurable (default 12 hours)
- **Warning Notifications:**
  - 1 hour before deadline (fake "app update" notification)
  - 30 minutes before deadline (fake "app update" notification)
  - 5 minutes before deadline (elevated urgency notification)

#### Notification Behavior
- **Appearance:** Generic system update notification
- **App Name:** Configurable in settings
- **Action Required:** User taps notification → PIN prompt → Canary fed
- **Timer Display:** Always visible on app startup screen

#### Dead Man Switch Escalation

**Stage 1: Warning Phase**
- Vibrate device
- Play low-level tone
- Send notifications at 60, 30, and 5 minutes
- User enters "All Clear" PIN to cancel

**Stage 2: Lockdown (Panic Level 1)**
- If warning ignored after deadline
- Execute full Level 1 protocol
- Move to BFU state
- Kill all sessions

**Stage 3: Termination (Panic Level 2)**
- If device remains in BFU/Locked state
- Secondary timer expires (30-60 minutes configurable)
- Execute full Nuke protocol
- Complete data destruction

### 4. Configuration System

#### Triggers Configuration
| Trigger Type | Supported Methods |
|--------------|-------------------|
| Panic Mode | Panic passcode, SMS keyword, Telegram/Signal/SimpleX message, Quick shortcut |
| Nuke Mode | Nuke passcode, SMS keyword, Telegram/Signal/SimpleX message, Quick shortcut |
| Test Mode | Test passcode, SMS keyword, Quick shortcut |
| Disable/Feed Canary | PIN entry, Quick shortcut |

#### Messaging App Integration
- **Supported:** Telegram, Signal, SimpleX
- **Protocol:** Incoming message parsing with encrypted keyword
- **SMS/RCS:** Native SMS receiver with keyword filtering

#### Physical Interference Detection
- **USB Cable Connection:** Triggers escalation in Level 1
- **Incorrect Passcode:** 2 attempts trigger escalation
- **Power Button Hold:** Detected as escalation trigger

#### Key Sequence Configuration
- **Length:** 5-9 sequential key presses
- **Location:** Hidden area on fake frozen UI
- **Optional:** Last key can be press-and-hold
- **Purpose:** Disable panic mode from fake UI

#### Shortcuts/Quick Panel
| Shortcut | Icon Options | Default Title |
|----------|--------------|---------------|
| Panic | Lock, Exclamation, Warning | System Update |
| Nuke | Nuclear, Explosion, Warning | System Clean |
| Test | Checkmark, Test Tube, Refresh | Diagnostics |
| Canary Toggle | Bird, Timer, Shield | Services |

---

## UI/UX Specification

### Screen 1: Main/Startup Screen
**Purpose:** Primary interface showing status and timer.

**Layout:**
- App icon (camouflaged as configured)
- Status indicator (Safe/Warning/Locked/Nuked)
- Canary timer countdown (if enabled)
- Quick action buttons (4 configurable shortcuts)
- Settings gear icon (hidden/minimized)

### Screen 2: Fake Frozen Home Screen
**Purpose:** Displayed during Panic Level 1 to appear unresponsive.

**Elements:**
- Generic Android wallpaper
- Frozen app icons
- Hidden key sequence input area
- Appears completely unresponsive to touch

### Screen 3: PIN Entry Screen
**Purpose:** Authentication for various functions.

**Types:**
- Primary PIN (unlock device)
- Panic PIN (trigger panic)
- Nuke PIN (trigger nuke)
- Canary PIN (feed canary)
- All Clear PIN (cancel warnings)

### Screen 4: Settings Screen
**Purpose:** Configuration of all app parameters.

**Sections:**
1. PIN Management
2. Canary Configuration
3. Trigger Settings
4. Shortcut Configuration
5. Escalation Rules
6. Physical Detection
7. Key Sequence Setup
8. Work Profile Settings

### Visual Design

**Color Palette:**
- Primary: #1A1A2E (Deep Navy)
- Secondary: #16213E (Dark Blue)
- Accent: #E94560 (Warning Red)
- Safe: #4CAF50 (Green)
- Warning: #FF9800 (Orange)
- Danger: #F44336 (Red)
- Text Primary: #FFFFFF
- Text Secondary: #B0B0B0

**Typography:**
- Headlines: Roboto Medium, 20sp
- Body: Roboto Regular, 16sp
- Captions: Roboto Light, 12sp
- Monospace (PIN): Roboto Mono, 24sp

**Iconography:**
- Material Design 3 icons
- Custom camouflage icons (calculator, folder, sync, etc.)
- Status indicators with animation

---

## Technical Implementation Details

### Vold Integration
```
Command: vdc volume lock primary
Response: 200 OK on success
Error: Handle gracefully if vold unavailable
```

### Key Eviction Process
1. Identify current encryption key handles
2. Request TEE key destruction
3. Clear kernel keyring entries
4. Trigger L3 cache flush

### Work Profile Control
```
DevicePolicyManager.getManager(context)
    .setProfileEnabled(deviceOwnerComponent, false)
```

### Data Shredding Commands
```bash
# File shredding
shred -n 7 -v -z /data/data/<package>/databases/*.db

# Header destruction
dd if=/dev/urandom of=/dev/block/by-name/metadata bs=512 count=2048

# Partition wipe
dd if=/dev/zero of=/dev/block/by-name/userdata bs=1M count=100
```

### Factory Reset Trigger
```java
Intent intent = new Intent("android.intent.action.FACTORY_RESET");
intent.putExtra("android.intent.extra.REASON", "SecureVault Panic");
intent.setPackage("android");
sendBroadcast(intent);
```

### Foreground Service Configuration
- Persistent notification during active protection
- High priority for panic/canary operations
- Sticky service to survive memory pressure

---

## Security Considerations

1. **No plaintext secrets stored** - All PINs hashed with PBKDF2
2. **TEE dependency** - Keys secured in hardware when available
3. **No network transmission** - All operations local
4. **Tamper detection** - Root/JB detection optional
5. **Crash resilience** - Service survives app termination

---

## Deployment Notes

- **Root Access:** Recommended for full vold/key management
- **Non-Root:** Limited functionality (software-only protection)
- **Work Profile:** Android 9+ for profile control
- **Testing:** Use emulators for destructive feature testing

---

## File Structure

```
app/
├── src/main/
│   ├── java/com/securevault/
│   │   ├── SecureVaultApp.kt
│   │   ├── di/                    # Hilt modules
│   │   ├── core/
│   │   │   ├── security/          # Encryption, vold, keys
│   │   │   ├── panic/             # Panic state machine
│   │   │   ├── nuke/              # Nuke protocol
│   │   │   └── canary/             # Canary system
│   │   ├── receivers/             # SMS, messaging handlers
│   │   ├── services/              # Foreground services
│   │   ├── ui/                    # Activities, fragments
│   │   └── config/                # Settings management
│   └── res/
│       ├── layout/
│       ├── drawable/
│       ├── values/
│       └── xml/
├── build.gradle.kts
└── AndroidManifest.xml
```
