#version 300 es
precision highp float;

in vec2 vWorldPos;

uniform sampler2D uNormalTex;
uniform vec2 uResolution;
uniform vec2 uLightPos;
uniform float uLightZ;
uniform float uLightRange;
uniform float uLightAngle;
uniform float uLightHalfCone;
uniform float uLightIntensity;
uniform vec3 uLightColor;

out vec4 oLight;

void main() {
    vec2 screenUv = gl_FragCoord.xy / uResolution;
    vec3 N = texture(uNormalTex, screenUv).rgb * 2.0 - 1.0;
    float nLen = length(N);
    N = (nLen > 0.001) ? (N / nLen) : vec3(0.0, 0.0, 1.0);

    vec3 toLight = vec3(uLightPos.x - vWorldPos.x, -(uLightPos.y - vWorldPos.y), uLightZ);
    float dist2D = length(vWorldPos - uLightPos);
    if (dist2D > uLightRange) discard;

    float ang = atan(vWorldPos.y - uLightPos.y, vWorldPos.x - uLightPos.x);
    float diff = ang - uLightAngle;
    diff = atan(sin(diff), cos(diff));
    float absDiff = abs(diff);
    if (absDiff > uLightHalfCone) discard;

    // Silky smooth penumbra cone falloff (eliminates harsh geometric triangle edges!)
    float angAtten = smoothstep(uLightHalfCone, uLightHalfCone * 0.18, absDiff);
    angAtten = angAtten * angAtten * (3.0 - 2.0 * angAtten);
    float distNorm = clamp(dist2D / uLightRange, 0.0, 1.0);
    float distAtten = pow(max(0.0, 1.0 - distNorm), 1.35);

    vec3 L = normalize(toLight);
    float ndotl = max(dot(N, L), 0.0);
    // Rich sculptural wrap diffuse so rounded armor, rocks, pipes & alien hide pop in 3D!
    float diffuse = clamp(ndotl * 0.90 + 0.28, 0.0, 1.15);

    // Slick damp specular sheen + broad soft sheen
    vec3 V = vec3(0.0, 0.0, 1.0);
    vec3 H = normalize(L + V);
    float specSharp = pow(max(dot(N, H), 0.0), 32.0) * 0.58;
    float specBroad = pow(max(dot(N, H), 0.0), 7.0) * 0.18;

    float total = uLightIntensity * distAtten * angAtten;
    oLight = vec4(uLightColor * total * (diffuse + specSharp + specBroad), 1.0);
}
