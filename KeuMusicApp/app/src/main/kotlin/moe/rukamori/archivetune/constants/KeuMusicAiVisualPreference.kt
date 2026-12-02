/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Visual-only preview preference
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.constants

import androidx.datastore.preferences.core.booleanPreferencesKey

/** Enables only the floating hologram renderer; it never starts voice, microphone or AI services. */
val KeuMusicAiVisualEnabledKey = booleanPreferencesKey("keumusic_ai_visual_enabled")
