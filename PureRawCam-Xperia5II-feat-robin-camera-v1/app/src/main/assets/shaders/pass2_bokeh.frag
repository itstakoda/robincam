#version 300 es
precision highp float;

in vec2 vTexCoord;
out vec4 FragColor;

uniform sampler2D uColorTexture;      // Output from Pass 1 (3D LUT + grain)
uniform sampler2D uDepthTexture;      // Non-blocking LiteRT depth/subject mask (0.0=near, 1.0=far)
uniform vec2 uFocusTarget;            // Normalized tap-to-focus UV (default 0.5, 0.5)
uniform vec2 uTexelSize;              // 1.0 / vec2(width, height)
uniform float uFocalLength;           // Simulated focal length in mm (28, 35, 50, 135)
uniform float uVirtualAperture;       // f/1.2 to f/16
uniform float uMaxAperture;           // Lens max wide aperture (e.g. 1.2, 1.4, 3.4)
uniform float uCatEyeVignette;        // 0.0 to 0.55 radial mechanical vignetting strength
uniform float uApertureModeEnabled;   // 1.0 = active, 0.0 = bypass straight to Pass 1 output
uniform float uBlurScale;             // 1.0 at 1440 px long side, so blur looks the same at any size
uniform int uDepthTurns;              // Quarter turns (clockwise) from the depth map to this image

// uDepthTexture and uFocusTarget are in sensor orientation; the JPEG pixels may be rotated.
vec2 toDepthUV(vec2 uv) {
    if (uDepthTurns == 1) return vec2(uv.y, 1.0 - uv.x);
    if (uDepthTurns == 2) return 1.0 - uv;
    if (uDepthTurns == 3) return vec2(1.0 - uv.y, uv.x);
    return uv;
}

float computeLuminance(vec3 color) {
    return dot(color, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    vec4 centerColor = texture(uColorTexture, vTexCoord);

    if (uApertureModeEnabled < 0.5) {
        FragColor = centerColor;
        return;
    }

    float currentDepth = max(texture(uDepthTexture, toDepthUV(vTexCoord)).r, 0.05);
    float targetDepth  = max(texture(uDepthTexture, uFocusTarget).r, 0.05);

    // 1. Circle of Confusion (CoC) derived from depth difference, focal length, and virtual aperture
    float depthDifference = abs(currentDepth - targetDepth);
    float denom = max(uVirtualAperture * max(targetDepth, 0.15), 0.1);
    float coc = (depthDifference / currentDepth) * ((uFocalLength * uFocalLength * 0.0012) / denom);

    // Gentle ramp for natural f/1.4 - f/4 falloff; clamp max radius to avoid mushy edges
    float blurRadius = smoothstep(0.02, 1.0, coc) * 18.0;

    // 2. Subtle radial cat-eye mechanical vignetting (stronger wide open)
    vec2 centered = vTexCoord - vec2(0.5);
    float r = length(centered * vec2(1.0, 0.85));
    float openFactor = clamp(uMaxAperture / max(uVirtualAperture, 0.95), 0.15, 1.0);
    float catEye = 1.0 - smoothstep(0.32, 0.90, r) * (uCatEyeVignette * openFactor);

    if (blurRadius < 0.75) {
        FragColor = vec4(centerColor.rgb * catEye, centerColor.a);
        return;
    }

    // 3. Luminance-weighted 16-sample disk bokeh kernel
    // Read from a smaller mip level when the radius is large, or 16 taps show as ghost copies
    float lod = max(0.0, log2(blurRadius * uBlurScale / 6.0));
    vec4 accumColor = textureLod(uColorTexture, vTexCoord, lod);
    float accumWeight = 1.0;
    const int SAMPLE_COUNT = 16;

    float angleToCenter = atan(centered.y, centered.x);
    vec2 radialDir = vec2(cos(angleToCenter), sin(angleToCenter));
    float squeeze = 1.0 - smoothstep(0.25, 0.75, r) * 0.35 * openFactor;

    for (int i = 0; i < SAMPLE_COUNT; i++) {
        float stepAngle = float(i) * (6.2831853 / float(SAMPLE_COUNT));
        float ring = (i % 2 == 0) ? 1.0 : 0.58;
        vec2 rawOffset = vec2(cos(stepAngle), sin(stepAngle)) * ring;

        float proj = dot(rawOffset, radialDir);
        vec2 ellipticalOffset = rawOffset - radialDir * proj * (1.0 - squeeze);

        vec2 sampleUV = clamp(vTexCoord + ellipticalOffset * (blurRadius * uBlurScale * uTexelSize), 0.001, 0.999);
        float sampleDepth = max(texture(uDepthTexture, toDepthUV(sampleUV)).r, 0.05);

        // Edge-halo guard: down-weight foreground bleed onto sharper subject
        float depthWeight = (currentDepth <= targetDepth + 0.04 && sampleDepth > currentDepth + 0.06)
            ? 0.15
            : 1.0;

        vec4 sampledPoint = textureLod(uColorTexture, sampleUV, lod);
        float highlightWeight = 1.0 + max(0.0, computeLuminance(sampledPoint.rgb) - 0.72) * 2.6;
        float w = highlightWeight * depthWeight;

        accumColor += sampledPoint * w;
        accumWeight += w;
    }

    vec3 bokehRGB = (accumColor / accumWeight).rgb * catEye;
    FragColor = vec4(clamp(bokehRGB, 0.0, 1.0), centerColor.a);
}
