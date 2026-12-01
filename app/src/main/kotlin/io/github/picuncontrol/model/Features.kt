package io.github.picuncontrol.model

import io.github.picuncontrol.protocol.Protocol.Family

/** A control surface the app can show for a device. */
enum class Feature(val familyAOnly: Boolean = false) {
  BATTERY,
  VOLUME,
  PLAY_CONTROLS,
  GAME_MODE,
  ANC,
  EQ,
  SPATIAL,
  FIND_MY_BUDS,
  LANGUAGE,
  MIC_MODE(familyAOnly = true),
  VOLUME_LIMIT(familyAOnly = true),
  LEAK_MODE(familyAOnly = true),
  LIGHT(familyAOnly = true),
  HEATING(familyAOnly = true),
  SOMATOSENSORY(familyAOnly = true),
  HEAD_TRACKING(familyAOnly = true),
  TOUCH(familyAOnly = true),
  WEAR(familyAOnly = true),
  WINDPROOF(familyAOnly = true),
  LDAC(familyAOnly = true),
  BASS_BOOST(familyAOnly = true),
  SLEEP(familyAOnly = true),
  WALLPAPER(familyAOnly = true),
}

/**
 * Which cards to show. The official app decides this from server metadata, not
 * from a BLE capability query (`PROTOCOL.md` §4.4). We use the bundled copy of
 * that metadata, plus module titles, and leave unknown models in read-only mode.
 */
object Features {
  fun forModel(model: PicunModel?): Set<Feature> {
    if (model == null) return unknown(Family.A)

    val out = linkedSetOf(Feature.BATTERY, Feature.VOLUME, Feature.PLAY_CONTROLS)

    for (raw in model.modules) {
      val title = raw.lowercase()
      when {
        "low latency" in title -> out += Feature.GAME_MODE
        "denoise" in title || "noise reduction" in title -> out += Feature.ANC
        title == "eq" || "equalizer" in title -> out += Feature.EQ
        "find it" in title -> out += Feature.FIND_MY_BUDS
        "sleep" in title -> out += Feature.SLEEP
        "leak proof" in title || "leak-proof" in title -> out += Feature.LEAK_MODE
        "rgb" in title || "rbg" in title -> out += Feature.LIGHT
        "warm" in title -> out += Feature.HEATING
        "motion-sensing" in title || "motion control" in title || "somatosensory" in title ->
          out += Feature.SOMATOSENSORY
        "mode switching" in title || "earphone monitor" in title -> out += Feature.MIC_MODE
        "volume down" in title || "dynamic range" in title -> out += Feature.VOLUME_LIMIT
        "alarm" in title -> Unit // server-only feature
      }
    }

    if (model.spatialAudio) out += Feature.SPATIAL
    if (model.headTracking) out += Feature.HEAD_TRACKING
    if (model.voiceSwitching) out += Feature.LANGUAGE
    if (model.ldac) out += Feature.LDAC
    if (model.windproofReduction) out += Feature.WINDPROOF
    if (model.touchControls) out += Feature.TOUCH
    if (model.wearDetection) out += Feature.WEAR
    if (model.heating) out += Feature.HEATING
    if (model.enhancement) out += Feature.BASS_BOOST
    if (model.gameSound) out += Feature.GAME_MODE
    // "defer_switch" is the catalogue's latency switch (延迟开关). UNVERIFIED that it maps to the
    // 0x78 game-mode command on every model that sets it (e.g. Picun F8 Max).
    if (model.deferSwitch) out += Feature.GAME_MODE

    return filterForFamily(out, model.family)
  }

  /**
   * Unknown product: assume the common Family A feature set, but the UI keeps
   * it query-only until the user opts into experimental controls.
   */
  fun unknown(family: Family?): Set<Feature> {
    val out = linkedSetOf(
      Feature.BATTERY,
      Feature.VOLUME,
      Feature.PLAY_CONTROLS,
      Feature.GAME_MODE,
      Feature.ANC,
      Feature.EQ,
      Feature.SPATIAL,
      Feature.FIND_MY_BUDS,
      Feature.LANGUAGE,
    )
    return if (family == null) out else filterForFamily(out, family)
  }

  fun filterForFamily(features: Set<Feature>, family: Family): Set<Feature> =
    if (family == Family.B) features.filterNot { it.familyAOnly }.toSet() else features
}
