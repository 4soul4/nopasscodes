package com.nopasscodes.config

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConfigManager @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    // PIN Management
    val primaryPinHash: Flow<String?> = dataStore.data.map { it[PRIMARY_PIN_HASH] }
    val panicPinHash: Flow<String?> = dataStore.data.map { it[PANIC_PIN_HASH] }
    val nukePinHash: Flow<String?> = dataStore.data.map { it[NUKE_PIN_HASH] }
    val canaryPinHash: Flow<String?> = dataStore.data.map { it[CANARY_PIN_HASH] }
    val allClearPinHash: Flow<String?> = dataStore.data.map { it[ALL_CLEAR_PIN_HASH] }

    // Canary Settings
    val canaryEnabled: Flow<Boolean> = dataStore.data.map { it[CANARY_ENABLED] ?: false }
    val canaryIntervalMinutes: Flow<Int> = dataStore.data.map { it[CANARY_INTERVAL] ?: 720 } // 12 hours default
    val canaryAppName: Flow<String> = dataStore.data.map { it[CANARY_APP_NAME] ?: "Services" }
    val canarySecondaryTimerMinutes: Flow<Int> = dataStore.data.map { it[CANARY_SECONDARY_TIMER] ?: 45 }

    // Panic Mode Settings
    val panicTimerMinutes: Flow<Int> = dataStore.data.map { it[PANIC_TIMER] ?: 60 }
    val escalationOnUsb: Flow<Boolean> = dataStore.data.map { it[ESCALATION_ON_USB] ?: true }
    val escalationOnWrongPasscode: Flow<Boolean> = dataStore.data.map { it[ESCALATION_ON_WRONG_PASSCODE] ?: true }
    val escalationOnPowerDown: Flow<Boolean> = dataStore.data.map { it[ESCALATION_ON_POWER_DOWN] ?: true }
    val maxWrongPasscodeAttempts: Flow<Int> = dataStore.data.map { it[MAX_WRONG_ATTEMPTS] ?: 2 }

    // Key Sequence
    val keySequenceEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_SEQUENCE_ENABLED] ?: false }
    val keySequence: Flow<String> = dataStore.data.map { it[KEY_SEQUENCE] ?: "" }
    val keySequenceLastKeyHold: Flow<Boolean> = dataStore.data.map { it[KEY_SEQUENCE_LAST_HOLD] ?: false }

    // Trigger Settings
    val smsTriggerEnabled: Flow<Boolean> = dataStore.data.map { it[SMS_TRIGGER_ENABLED] ?: true }
    val smsTriggerKeyword: Flow<String> = dataStore.data.map { it[SMS_TRIGGER_KEYWORD] ?: "secure" }
    val messagingAppEnabled: Flow<Boolean> = dataStore.data.map { it[MESSAGING_APP_ENABLED] ?: false }
    val messagingAppType: Flow<String> = dataStore.data.map { it[MESSAGING_APP_TYPE] ?: "none" } // telegram, signal, simplex
    val messagingAppKeyword: Flow<String> = dataStore.data.map { it[MESSAGING_APP_KEYWORD] ?: "secure" }

    // Target Packages
    val targetPackages: Flow<Set<String>> = dataStore.data.map {
        it[TARGET_PACKAGES]?.split(",")?.toSet() ?: DEFAULT_TARGET_PACKAGES
    }

    // Work Profile
    val workProfileEnabled: Flow<Boolean> = dataStore.data.map { it[WORK_PROFILE_ENABLED] ?: false }
    val workProfilePackage: Flow<String> = dataStore.data.map { it[WORK_PROFILE_PACKAGE] ?: "" }

    // Shortcut Settings
    val shortcutPanicEnabled: Flow<Boolean> = dataStore.data.map { it[SHORTCUT_PANIC_ENABLED] ?: true }
    val shortcutPanicTitle: Flow<String> = dataStore.data.map { it[SHORTCUT_PANIC_TITLE] ?: "System Update" }
    val shortcutPanicIcon: Flow<String> = dataStore.data.map { it[SHORTCUT_PANIC_ICON] ?: "lock" }

    val shortcutNukeEnabled: Flow<Boolean> = dataStore.data.map { it[SHORTCUT_NUKE_ENABLED] ?: true }
    val shortcutNukeTitle: Flow<String> = dataStore.data.map { it[SHORTCUT_NUKE_TITLE] ?: "System Clean" }
    val shortcutNukeIcon: Flow<String> = dataStore.data.map { it[SHORTCUT_NUKE_ICON] ?: "warning" }

    val shortcutTestEnabled: Flow<Boolean> = dataStore.data.map { it[SHORTCUT_TEST_ENABLED] ?: true }
    val shortcutTestTitle: Flow<String> = dataStore.data.map { it[SHORTCUT_TEST_TITLE] ?: "Diagnostics" }
    val shortcutTestIcon: Flow<String> = dataStore.data.map { it[SHORTCUT_TEST_ICON] ?: "settings" }

    val shortcutCanaryEnabled: Flow<Boolean> = dataStore.data.map { it[SHORTCUT_CANARY_ENABLED] ?: true }
    val shortcutCanaryTitle: Flow<String> = dataStore.data.map { it[SHORTCUT_CANARY_TITLE] ?: "Services" }
    val shortcutCanaryIcon: Flow<String> = dataStore.data.map { it[SHORTCUT_CANARY_ICON] ?: "canary" }

    // State
    val currentState: Flow<SecureVaultState> = dataStore.data.map {
        val stateValue = it[CURRENT_STATE] ?: SecureVaultState.SAFE.name
        SecureVaultState.valueOf(stateValue)
    }

    val panicLevel: Flow<Int> = dataStore.data.map { it[PANIC_LEVEL] ?: 0 }
    val canaryLastFedTime: Flow<Long> = dataStore.data.map { it[CANARY_LAST_FED_TIME] ?: 0L }
    val wrongPasscodeAttempts: Flow<Int> = dataStore.data.map { it[WRONG_PASSCODE_ATTEMPTS] ?: 0 }

    suspend fun setPrimaryPinHash(hash: String) {
        dataStore.edit { it[PRIMARY_PIN_HASH] = hash }
    }

    suspend fun setPanicPinHash(hash: String) {
        dataStore.edit { it[PANIC_PIN_HASH] = hash }
    }

    suspend fun setNukePinHash(hash: String) {
        dataStore.edit { it[NUKE_PIN_HASH] = hash }
    }

    suspend fun setCanaryPinHash(hash: String) {
        dataStore.edit { it[CANARY_PIN_HASH] = hash }
    }

    suspend fun setAllClearPinHash(hash: String) {
        dataStore.edit { it[ALL_CLEAR_PIN_HASH] = hash }
    }

    suspend fun setCanaryEnabled(enabled: Boolean) {
        dataStore.edit { it[CANARY_ENABLED] = enabled }
    }

    suspend fun setCanaryInterval(minutes: Int) {
        dataStore.edit { it[CANARY_INTERVAL] = minutes }
    }

    suspend fun setCanaryAppName(name: String) {
        dataStore.edit { it[CANARY_APP_NAME] = name }
    }

    suspend fun setCanarySecondaryTimer(minutes: Int) {
        dataStore.edit { it[CANARY_SECONDARY_TIMER] = minutes }
    }

    suspend fun setPanicTimer(minutes: Int) {
        dataStore.edit { it[PANIC_TIMER] = minutes }
    }

    suspend fun setEscalationOnUsb(enabled: Boolean) {
        dataStore.edit { it[ESCALATION_ON_USB] = enabled }
    }

    suspend fun setEscalationOnWrongPasscode(enabled: Boolean) {
        dataStore.edit { it[ESCALATION_ON_WRONG_PASSCODE] = enabled }
    }

    suspend fun setEscalationOnPowerDown(enabled: Boolean) {
        dataStore.edit { it[ESCALATION_ON_POWER_DOWN] = enabled }
    }

    suspend fun setMaxWrongPasscodeAttempts(attempts: Int) {
        dataStore.edit { it[MAX_WRONG_ATTEMPTS] = attempts }
    }

    suspend fun setKeySequenceEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SEQUENCE_ENABLED] = enabled }
    }

    suspend fun setKeySequence(sequence: String) {
        dataStore.edit { it[KEY_SEQUENCE] = sequence }
    }

    suspend fun setKeySequenceLastKeyHold(hold: Boolean) {
        dataStore.edit { it[KEY_SEQUENCE_LAST_HOLD] = hold }
    }

    suspend fun setSmsTriggerEnabled(enabled: Boolean) {
        dataStore.edit { it[SMS_TRIGGER_ENABLED] = enabled }
    }

    suspend fun setSmsTriggerKeyword(keyword: String) {
        dataStore.edit { it[SMS_TRIGGER_KEYWORD] = keyword }
    }

    suspend fun setMessagingAppEnabled(enabled: Boolean) {
        dataStore.edit { it[MESSAGING_APP_ENABLED] = enabled }
    }

    suspend fun setMessagingAppType(type: String) {
        dataStore.edit { it[MESSAGING_APP_TYPE] = type }
    }

    suspend fun setMessagingAppKeyword(keyword: String) {
        dataStore.edit { it[MESSAGING_APP_KEYWORD] = keyword }
    }

    suspend fun setTargetPackages(packages: Set<String>) {
        dataStore.edit { it[TARGET_PACKAGES] = packages.joinToString(",") }
    }

    suspend fun setWorkProfileEnabled(enabled: Boolean) {
        dataStore.edit { it[WORK_PROFILE_ENABLED] = enabled }
    }

    suspend fun setWorkProfilePackage(packageName: String) {
        dataStore.edit { it[WORK_PROFILE_PACKAGE] = packageName }
    }

    suspend fun setShortcutPanicTitle(title: String) {
        dataStore.edit { it[SHORTCUT_PANIC_TITLE] = title }
    }

    suspend fun setShortcutPanicIcon(icon: String) {
        dataStore.edit { it[SHORTCUT_PANIC_ICON] = icon }
    }

    suspend fun setShortcutNukeTitle(title: String) {
        dataStore.edit { it[SHORTCUT_NUKE_TITLE] = title }
    }

    suspend fun setShortcutNukeIcon(icon: String) {
        dataStore.edit { it[SHORTCUT_NUKE_ICON] = icon }
    }

    suspend fun setShortcutTestTitle(title: String) {
        dataStore.edit { it[SHORTCUT_TEST_TITLE] = title }
    }

    suspend fun setShortcutTestIcon(icon: String) {
        dataStore.edit { it[SHORTCUT_TEST_ICON] = icon }
    }

    suspend fun setShortcutCanaryTitle(title: String) {
        dataStore.edit { it[SHORTCUT_CANARY_TITLE] = title }
    }

    suspend fun setShortcutCanaryIcon(icon: String) {
        dataStore.edit { it[SHORTCUT_CANARY_ICON] = icon }
    }

    suspend fun setCurrentState(state: SecureVaultState) {
        dataStore.edit { it[CURRENT_STATE] = state.name }
    }

    suspend fun setPanicLevel(level: Int) {
        dataStore.edit { it[PANIC_LEVEL] = level }
    }

    suspend fun setCanaryLastFedTime(time: Long) {
        dataStore.edit { it[CANARY_LAST_FED_TIME] = time }
    }

    suspend fun incrementWrongPasscodeAttempts() {
        dataStore.edit { prefs ->
            val current = prefs[WRONG_PASSCODE_ATTEMPTS] ?: 0
            prefs[WRONG_PASSCODE_ATTEMPTS] = current + 1
        }
    }

    suspend fun resetWrongPasscodeAttempts() {
        dataStore.edit { it[WRONG_PASSCODE_ATTEMPTS] = 0 }
    }

    companion object {
        // PIN Hashes
        private val PRIMARY_PIN_HASH = stringPreferencesKey("primary_pin_hash")
        private val PANIC_PIN_HASH = stringPreferencesKey("panic_pin_hash")
        private val NUKE_PIN_HASH = stringPreferencesKey("nuke_pin_hash")
        private val CANARY_PIN_HASH = stringPreferencesKey("canary_pin_hash")
        private val ALL_CLEAR_PIN_HASH = stringPreferencesKey("all_clear_pin_hash")

        // Canary Settings
        private val CANARY_ENABLED = booleanPreferencesKey("canary_enabled")
        private val CANARY_INTERVAL = intPreferencesKey("canary_interval_minutes")
        private val CANARY_APP_NAME = stringPreferencesKey("canary_app_name")
        private val CANARY_SECONDARY_TIMER = intPreferencesKey("canary_secondary_timer_minutes")
        private val CANARY_LAST_FED_TIME = longPreferencesKey("canary_last_fed_time")

        // Panic Settings
        private val PANIC_TIMER = intPreferencesKey("panic_timer_minutes")
        private val ESCALATION_ON_USB = booleanPreferencesKey("escalation_on_usb")
        private val ESCALATION_ON_WRONG_PASSCODE = booleanPreferencesKey("escalation_on_wrong_passcode")
        private val ESCALATION_ON_POWER_DOWN = booleanPreferencesKey("escalation_on_power_down")
        private val MAX_WRONG_ATTEMPTS = intPreferencesKey("max_wrong_attempts")
        private val WRONG_PASSCODE_ATTEMPTS = intPreferencesKey("wrong_passcode_attempts")

        // Key Sequence
        private val KEY_SEQUENCE_ENABLED = booleanPreferencesKey("key_sequence_enabled")
        private val KEY_SEQUENCE = stringPreferencesKey("key_sequence")
        private val KEY_SEQUENCE_LAST_HOLD = booleanPreferencesKey("key_sequence_last_hold")

        // Triggers
        private val SMS_TRIGGER_ENABLED = booleanPreferencesKey("sms_trigger_enabled")
        private val SMS_TRIGGER_KEYWORD = stringPreferencesKey("sms_trigger_keyword")
        private val MESSAGING_APP_ENABLED = booleanPreferencesKey("messaging_app_enabled")
        private val MESSAGING_APP_TYPE = stringPreferencesKey("messaging_app_type")
        private val MESSAGING_APP_KEYWORD = stringPreferencesKey("messaging_app_keyword")

        // Target Packages
        private val TARGET_PACKAGES = stringPreferencesKey("target_packages")

        // Work Profile
        private val WORK_PROFILE_ENABLED = booleanPreferencesKey("work_profile_enabled")
        private val WORK_PROFILE_PACKAGE = stringPreferencesKey("work_profile_package")

        // Shortcuts
        private val SHORTCUT_PANIC_ENABLED = booleanPreferencesKey("shortcut_panic_enabled")
        private val SHORTCUT_PANIC_TITLE = stringPreferencesKey("shortcut_panic_title")
        private val SHORTCUT_PANIC_ICON = stringPreferencesKey("shortcut_panic_icon")
        private val SHORTCUT_NUKE_ENABLED = booleanPreferencesKey("shortcut_nuke_enabled")
        private val SHORTCUT_NUKE_TITLE = stringPreferencesKey("shortcut_nuke_title")
        private val SHORTCUT_NUKE_ICON = stringPreferencesKey("shortcut_nuke_icon")
        private val SHORTCUT_TEST_ENABLED = booleanPreferencesKey("shortcut_test_enabled")
        private val SHORTCUT_TEST_TITLE = stringPreferencesKey("shortcut_test_title")
        private val SHORTCUT_TEST_ICON = stringPreferencesKey("shortcut_test_icon")
        private val SHORTCUT_CANARY_ENABLED = booleanPreferencesKey("shortcut_canary_enabled")
        private val SHORTCUT_CANARY_TITLE = stringPreferencesKey("shortcut_canary_title")
        private val SHORTCUT_CANARY_ICON = stringPreferencesKey("shortcut_canary_icon")

        // State
        private val CURRENT_STATE = stringPreferencesKey("current_state")
        private val PANIC_LEVEL = intPreferencesKey("panic_level")

        val DEFAULT_TARGET_PACKAGES = setOf(
            "com.whatsapp",
            "com.facebook.katana",
            "com.facebook.orca",
            "com.instagram.android",
            "com.twitter.android",
            "com.google.android.gm",
            "com.google.android.apps.photos",
            "com.snapchat.android",
            "org.telegram.messenger",
            "org.thoughtcrime.securesms",
            "eu.faircode.email",
            "com.bank.account"
        )
    }
}

enum class SecureVaultState {
    SAFE,
    WARNING,
    LOCKED,
    NUKED
}
