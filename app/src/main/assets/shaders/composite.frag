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
uniform float uFloorY;       // Screen-space GL UV Y of main floor surface (for wet SSR reflections)
uniform float uOutBlend;     // 0 = indoors concrete, 1 = outdoors wet storm tarmac
uniform float uBlackoutMix;  // 0..1 room blackout reactive grade shift
uniform float uGlitch;       // 0..1 signal distortion & tear (possession / overload)
uniform vec2 uMotionBlur;    // Screen UV velocity vector for sprint/fall/chase blur
uniform vec2 uCamoCenter;    // Alien screen UV center for optical refraction cloak
uniform float uCamoAmount;   // 0..1 camouflage shimmer strength
uniform vec2 uWaveCenter;    // Expanding ripple/transition wave screen UV
uniform float uWaveProgress; // 0..1 normalized wave radius (<=0 inactive)
uniform float uWaveStrength; // 0..1 distortion intensity
uniform vec3 uWaveColor;     // Subtle tint rim for wave (possession cyan / rescue bio / warp plasma)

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
    vec2 suv = clamp(uv, vec2(0.001), vec2(0.999));
    vec3 albedo = texture(uAlbedoTex, suv).rgb;
    vec3 light = texture(uLightTex, suv).rgb;
    vec3 vol = texture(uVolTex, suv).rgb;
    vec3 emissive = texture(uEmissiveTex, suv).rgb;

    // Subtle top-down atmospheric depth gradient (ceiling darker, mid-zone moody teal haze)
    float vGrad = mix(0.76, 1.18, smoothstep(0.08, 0.92, suv.y));
    vec3 ambient = uAmbientColor * vGrad;

    // Storm lightning briefly illuminates silhouettes across the exterior yard!
    if (uLightning > 0.01) {
        ambient += vec3(0.45, 0.56, 0.72) * uLightning * 0.85;
    }

    // Soft screen-space atmospheric fog lift so silhouettes NEVER crush to dead #000000!
    vec3 fogBase = uAmbientColor * 0.26;
    vec3 combined = albedo * (ambient + light * 1.48) + vol * 1.12 + emissive * 1.30 + fogBase * (1.0 - smoothstep(0.0, 0.45, dot(light, vec3(0.333))));
    return combined;
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    float aspect = max(0.5, uResolution.x / max(1.0, uResolution.y));
    vec2 uv = vUv;
    vec3 waveRimAdd = vec3(0.0);
    float camoRim = 0.0;

    // 1. Signal Glitch & Horizontal Scanline Tear (possession spikes, powerful devices, overloads!)
    float glitchAmt = clamp(uGlitch, 0.0, 1.0);
    if (glitchAmt > 0.01) {
        float rowBand = floor(uv.y * 42.0 + floor(uTime * 22.0) * 1.7);
        float tearSeed = rand(vec2(rowBand, floor(uTime * 18.0)));
        float tearGate = step(1.0 - (0.12 + 0.34 * glitchAmt), tearSeed);
        float tearShift = (rand(vec2(rowBand * 3.1, floor(uTime * 29.0))) - 0.5) * 0.038 * glitchAmt * tearGate;
        uv.x = clamp(uv.x + tearShift, 0.001, 0.999);
    }

    // 2. Optical Camouflage Background Refraction Distortion (real UV bending, not flat alpha!)
    if (uCamoAmount > 0.02) {
        vec2 dc = uv - uCamoCenter;
        vec2 dca = vec2(dc.x * aspect, dc.y);
        float distC = length(dca);
        float cloakR = 0.095;
        if (distC < cloakR) {
            float fall = smoothstep(cloakR, cloakR * 0.15, distC);
            vec2 dir = (distC > 0.0005) ? (dc / distC) : vec2(0.0);
            float ripple = sin(distC * 190.0 - uTime * 11.0 + uv.y * 65.0);
            uv = clamp(uv + dir * ripple * 0.0055 * fall * uCamoAmount, vec2(0.001), vec2(0.999));
            camoRim = smoothstep(0.018, 0.0, abs(distC - cloakR * 0.62)) * fall * uCamoAmount;
        }
    }

    // 3. Expanding Circular Refraction Ripple (possession wave, outlet teleport, specimen rescue!)
    if (uWaveProgress > 0.0 && uWaveProgress < 1.0 && uWaveStrength > 0.01) {
        vec2 dw = uv - uWaveCenter;
        vec2 dwa = vec2(dw.x * aspect, dw.y);
        float dW = length(dwa);
        float radius = mix(0.015, 0.68, uWaveProgress);
        float band = 0.055 + 0.04 * (1.0 - uWaveProgress);
        float ring = smoothstep(band, 0.0, abs(dW - radius));
        float env = (1.0 - uWaveProgress) * uWaveStrength;
        if (ring > 0.001) {
            vec2 wDir = (dW > 0.0005) ? (dw / dW) : vec2(0.0);
            uv = clamp(uv + wDir * ring * sin((dW - radius) * 145.0) * 0.016 * env, vec2(0.001), vec2(0.999));
            waveRimAdd += uWaveColor * ring * env * 0.42;
        }
    }

    vec3 albedo = texture(uAlbedoTex, uv).rgb;
    vec3 lit = evalLit(uv);

    // Subtle directional motion blur during fast sprints, falls, explosions, and K9 chase bursts
    float blurLen = length(uMotionBlur);
    if (blurLen > 0.0008) {
        vec3 mb = lit * 0.40;
        mb += evalLit(uv - uMotionBlur * 0.35) * 0.28;
        mb += evalLit(uv - uMotionBlur * 0.72) * 0.20;
        mb += evalLit(uv - uMotionBlur * 1.10) * 0.12;
        lit = mb;
    }

    // Subtle full-screen FXAA edge smoothing
    vec2 px = 1.0 / max(uResolution, vec2(1.0));
    vec3 rgbNW = evalLit(uv + vec2(-px.x, -px.y));
    vec3 rgbNE = evalLit(uv + vec2( px.x, -px.y));
    vec3 rgbSW = evalLit(uv + vec2(-px.x,  px.y));
    vec3 rgbSE = evalLit(uv + vec2( px.x,  px.y));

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

        vec3 rgbA = 0.5 * (evalLit(uv + dir * (1.0 / 3.0 - 0.5)) + evalLit(uv + dir * (2.0 / 3.0 - 0.5)));
        vec3 rgbB = rgbA * 0.5 + 0.25 * (evalLit(uv + dir * -0.5) + evalLit(uv + dir * 0.5));
        float lumaB = luma(rgbB);
        lit = (lumaB < lumaMin || lumaB > lumaMax) ? rgbA : rgbB;
    }

    // 4. Dynamic Screen-Space Wet Floor Reflections (reflects characters, lights, sparks & flashes!)
    if (uv.y < uFloorY && uFloorY > 0.02 && uFloorY < 0.85) {
        float depth = clamp((uFloorY - uv.y) / max(0.08, uFloorY), 0.0, 1.0);
        float mirrorY = 2.0 * uFloorY - uv.y;
        if (mirrorY > uFloorY && mirrorY < 0.995) {
            float rippleFreq = mix(175.0, 265.0, uOutBlend);
            float rippleAmp = mix(0.0022, 0.0046, uOutBlend) * (0.35 + 0.65 * depth);
            float wave = sin(uv.y * rippleFreq + uTime * 3.8 + uv.x * 38.0)
                       + 0.45 * sin(uv.y * rippleFreq * 1.9 - uTime * 5.1 + uv.x * 71.0);
            vec2 reflUv = vec2(clamp(uv.x + wave * rippleAmp, 0.001, 0.999), mirrorY);
            // Soft 2-tap vertical blur simulates damp concrete / asphalt micro-roughness
            vec3 reflCol = evalLit(reflUv) * 0.62 + evalLit(vec2(reflUv.x, clamp(reflUv.y + 0.006, 0.001, 0.999))) * 0.38;
            float fresnel = (1.0 - smoothstep(0.0, 0.92, depth)) * (0.30 + 0.26 * uOutBlend);
            float rainGloss = 1.0 + uLightning * 0.45 * uOutBlend;
            vec3 dampTint = mix(vec3(0.76, 0.88, 0.96), vec3(0.72, 0.86, 1.04), uOutBlend);
            lit = mix(lit, max(lit, reflCol * dampTint * 0.72 * rainGloss), clamp(fresnel, 0.0, 0.56));
        }
    }

    // Soft multi-tap bloom on emissive accents (eyes, visors, lamps, sparks, arc cannons!)
    vec3 emBloom = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float ang = float(i) * 1.5707963 + 0.785398;
        vec2 off = vec2(cos(ang), sin(ang)) * px * 5.0;
        emBloom += texture(uEmissiveTex, uv + off).rgb;
        emBloom += texture(uEmissiveTex, uv + off * 2.5).rgb * 0.55;
        emBloom += texture(uEmissiveTex, uv + off * 4.2).rgb * 0.28;
    }
    lit += emBloom * 0.088 * (1.0 - uNvgMix);
    lit += waveRimAdd;
    if (camoRim > 0.005) {
        lit += vec3(0.26, 0.90, 0.98) * camoRim * 0.30;
    }

    // Signal RGB fringe during possession glitch/overload
    if (glitchAmt > 0.04) {
        float rShift = evalLit(clamp(uv + vec2(0.008 * glitchAmt, 0.0), vec2(0.001), vec2(0.999))).r;
        float bShift = evalLit(clamp(uv - vec2(0.008 * glitchAmt, 0.0), vec2(0.001), vec2(0.999))).b;
        lit.r = mix(lit.r, rShift, 0.42 * glitchAmt);
        lit.b = mix(lit.b, bShift, 0.42 * glitchAmt);
        float noiseLine = rand(vec2(uv.x * 240.0, uv.y * 180.0 + uTime * 37.0));
        lit += vec3(0.10, 0.38, 0.44) * (noiseLine - 0.5) * 0.22 * glitchAmt;
    }

    // Subtle damped monochrome emergency strobe pulse
    if (uStrobeLevel > 0.005) {
        vec2 texel = 1.4 / max(uResolution, vec2(1.0));
        vec3 nL = texture(uNormalTex, uv - vec2(texel.x, 0.0)).rgb;
        vec3 nR = texture(uNormalTex, uv + vec2(texel.x, 0.0)).rgb;
        vec3 nD = texture(uNormalTex, uv - vec2(0.0, texel.y)).rgb;
        vec3 nU = texture(uNormalTex, uv + vec2(0.0, texel.y)).rgb;
        float edge = clamp(smoothstep(0.10, 0.52, length(nR - nL) + length(nU - nD)), 0.0, 1.0);
        vec3 strobeCol = vec3(0.84, 0.90, 0.95) * (albedo * 0.28 + edge * 0.14) * uStrobeLevel;
        lit += min(strobeCol, vec3(0.28, 0.31, 0.35));
    }

    // ACES Filmic Tone Mapping for true AAA highlight rolloff & deep moody contrast!
    lit = acesFilm(lit * 1.18);

    // Cinematic cool-teal shadow / warm-amber highlight split toning (colder/red-edged during blackouts)
    float lum = luma(lit);
    vec3 shadowTint = mix(vec3(0.92, 1.00, 1.06), vec3(0.84, 0.90, 1.02), uBlackoutMix);
    vec3 highTint   = mix(vec3(1.04, 1.00, 0.96), vec3(1.06, 0.88, 0.82), uBlackoutMix);
    lit *= mix(shadowTint, highTint, smoothstep(0.18, 0.78, lum));

    // Brightness gamma tweak (user setting: -0.50 .. +0.50, 0.0 = default)
    float gamma = clamp(1.0 - uBrightness * 0.90, 0.55, 1.45);
    lit = pow(max(lit, vec3(0.0)), vec3(gamma));

    // Fine 35mm cinema grain
    float grain = (rand(vUv * 640.0 + vec2(fract(uTime * 19.3), fract(uTime * 31.7))) - 0.5) * 0.024;
    lit += vec3(grain) * smoothstep(0.02, 0.22, lum);

    // Atmospheric cinema vignette (tightens smoothly with detection danger!)
    vec2 centered = vUv - 0.5;
    float r2 = dot(centered, centered);
    float vig = 1.0 - smoothstep(0.26 - uDanger * 0.07, 0.78 - uDanger * 0.12, r2);
    lit *= mix(0.40, 1.0, vig);

    // Detection tension: restrained crimson edge pulse + delicate radar scan sweep line
    if (uDanger > 0.12) {
        float pulse = 0.6 + 0.4 * sin(uTime * (6.5 + uDanger * 4.5));
        lit.r += (1.0 - vig) * uDanger * 0.16 * pulse;
        float scanPos = fract(uTime * 0.62);
        float scanBand = smoothstep(0.045, 0.0, abs(vUv.y - scanPos));
        lit += vec3(0.26, 0.03, 0.02) * scanBand * uDanger * (0.45 + 0.55 * (1.0 - vig)) * 0.38;
    }

    // Close-call adrenaline flash when dodging a K9 lunge or slamming a blast door!
    if (uCloseCall > 0.01) {
        lit += vec3(0.14, 0.18, 0.22) * uCloseCall * (1.0 - vig * 0.5);
    }

    // Peak-only subtle micro chromatic split on thunderclap lightning / close-call impacts
    float chroma = max(uCloseCall * 0.55, uLightning * 0.45);
    if (chroma > 0.04) {
        vec2 shift = (vUv - 0.5) * 0.0055 * chroma;
        float rShift = evalLit(clamp(uv + shift, vec2(0.001), vec2(0.999))).r;
        float bShift = evalLit(clamp(uv - shift, vec2(0.001), vec2(0.999))).b;
        lit.r = mix(lit.r, acesFilm(vec3(rShift * 1.18)).r, 0.35 * chroma);
        lit.b = mix(lit.b, acesFilm(vec3(bShift * 1.18)).b, 0.35 * chroma);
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
