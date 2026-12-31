package com.pureraw.cam

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

data class LookProfile(
    val id: String,
    val code: String,
    val title: String,
    val description: String,
    val lutAssetPath: String? = null,
    val defaultIntensity: Float = 1.0f,
    val defaultGrain: Float = 0.03f,
    val defaultVignette: Float = 0.15f,
    val isMonochrome: Boolean = false
)

data class LensPreset(
    val id: String,
    val code: String,          // Short dial code
    val name: String,          // Full optical name
    val focalLengthMm: Float,  // Passed to uFocalLength
    val maxAperture: Float,    // Wide-open f-stop
    val defaultAperture: Float,
    val catEyeStrength: Float  // Optical mechanical vignetting
)

object LensPresets {
    val ALL: List<LensPreset> = listOf(
        LensPreset(
            id = "slx28",
            code = "28 SLX",
            name = "Summilux-M 28 f/1.4 ASPH.",
            focalLengthMm = 28f,
            maxAperture = 1.4f,
            defaultAperture = 1.4f,
            catEyeStrength = 0.28f
        ),
        LensPreset(
            id = "slx35",
            code = "35 SLX",
            name = "Summilux-M 35 f/1.4 ASPH.",
            focalLengthMm = 35f,
            maxAperture = 1.4f,
            defaultAperture = 1.4f,
            catEyeStrength = 0.30f
        ),
        LensPreset(
            id = "ntx50",
            code = "50 NTX",
            name = "Noctilux-M 50 f/1.2 ASPH.",
            focalLengthMm = 50f,
            maxAperture = 1.2f,
            defaultAperture = 1.2f,
            catEyeStrength = 0.45f
        ),
        LensPreset(
            id = "tly135",
            code = "135 TLY",
            name = "APO-Telyt-M 135 f/3.4",
            focalLengthMm = 135f,
            maxAperture = 3.4f,
            defaultAperture = 3.4f,
            catEyeStrength = 0.18f
        )
    )

    val APERTURE_STOPS: List<Float> = listOf(1.2f, 1.4f, 2.0f, 2.8f, 3.4f, 4.0f, 5.6f, 8.0f, 11.0f, 16.0f)

    fun byId(id: String): LensPreset = ALL.firstOrNull { it.id == id } ?: ALL.first()
}

object Looks {
    const val LUT_SIZE = 32 // 32x32x32 procedural cube; swap to 64 for .cube assets

    val ALL: List<LookProfile> = listOf(
        LookProfile(
            id = "std",
            code = "LEICA STD",
            title = "Standard",
            description = "Balanced neutral tone curve with faithful natural color rendition.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.01f,
            defaultVignette = 0.10f
        ),
        LookProfile(
            id = "viv",
            code = "LEICA VIV",
            title = "Vivid",
            description = "Rich saturation, crisp micro-contrast, and punchy primary colors.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.01f,
            defaultVignette = 0.14f
        ),
        LookProfile(
            id = "nat",
            code = "LEICA NAT",
            title = "Natural",
            description = "Soft highlight roll-off, understated saturation, and honest skin tones.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.02f,
            defaultVignette = 0.12f
        ),
        LookProfile(
            id = "cls",
            code = "LEICA CLS",
            title = "Classic",
            description = "Warm analog-inspired tones with deep shadows and gentle highlights.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.045f,
            defaultVignette = 0.24f
        ),
        LookProfile(
            id = "cnt",
            code = "LEICA CNT",
            title = "Contemporary",
            description = "Modern muted greens and cool shadows with crisp editorial clarity.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.025f,
            defaultVignette = 0.18f
        ),
        LookProfile(
            id = "etn",
            code = "LEICA ETN",
            title = "Eternal",
            description = "Cinematic faded blacks, teal shadows, and warm golden highlights.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.04f,
            defaultVignette = 0.22f
        ),
        LookProfile(
            id = "bw_nat",
            code = "LEICA BW NAT",
            title = "B&W Natural",
            description = "Balanced silver-gelatin monochrome with rich midtone separation.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.04f,
            defaultVignette = 0.20f,
            isMonochrome = true
        ),
        LookProfile(
            id = "bw_hc",
            code = "LEICA BW HC",
            title = "B&W High Contrast",
            description = "Dramatic deep blacks, bright crisp whites, and gritty reportage edge.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.06f,
            defaultVignette = 0.28f,
            isMonochrome = true
        ),
        LookProfile(
            id = "blu",
            code = "LEICA BLU",
            title = "Blue / Cyanotype",
            description = "Cool Prussian-blue toned monochrome inspired by classic cyanotype prints.",
            defaultIntensity = 1.0f,
            defaultGrain = 0.05f,
            defaultVignette = 0.26f,
            isMonochrome = true
        )
    )

