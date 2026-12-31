#ifndef SUNGLOW_H
#define SUNGLOW_H

#include "detection.h"
#include "utils.h"

vec3 applySunGlow(vec3 rd, vec3 sunDir, vec3 baseColor, vec3 glowColor,
                  float sunsetFactor, float rainFactor,
                  float horFadeLow, float glowScale) {
  float hl = length(rd.xz);
  float sunHz = length(sunDir.xz);
  vec2 sunDirNormXZ = sunHz > 1e-4 ? sunDir.xz / sunHz : vec2(1.0, 0.0);
  float az = hl > 1e-4 ? dot(rd.xz / hl, sunDirNormXZ) : 0.0;
  float sunAmt = max(dot(rd, sunDir), 0.0);
  float sAmt = max(sunAmt, 1e-4);
  float s2 = sAmt * sAmt;
  float s4 = s2 * s2;
  float s16 = s4 * s4;
  float s64 = s16 * s16 * s16 * s16;
  float azPos = max(az * 0.5 + 0.5, 1e-4);
  float band = exp(-abs(rd.y) * 6.0) * pow(azPos, 1.5) * sunsetFactor * (1.0 - rainFactor);
  float glowWeight = band * 0.40 + s4 * 0.18 + s16 * 0.32 + s64 * 0.45;
  float horFade = smoothstep(horFadeLow, 0.05, rd.y);
  float finalGlow = glowWeight * horFade;
  return baseColor * (1.0 - clamp(glowWeight * 0.70, 0.0, 0.50) * horFade)
         + glowColor * finalGlow * glowScale;
}

vec3 nlTerrainSunGlow(vec3 light, vec3 rd, nl_environment env, float skyLight) {
#ifdef NL_TERRAIN_SUNGLOW
  float sunUp = smoothstep(-0.10, 0.15, env.sunDir.y);
  float exposure = smoothstep(0.4, 0.95, skyLight);
  float mask = sunUp * exposure * (1.0 - env.rainFactor);

  float sunsetFactor = clamp(1.0 - abs(env.sunDir.y) * 3.0, 0.0, 1.0);
  vec3 glowColor = mix(NL_TERRAIN_SUNGLOW_COL, NL_TERRAIN_SUNSET_GLOW_COL, sunsetFactor);

  float scale = NL_TERRAIN_SUNGLOW * max(luminance(light), 1.0);
  vec3 glowed = applySunGlow(rd, env.sunDir, light, glowColor,
                             sunsetFactor, env.rainFactor, -0.7, scale);
  return mix(light, glowed, mask);
#else
  return light;
#endif
}

#endif