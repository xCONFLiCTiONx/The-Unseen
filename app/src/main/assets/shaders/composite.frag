#version 300 es
precision highp float;

in vec2 vUv;

uniform sampler2D uAlbedoTex;
uniform sampler2D uLightTex;
uniform sampler2D uVolTex;
uniform sampler2D uEmissiveTex;
uniform sampler2D uNormalTex;
uniform vec2 uResolution;
uniform vec3 uAmbientColor;  // Atmospheric slate-teal indoors / indigo moonlight outdoors
uniform float uNvgMix;
uniform float uStrobeLevel;
uniform float uLightning;    // Exterior thunderstorm flash (0..1)
uniform float uCloseCall;    // Adrenaline dog-escape flash (0..1)
uniform float uTime;
uniform float uBrightness;
uniform float uDanger;
uniform float uFade;
uniform float uLinkMix;      // Bio-electric device link focus overlay (0..1)

out vec4 oFrag;

float rand(vec2 co) {
    return fract(sin(dot(co, vec2(12.9898, 78.233))) * 43758.5453);
}

vec3 acesFilm(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

vec3 evalLit(vec2 uv) {
    vec3 albedo = texture(uAlbedoTex, uv).rgb;
    vec3 light = texture(uLightTex, uv).rgb;
    vec3 vol = texture(uVolTex, uv).rgb;
    vec3 emissive = texture(uEmissiveTex, uv).rgb;

    // Subtle top-down atmospheric depth gradient (ceiling darker, mid-zone moody teal haze)
    float vGrad = mix(0.76, 1.18, smoothstep(0.08, 0.92, uv.y));
    vec3 ambient = uAmbientColor * vGrad;

    // Storm lightning briefly illuminates silhouettes across the exterior yard!
    if (uLightning > 0.01) {
        ambient += vec3(0.45, 0.56, 0.72) * uLightning * 0.85;
    }

    // Soft screen-space atmospheric fog lift so silhouettes NEVER crush to dead #000000!
    vec3 fogBase = uAmbientColor * 0.26;
    vec3 combined = albedo * (ambient + light * 1.48) + vol * 1.10 + emissive * 1.28 + fogBase * (1.0 - smoothstep(0.0, 0.45, dot(light, vec3(0.333))));
    return combined;
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    vec3 albedo = texture(uAlbedoTex, vUv).rgb;
    vec3 lit = evalLit(vUv);

    // Subtle full-screen FXAA edge smoothing
    vec2 px = 1.0 / max(uResolution, vec2(1.0));
    vec3 rgbNW = evalLit(vUv + vec2(-px.x, -px.y));
    vec3 rgbNE = evalLit(vUv + vec2( px.x, -px.y));
    vec3 rgbSW = evalLit(vUv + vec2(-px.x,  px.y));
    vec3 rgbSE = evalLit(vUv + vec2( px.x,  px.y));

    float lumaM  = luma(lit);
    float lumaNW = luma(rgbNW);
    float lumaNE = luma(rgbNE);
    float lumaSW = luma(rgbSW);
    float lumaSE = luma(rgbSE);

    float lumaMin = min(lumaM, min(min(lumaNW, lumaNE), min(lumaSW, lumaSE)));
    float lumaMax = max(lumaM, max(max(lumaNW, lumaNE), max(lumaSW, lumaSE)));

    if (lumaMax - lumaMin > max(0.028, lumaMax * 0.11)) {
        vec2 dir;
        dir.x = -((lumaNW + lumaNE) - (lumaSW + lumaSE));
        dir.y =  ((lumaNW + lumaSW) - (lumaNE + lumaSE));
        float dirReduce = max((lumaNW + lumaNE + lumaSW + lumaSE) * 0.03125, 0.0078125);
        float rcpDirMin = 1.0 / (min(abs(dir.x), abs(dir.y)) + dirReduce);
        dir = clamp(dir * rcpDirMin, vec2(-4.0), vec2(4.0)) * px;

        vec3 rgbA = 0.5 * (evalLit(vUv + dir * (1.0 / 3.0 - 0.5)) + evalLit(vUv + dir * (2.0 / 3.0 - 0.5)));
        vec3 rgbB = rgbA * 0.5 + 0.25 * (evalLit(vUv + dir * -0.5) + evalLit(vUv + dir * 0.5));
        float lumaB = luma(rgbB);
        lit = (lumaB < lumaMin || lumaB > lumaMax) ? rgbA : rgbB;
    }

    // Soft multi-tap bloom on emissive accents (eyes, visors, lamps, sparks, arc cannons!)
    vec3 emBloom = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float ang = float(i) * 1.5707963 + 0.785398;
        vec2 off = vec2(cos(ang), sin(ang)) * px * 5.5;
        emBloom += texture(uEmissiveTex, vUv + off).rgb;
        emBloom += texture(uEmissiveTex, vUv + off * 2.4).rgb * 0.5;
    }
    lit += emBloom * 0.085 * (1.0 - uNvgMix);

    // Subtle damped monochrome emergency strobe pulse
    if (uStrobeLevel > 0.005) {
        vec2 texel = 1.4 / max(uResolution, vec2(1.0));
        vec3 nL = texture(uNormalTex, vUv - vec2(texel.x, 0.0)).rgb;
        vec3 nR = texture(uNormalTex, vUv + vec2(texel.x, 0.0)).rgb;
        vec3 nD = texture(uNormalTex, vUv - vec2(0.0, texel.y)).rgb;
        vec3 nU = texture(uNormalTex, vUv + vec2(0.0, texel.y)).rgb;
        float edge = clamp(smoothstep(0.10, 0.52, length(nR - nL) + length(nU - nD)), 0.0, 1.0);
        vec3 strobeCol = vec3(0.84, 0.90, 0.95) * (albedo * 0.28 + edge * 0.14) * uStrobeLevel;
        lit += min(strobeCol, vec3(0.28, 0.31, 0.35));
    }

    // ACES Filmic Tone Mapping for true AAA highlight rolloff & deep moody contrast!
    lit = acesFilm(lit * 1.18);

    // Cinematic cool-teal shadow / warm-amber highlight split toning
    float lum = luma(lit);
    vec3 shadowTint = vec3(0.92, 1.00, 1.06);
    vec3 highTint   = vec3(1.04, 1.00, 0.96);
    lit *= mix(shadowTint, highTint, smoothstep(0.18, 0.78, lum));

    // Brightness gamma tweak (user setting: -0.50 .. +0.50, 0.0 = default)
    float gamma = clamp(1.0 - uBrightness * 0.90, 0.55, 1.45);
    lit = pow(max(lit, vec3(0.0)), vec3(gamma));

    // Fine 35mm cinema grain
    float grain = (rand(vUv * 640.0 + vec2(fract(uTime * 19.3), fract(uTime * 31.7))) - 0.5) * 0.022;
    lit += vec3(grain) * smoothstep(0.02, 0.22, lum);

    // Atmospheric cinema vignette (soft corners, never crushes gameplay view)
    vec2 centered = vUv - 0.5;
    float r2 = dot(centered, centered);
    float vig = 1.0 - smoothstep(0.26 - uDanger * 0.06, 0.78 - uDanger * 0.10, r2);
    lit *= mix(0.42, 1.0, vig);

    // Subtle crimson edge tension pulse when spotted / pursued by dogs or guards
    if (uDanger > 0.15) {
        lit.r += (1.0 - vig) * uDanger * 0.14 * (0.6 + 0.4 * sin(uTime * 8.5));
    }
    // Close-call adrenaline flash when dodging a K9 lunge or slamming a blast door!
    if (uCloseCall > 0.01) {
        lit += vec3(0.14, 0.18, 0.22) * uCloseCall * (1.0 - vig * 0.5);
    }

    // Subtle bio-electric neural link focus grade (cool slate-cyan edge framing + delicate scanlines)
    if (uLinkMix > 0.01) {
        float linkLum = luma(lit);
        vec3 linkTone = mix(vec3(linkLum) * vec3(0.76, 0.96, 1.08), lit * vec3(0.84, 1.04, 1.12), 0.58);
        lit = mix(lit, linkTone, uLinkMix * 0.72);
        float scan = 0.5 + 0.5 * sin(vUv.y * uResolution.y * 1.15 + uTime * 7.5);
        lit *= 1.0 - scan * 0.045 * uLinkMix;
        float rimDist = smoothstep(0.16, 0.58, r2);
        float pulse = 0.85 + 0.15 * sin(uTime * 4.2);
        lit += vec3(0.06, 0.34, 0.44) * rimDist * uLinkMix * pulse * 0.55;
    }

    lit *= (1.0 - clamp(uFade, 0.0, 1.0));
    oFrag = vec4(clamp(lit, 0.0, 1.0), 1.0);
}