    fun byId(id: String): LookProfile = ALL.firstOrNull { it.id == id } ?: ALL.first()

    fun buildProceduralLutBuffer(look: LookProfile, size: Int = LUT_SIZE): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(size * size * size * 3)
            .order(ByteOrder.nativeOrder())

        for (bIdx in 0 until size) {
            val b0 = bIdx.toFloat() / (size - 1)
            for (gIdx in 0 until size) {
                val g0 = gIdx.toFloat() / (size - 1)
                for (rIdx in 0 until size) {
                    val r0 = rIdx.toFloat() / (size - 1)
                    val (r, g, b) = applyLookMath(look.id, r0, g0, b0)
                    buffer.put((r.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buffer.put((g.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buffer.put((b.coerceIn(0f, 1f) * 255f).toInt().toByte())
                }
            }
        }
        buffer.flip()
        return buffer
    }

    private fun sCurve(x: Float, strength: Float): Float {
        val c = x.coerceIn(0f, 1f)
        val curved = c * c * (3f - 2f * c)
        return c + (curved - c) * strength
    }

    private fun saturate(r: Float, g: Float, b: Float, amount: Float): Triple<Float, Float, Float> {
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return Triple(
            luma + (r - luma) * amount,
            luma + (g - luma) * amount,
            luma + (b - luma) * amount
        )
    }

    private fun applyLookMath(id: String, r0: Float, g0: Float, b0: Float): Triple<Float, Float, Float> {
        return when (id) {
            "viv" -> {
                val r = sCurve(r0, 0.45f)
                val g = sCurve(g0, 0.45f)
                val b = sCurve(b0, 0.45f)
                saturate(r, g, b, 1.24f)
            }
            "nat" -> {
                val r = r0.pow(0.97f)
                val g = g0.pow(0.98f)
                val b = b0.pow(0.99f)
                saturate(r, g, b, 0.90f)
            }
            "cls" -> {
                val (sr, sg, sb) = saturate(
                    sCurve(r0, 0.40f) * 1.04f,
                    sCurve(g0, 0.35f) * 1.00f,
                    sCurve(b0, 0.35f) * 0.92f,
                    0.88f
                )
                Triple(sr + 0.02f * (1f - sr), sg + 0.01f * (1f - sg), sb)
            }
            "cnt" -> {
                val (sr, sg, sb) = saturate(
                    sCurve(r0, 0.30f),
                    sCurve(g0, 0.30f) * 0.98f,
                    sCurve(b0, 0.32f) * 1.03f,
                    0.82f
                )
                Triple(sr, sg, sb + 0.025f * (1f - sb))
            }
            "etn" -> {
                val r = 0.04f + sCurve(r0, 0.28f) * 0.94f
                val g = 0.04f + sCurve(g0, 0.26f) * 0.94f
                val b = 0.05f + sCurve(b0, 0.24f) * 0.90f
                val (sr, sg, sb) = saturate(r * 1.03f, g * 1.01f, b * 0.97f, 0.85f)
                Triple(sr, sg, sb)
            }
            "bw_nat" -> {
                val luma = sCurve(0.299f * r0 + 0.587f * g0 + 0.114f * b0, 0.25f)
                Triple(luma, luma, luma)
            }
            "bw_hc" -> {
                val luma = sCurve(0.25f * r0 + 0.65f * g0 + 0.10f * b0, 0.82f)
                Triple(luma, luma, luma)
            }
            "blu" -> {
                val luma = sCurve(0.25f * r0 + 0.55f * g0 + 0.20f * b0, 0.45f)
                Triple(luma * 0.62f, luma * 0.84f, (luma * 1.16f + 0.04f).coerceAtMost(1f))
            }
            else -> { // std
                Triple(sCurve(r0, 0.15f), sCurve(g0, 0.15f), sCurve(b0, 0.15f))
            }
        }
    }
}
