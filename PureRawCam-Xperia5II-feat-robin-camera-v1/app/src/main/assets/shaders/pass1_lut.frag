#version 300 es
precision highp float;

in vec2 vTexCoord;
out vec4 FragColor;

uniform sampler2D uInputTexture;
uniform sampler3D uLut3D;       // 3D LUT volume texture (e.g., 64x64x64 or 32x32x32)
uniform float uLutIntensity;    // 0.0 (bypass) to 1.0 (full look)
uniform float uGrainAmount;     // 0.0 to 0.15 subtle procedural film grain
uniform float uVignetteAmount;  // 0.0 to 0.65 radial edge falloff
uniform float uTime;            // Frame seed for non-static grain
uniform float uIsMonochrome;    // 1.0 for B&W looks to ensure neutral grain/channels

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec4 rawColor = texture(uInputTexture, vTexCoord);
    vec3 clampedRGB = clamp(rawColor.rgb, 0.0, 1.0);

    // 1. Trilinear 3D LUT interpolation
    // Half-texel offset: 0.0 and 1.0 must land on the centres of the first and last LUT entries.
    float lutSize = float(textureSize(uLut3D, 0).x);
    vec3 lutCoord = clampedRGB * ((lutSize - 1.0) / lutSize) + 0.5 / lutSize;
    vec3 mappedRGB = texture(uLut3D, lutCoord).rgb;
    vec3 graded = mix(rawColor.rgb, mappedRGB, uLutIntensity);

    // 2. Optional neutral luminance guard for B&W looks
    if (uIsMonochrome > 0.5) {
        float luma = dot(graded, vec3(0.2126, 0.7152, 0.0722));
        graded = mix(graded, vec3(luma), uLutIntensity * 0.25);
    }

    // 3. Subtle procedural film grain (luminance-weighted so shadows/mids feel organic)
    if (uGrainAmount > 0.001) {
        float n = hash(vTexCoord * 1024.0 + vec2(uTime * 17.3, uTime * 31.7)) - 0.5;
        float luma = dot(graded, vec3(0.2126, 0.7152, 0.0722));
        float midtoneWeight = 1.0 - abs(luma - 0.45) * 1.4;
        graded += n * uGrainAmount * clamp(midtoneWeight, 0.25, 1.0);
    }

    // 4. Radial edge vignette (rangefinder optical falloff)
    if (uVignetteAmount > 0.001) {
        vec2 centered = vTexCoord - vec2(0.5);
        float dist = length(centered * vec2(1.0, 0.85));
        float vig = smoothstep(0.35, 0.92, dist);
        graded *= (1.0 - vig * uVignetteAmount);
    }

    FragColor = vec4(clamp(graded, 0.0, 1.0), rawColor.a);
}
