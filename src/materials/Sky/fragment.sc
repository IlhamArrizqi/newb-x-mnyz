#ifndef INSTANCING
  $input v_worldPos, v_underwaterRainTimeDay
#endif

#include <bgfx_shader.sh>

#ifndef INSTANCING
  #include <newb/main.sh>
  uniform vec4 TimeOfDay;
  uniform vec4 FogColor;
  uniform vec4 FogAndDistanceControl;
#endif

#ifndef INSTANCING
#ifdef NL_AURORA_3D
SAMPLER2D_AUTOREG(s_NoiseVoxel);

float pow2(float x) { return x * x; }
float pow1_5(float x) { return pow(x, 1.5); }
float clamp01(float x) { return clamp(x, 0.0, 1.0); }
float sqrt1(float x) { return sqrt(max(x, 0.0)); }

vec3 GetAurora(vec3 vDir, float time, float dither) {
    float VdotU = clamp(vDir.y, 0.0, 1.0);
    float visibility = sqrt1(clamp01(VdotU * 4.5 - 0.225));
    visibility *= 4.0 - VdotU * 0.9;
    if (visibility <= 1.0) return vec3_splat(0.0);

    vec3 aurora = vec3_splat(0.0);
    vec3 wpos = vDir;
    float h = clamp(vDir.y, 0.0, 1.0);
    float curve = mix(2.5, 0.6, h);
    wpos.xz /= (h * curve + 0.15);
    vec2 cameraPosM = vec2_splat(0.0);
    cameraPosM.x += time * 0.6;

    const int sampleCount = 7;
    const int sampleCountP = sampleCount + 10;

    float ditherM = dither + 10.0;
    float auroraAnimate = time * 0.0;

    for (int i = 0; i < sampleCount; i++) {
        float current = pow2((float(i) + ditherM) / float(sampleCountP));
        vec2 planePos = wpos.xz * (1.3 + current) * 4.5 + cameraPosM;
        planePos *= 0.0007;
        float noise = texture2D(s_NoiseVoxel, planePos).r;
        noise = pow2(pow2(pow2(pow2(1.0- 0.8* abs(noise - 0.5)))));
        noise *= texture2D(s_NoiseVoxel, planePos * 8.0 + auroraAnimate).b;
        noise *= texture2D(s_NoiseVoxel, planePos * 1.0 - auroraAnimate).g;
        float currentM = 1.0 - current;
        aurora += noise * currentM * mix(vec3(0.65, 0.48, 1.05), vec3(0.0, 4.5, 3.0), pow2(pow2(currentM)));
    }

    aurora *= 3.8;
    return aurora * visibility / float(sampleCount);
}
#endif
#endif

#if !defined(INSTANCING) && defined(NL_CLOUD_WISPY)
SAMPLER2D_AUTOREG(s_NoiseTexture);

vec3 renderWispy(vec3 color, vec3 v, float t, vec3 horC, vec3 zenC) {
  if (v.y < 0.02) return color;

  vec2 p = v.xz / (v.y + 0.15) * NL_WISPY_SCALE;
  p.x += t * NL_WISPY_SPEED;

  // curved fibers
  vec2 w = texture2DLod(s_NoiseTexture, p / 20.0, 0.0).rg;
  p += 1.6 * (w - 0.5);

  // empty sky area
  float cover = smoothstep(0.3, 0.7, texture2DLod(s_NoiseTexture, p / 24.0 + vec2(0.5, 0.2), 0.0).g);
  cover *= smoothstep(0.0, 0.18, v.y);

  vec3 lit = horC * 1.5;
  float lum = dot(zenC, vec3(0.21, 0.72, 0.07));
  vec3 amb = mix(horC + zenC, mix(vec3_splat(lum), zenC, 0.7), 0.2);

  for (int i = 0; i < NL_WISPY_LAYERS; i++) {
    float fi = float(i);
    vec2 uv = p * (1.0 - 0.06*fi) * vec2(0.35, 1.4) / 8.0 + vec2(0.19, 0.07)*fi;
    float n = 0.55*texture2DLod(s_NoiseTexture, uv, 0.0).r
            + 0.30*texture2DLod(s_NoiseTexture, uv*2.0 + vec2(0.37, 0.61), 0.0).g
            + 0.22*texture2DLod(s_NoiseTexture, uv*4.0 + vec2(0.13, 0.79), 0.0).r;
    float d = smoothstep(0.46, 0.8, n) * cover * NL_WISPY_OPACITY;
    color = mix(color, mix(amb, lit, fi / float(NL_WISPY_LAYERS)), d);
  }
  return color;
}
#endif

void main() {
  #ifndef INSTANCING
    vec3 viewDir = normalize(v_worldPos);

    nl_environment env;
    env.end = false;
    env.nether = false;
    env.underwater = v_underwaterRainTimeDay.x > 0.5;
    env.rainFactor = v_underwaterRainTimeDay.y;
    env.dayFactor = v_underwaterRainTimeDay.w;
    env.fogCol = FogColor.rgb;
    env = calculateSunParams(env, TimeOfDay.x);

    nl_skycolor skycol = nlOverworldSkyColors(env);

    vec3 skyColor = nlRenderSky(skycol, env, -viewDir, v_underwaterRainTimeDay.z, true);
    #ifdef NL_CLOUD_WISPY
      if (!env.underwater) {
        vec3 withWispy = renderWispy(skyColor, viewDir, v_underwaterRainTimeDay.z, skycol.horizonEdge, skycol.zenith);
        skyColor = mix(withWispy, skyColor, env.rainFactor);
      }
    #endif
    #ifdef NL_SHOOTING_STAR
      skyColor += NL_SHOOTING_STAR*nlRenderShootingStar(viewDir, env.fogCol, v_underwaterRainTimeDay.z);
    #endif
    #ifdef NL_GALAXY_STARS
      skyColor += NL_GALAXY_STARS*nlRenderGalaxy(viewDir, env.fogCol, env, v_underwaterRainTimeDay.z);
    #endif

    #ifdef NL_AURORA_3D
      float dither = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
      float nightMask = smoothstep(0.4, 0.0, env.dayFactor);
      vec3 aurora = GetAurora(viewDir, v_underwaterRainTimeDay.z, dither);
      aurora *= nightMask * (1.0 - env.rainFactor);
      skyColor += aurora;
    #endif

    skyColor = colorCorrection(skyColor);

    gl_FragColor = vec4(skyColor, 1.0);
  #else
    gl_FragColor = vec4(0.0, 0.0, 0.0, 0.0);
  #endif
}
