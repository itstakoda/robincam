package com.pureraw.cam

import android.graphics.ColorMatrix

/**
 * Rough viewfinder stand-in for each Look (saturation, contrast, tint). The saved JPEG is graded
 * by GlRenderer; a live GL preview is not built yet. RAW/DNG is never affected.
 */
fun LookProfile.previewMatrix(): ColorMatrix {
    val (saturation, contrast) = when (id) {
        "viv" -> 1.24f to 1.12f
        "nat" -> 0.90f to 1.00f
        "cls" -> 0.88f to 1.10f
        "cnt" -> 0.82f to 1.07f
        "etn" -> 0.85f to 0.93f
        "bw_nat" -> 0f to 1.06f
        "bw_hc" -> 0f to 1.35f
        "blu" -> 0f to 1.10f
        else -> 1.00f to 1.04f
    }
    val (r, g, b) = when (id) {
        "cls" -> Triple(1.04f, 1.00f, 0.92f)
        "cnt" -> Triple(1.00f, 0.98f, 1.03f)
        "etn" -> Triple(1.03f, 1.01f, 0.97f)
        "blu" -> Triple(0.62f, 0.84f, 1.16f)
        else -> Triple(1f, 1f, 1f)
    }
    val t = 128f * (1f - contrast)
    return ColorMatrix().apply {
        setSaturation(saturation)
        postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast * r, 0f, 0f, 0f, t * r,
                    0f, contrast * g, 0f, 0f, t * g,
                    0f, 0f, contrast * b, 0f, t * b,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
}
