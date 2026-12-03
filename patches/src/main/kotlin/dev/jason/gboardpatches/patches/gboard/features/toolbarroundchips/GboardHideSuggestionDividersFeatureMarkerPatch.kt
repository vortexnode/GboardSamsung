package dev.jason.gboardpatches.patches.gboard.features.toolbarroundchips

import app.morphe.patcher.patch.resourcePatch
import dev.jason.gboardpatches.patches.gboard.features.featureflags.applyFeatureMarker
import dev.jason.gboardpatches.patches.shared.Constants.COMPATIBILITY_GBOARD

internal val gboardHideSuggestionDividersFeatureMarkerPatch = resourcePatch(
    description = "Marks Hide Suggestion Dividers as patched in the target APK for the shared settings UI.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)

    finalize {
        applyFeatureMarker(HIDE_SUGGESTION_DIVIDERS_FEATURE_MARKER_NAME)
    }
}

private const val HIDE_SUGGESTION_DIVIDERS_FEATURE_MARKER_NAME =
    "dev.jason.gboardpatches.feature.hide_suggestion_dividers"
