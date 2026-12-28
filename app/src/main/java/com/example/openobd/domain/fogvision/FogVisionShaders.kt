package com.example.openobd.domain.fogvision

/**
 * Verbatim GLSL ES 1.00 shaders ported from Fog Vision
 * (https://github.com/nsisodiya/fog-vision — MIT License, © 2026 Narendra Sisodiya).
 *
 * Uses only standard RGBA8 textures + OpenGL ES 2.0 (works hardware-accelerated on every
 * Android internal GPU: Adreno, Mali, PowerVR, Immortalis, Xclipse). Zero float-texture
 * extensions required.
 */
object FogVisionShaders {

    const val VS_QUAD: String =
        "attribute vec2 p;\n" +
            "varying vec2 v;\n" +
            "void main() {\n" +
            "  v = p * 0.5 + 0.5;\n" +
            "  gl_Position = vec4(p, 0.0, 1.0);\n" +
            "}\n"

    private const val HEAD: String =
        "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 v;\n" +
            "float lum(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }\n"

    private const val TOON_HEAD: String = HEAD +
        "vec2 gradDir(vec4 t) {\n" +
        "  float E = t.r, F = t.g * 2.0 - 1.0, G = t.b;\n" +
        "  float d = sqrt((E - G) * (E - G) + 4.0 * F * F);\n" +
        "  float l1 = 0.5 * (E + G + d);\n" +
        "  vec2 g = vec2(l1 - G, F);\n" +
        "  float n = length(g);\n" +
        "  if (n < 1e-4) return E >= G ? vec2(1.0, 0.0) : vec2(0.0, 1.0);\n" +
        "  return g / n;\n" +
        "}\n"

    /**
     * Zero-copy CameraX / USB UVC / Media3 RTSP `SurfaceTexture` external OES -> upright RGBA8 `frameTarget`.
     * Applies screen-space mount mirror/flip first, then clockwise rotation (`uRotateRad`), then
     * optional CameraX `uCropRect`, and finally `uTexMatrix`.
     * `#extension` MUST precede precision qualifiers per GLSL ES 1.00 spec.
     */
    const val FS_OES_TO_2D: String =
        "#extension GL_OES_EGL_image_external : require\n" +
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 v;\n" +
            "uniform samplerExternalOES uOes;\n" +
            "uniform mat4 uTexMatrix;\n" +
            "uniform float uRotateRad;\n" +
            "uniform float uMirrorH;\n" +
            "uniform float uFlipV;\n" +
            "uniform vec4 uCropRect;\n" +
            "void main() {\n" +
            "  vec2 s = v;\n" +
            "  if (uMirrorH > 0.5) s.x = 1.0 - s.x;\n" +
            "  if (uFlipV > 0.5) s.y = 1.0 - s.y;\n" +
            "  vec2 centered = s - vec2(0.5);\n" +
            "  float cs = cos(uRotateRad);\n" +
            "  float sn = sin(uRotateRad);\n" +
            "  vec2 rot = vec2(centered.x * cs - centered.y * sn, centered.x * sn + centered.y * cs) + vec2(0.5);\n" +
            "  vec2 cropped = uCropRect.xy + clamp(rot, 0.0, 1.0) * uCropRect.zw;\n" +
            "  vec2 uv = (uTexMatrix * vec4(clamp(cropped, 0.0, 1.0), 0.0, 1.0)).xy;\n" +
            "  gl_FragColor = vec4(texture2D(uOes, uv).rgb, 1.0);\n" +
            "}\n"

    /**
     * Uploads Android Bitmap (row 0 = top) upright into RGBA8 `frameTarget`, applying the exact same
     * screen-space mount mirror/flip/rotation math as `FS_OES_TO_2D` (for Sample, Photo, Wi-Fi MJPEG/Snapshot).
     */
    const val FS_BITMAP_FLIP_Y: String = HEAD +
        "uniform sampler2D uSrc;\n" +
        "uniform float uRotateRad;\n" +
        "uniform float uMirrorH;\n" +
        "uniform float uFlipV;\n" +
        "void main() {\n" +
        "  vec2 s = v;\n" +
        "  if (uMirrorH > 0.5) s.x = 1.0 - s.x;\n" +
        "  if (uFlipV > 0.5) s.y = 1.0 - s.y;\n" +
        "  vec2 centered = s - vec2(0.5);\n" +
        "  float cs = cos(uRotateRad);\n" +
        "  float sn = sin(uRotateRad);\n" +
        "  vec2 rot = vec2(centered.x * cs - centered.y * sn, centered.x * sn + centered.y * cs) + vec2(0.5);\n" +
        "  vec2 clamped = clamp(rot, 0.0, 1.0);\n" +
        "  gl_FragColor = vec4(texture2D(uSrc, vec2(clamped.x, 1.0 - clamped.y)).rgb, 1.0);\n" +
        "}\n"

    /**
     * Pass 1: Temporal denoise ping-pong (`acc = mix(prevAcc, frame, uK)`).
     */
    const val FS_ACC: String = HEAD +
        "uniform sampler2D uFrame, uPrev;\n" +
        "uniform float uK;\n" +
        "void main() {\n" +
        "  vec3 f = texture2D(uFrame, v).rgb;\n" +
        "  vec3 a = texture2D(uPrev, v).rgb;\n" +
        "  gl_FragColor = vec4(mix(a, f, uK), 1.0);\n" +
        "}\n"

    /**
     * Pass 2: 1/8-res 16-tap local dark channel (`min(r,g,b)`) & mean luminance.
     */
    const val FS_DOWN1: String = HEAD +
        "uniform sampler2D uSrc;\n" +
        "uniform vec2 uTs;\n" +
        "void main() {\n" +
        "  float d = 0.0, l = 0.0;\n" +
        "  for (int j = 0; j < 4; j++) {\n" +
        "    for (int i = 0; i < 4; i++) {\n" +
        "      vec2 o = (vec2(float(i), float(j)) - 1.5) * 2.0;\n" +
        "      vec3 c = texture2D(uSrc, v + o * uTs).rgb;\n" +
        "      d += min(c.r, min(c.g, c.b));\n" +
        "      l += lum(c);\n" +
        "    }\n" +
        "  }\n" +
        "  gl_FragColor = vec4(d / 16.0, l / 16.0, 0.0, 1.0);\n" +
        "}\n"

    /**
     * Pass 3: 1/8-res local mean absolute deviation (`|lum - mean| * 4`).
     */
    const val FS_DOWN2: String = HEAD +
        "uniform sampler2D uSrc, uMean;\n" +
        "uniform vec2 uTs;\n" +
        "void main() {\n" +
        "  float s = 0.0;\n" +
        "  for (int j = 0; j < 4; j++) {\n" +
        "    for (int i = 0; i < 4; i++) {\n" +
        "      vec2 uv = v + (vec2(float(i), float(j)) - 1.5) * 2.0 * uTs;\n" +
        "      s += abs(lum(texture2D(uSrc, uv).rgb) - texture2D(uMean, uv).g);\n" +
        "    }\n" +
        "  }\n" +
        "  gl_FragColor = vec4(clamp(s / 16.0 * 4.0, 0.0, 1.0), 0.0, 0.0, 1.0);\n" +
        "}\n"

    /**
     * Separable 9-tap bilinear Gaussian blur (horizontal/vertical).
     */
    const val FS_BLUR: String = HEAD +
        "uniform sampler2D uSrc;\n" +
        "uniform vec2 uDir;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(uSrc, v) * 0.2270270;\n" +
        "  c += texture2D(uSrc, v + uDir * 1.3846) * 0.3162162;\n" +
        "  c += texture2D(uSrc, v - uDir * 1.3846) * 0.3162162;\n" +
        "  c += texture2D(uSrc, v + uDir * 3.2308) * 0.0702703;\n" +
        "  c += texture2D(uSrc, v - uDir * 3.2308) * 0.0702703;\n" +
        "  gl_FragColor = c;\n" +
        "}\n"

    /**
     * Pass 5: Atmospheric scattering dehaze + adaptive local contrast + brightness flattening + Sobel amber lanes.
     */
    const val FS_FINAL: String = HEAD +
        "uniform sampler2D uAcc, uRaw, uMean, uDev;\n" +
        "uniform vec2 uTs;\n" +
        "uniform float uA;\n" +
        "uniform float p_omega, p_cgain, p_flat, p_expo, p_gam, p_dn, p_edge, p_mono;\n" +
        "uniform float uCompare, uSplit, uLineW;\n" +
        "uniform vec4 uOutUv;\n" +
        "float L(vec2 uv, vec2 o) { return lum(texture2D(uAcc, uv + o * uTs).rgb); }\n" +
        "void main() {\n" +
        "  vec2 uv = v * uOutUv.xy + uOutUv.zw;\n" +
        "  if (uCompare > 0.5) {\n" +
        "    if (abs(v.x - uSplit) < uLineW) { gl_FragColor = vec4(1.0); return; }\n" +
        "    if (v.x < uSplit) { gl_FragColor = vec4(texture2D(uRaw, uv).rgb, 1.0); return; }\n" +
        "  }\n" +
        "  vec3 c = texture2D(uAcc, uv).rgb;\n" +
        "  vec3 I = c;\n" +
        "  if (p_dn > 0.001) {\n" +
        "    vec3 n = texture2D(uAcc, uv + vec2( 2.0,  0.0) * uTs).rgb + texture2D(uAcc, uv + vec2(-2.0,  0.0) * uTs).rgb\n" +
        "           + texture2D(uAcc, uv + vec2( 0.0,  2.0) * uTs).rgb + texture2D(uAcc, uv + vec2( 0.0, -2.0) * uTs).rgb\n" +
        "           + texture2D(uAcc, uv + vec2( 1.0,  1.0) * uTs).rgb + texture2D(uAcc, uv + vec2(-1.0,  1.0) * uTs).rgb\n" +
        "           + texture2D(uAcc, uv + vec2( 1.0, -1.0) * uTs).rgb + texture2D(uAcc, uv + vec2(-1.0, -1.0) * uTs).rgb;\n" +
        "    I = mix(c, n / 8.0, p_dn * 0.7);\n" +
        "  }\n" +
        "  float Y = lum(I);\n" +
        "  vec3 chroma = clamp(I / max(Y, 0.02), 0.0, 2.0);\n" +
        "  vec4 m = texture2D(uMean, uv);\n" +
        "  float dark = m.r, mean = m.g;\n" +
        "  float dev = texture2D(uDev, uv).r / 4.0;\n" +
        "  float t = clamp(1.0 - p_omega * dark / max(uA, 0.25), 0.12, 1.0);\n" +
        "  float J = (Y - uA) / t + uA;\n" +
        "  float mJ = (mean - uA) / t + uA;\n" +
        "  float dJ = dev / t;\n" +
        "  float lit = smoothstep(0.025, 0.12, mean);\n" +
        "  float g = mix(1.0, clamp(0.075 / (dJ + 0.004), 1.0, p_cgain), lit);\n" +
        "  float mOut = mix(mJ, 0.42, p_flat * lit);\n" +
        "  float Yo = mOut + (J - mJ) * g;\n" +
        "  vec3 K = Yo * mix(vec3(1.0), chroma, 0.45 * (1.0 - p_mono));\n" +
        "  K = pow(max(clamp(K * p_expo, 0.0, 1.0), vec3(0.0001)), vec3(p_gam));\n" +
        "  if (p_edge > 0.001) {\n" +
        "    float s = 1.5;\n" +
        "    float tl = L(uv, vec2(-s,  s)), tc = L(uv, vec2(0.0,  s)), tr = L(uv, vec2(s,  s));\n" +
        "    float ml = L(uv, vec2(-s, 0.0)),                            mr = L(uv, vec2(s, 0.0));\n" +
        "    float bl = L(uv, vec2(-s, -s)), bc = L(uv, vec2(0.0, -s)), br = L(uv, vec2(s, -s));\n" +
        "    float gx = (tr + 2.0 * mr + br) - (tl + 2.0 * ml + bl);\n" +
        "    float gy = (tl + 2.0 * tc + tr) - (bl + 2.0 * bc + br);\n" +
        "    float mag = length(vec2(gx, gy)) * g;\n" +
        "    float e = smoothstep(0.16, 0.45, mag) * lit;\n" +
        "    K = mix(K, vec3(1.0, 0.82, 0.15), e * p_edge);\n" +
        "  }\n" +
        "  gl_FragColor = vec4(clamp(K, 0.0, 1.0), 1.0);\n" +
        "}\n"

    /**
     * Pass 6a: Copy dehazed full-res buffer down to 1/2 res for Cartoon mode.
     */
    const val FS_COPY: String = HEAD +
        "uniform sampler2D uSrc;\n" +
        "void main() { gl_FragColor = vec4(texture2D(uSrc, v).rgb, 1.0); }\n"

    /**
     * Pass 6b: Sobel -> structure tensor (E, F, G) encoded for 8-bit storage.
     */
    const val FS_ST: String = HEAD +
        "uniform sampler2D uSrc;\n" +
        "uniform vec2 uTs;\n" +
        "float L(vec2 o) { return lum(texture2D(uSrc, v + o * uTs).rgb); }\n" +
        "void main() {\n" +
        "  float tl = L(vec2(-1.0,  1.0)), tc = L(vec2(0.0,  1.0)), tr = L(vec2(1.0,  1.0));\n" +
        "  float ml = L(vec2(-1.0,  0.0)),                          mr = L(vec2(1.0,  0.0));\n" +
        "  float bl = L(vec2(-1.0, -1.0)), bc = L(vec2(0.0, -1.0)), br = L(vec2(1.0, -1.0));\n" +
        "  vec2 g = vec2((tr + 2.0 * mr + br) - (tl + 2.0 * ml + bl), (tl + 2.0 * tc + tr) - (bl + 2.0 * bc + br));\n" +
        "  float m = length(g);\n" +
        "  vec2 u = m > 1e-5 ? g / m * sqrt(clamp(m * 4.0, 0.0, 1.0)) : vec2(0.0);\n" +
        "  gl_FragColor = vec4(u.x * u.x, u.x * u.y * 0.5 + 0.5, u.y * u.y, 1.0);\n" +
        "}\n"

    /**
     * Pass 6c: Orientation-aligned separable bilateral filter (across edges: uAlong=0, along: uAlong=1).
     */
    const val FS_BILAT: String = TOON_HEAD +
        "uniform sampler2D uSrc, uST;\n" +
        "uniform vec2 uTs;\n" +
        "uniform float uAlong, uSr;\n" +
        "void main() {\n" +
        "  vec2 g = gradDir(texture2D(uST, v));\n" +
        "  vec2 d = uAlong > 0.5 ? vec2(-g.y, g.x) : g;\n" +
        "  float st = uAlong > 0.5 ? 1.5 : 1.0, sig = uAlong > 0.5 ? 4.0 : 2.0;\n" +
        "  float k = 1.0 / (2.0 * max(uSr * uSr, 0.0001));\n" +
        "  vec3 c = texture2D(uSrc, v).rgb, s = c;\n" +
        "  float ws = 1.0;\n" +
        "  for (int i = 1; i <= 5; i++) {\n" +
        "    float x = float(i) * st;\n" +
        "    float wsp = exp(-x * x / (2.0 * sig * sig));\n" +
        "    vec3 a = texture2D(uSrc, v + d * x * uTs).rgb;\n" +
        "    vec3 b = texture2D(uSrc, v - d * x * uTs).rgb;\n" +
        "    vec3 da = a - c, db = b - c;\n" +
        "    float wa = wsp * exp(-dot(da, da) * k);\n" +
        "    float wb = wsp * exp(-dot(db, db) * k);\n" +
        "    s += a * wa + b * wb;\n" +
        "    ws += wa + wb;\n" +
        "  }\n" +
        "  gl_FragColor = vec4(s / ws, 1.0);\n" +
        "}\n"

    /**
     * Pass 6d: Difference of Gaussians outlines (R) + dual-width bright-ridge lane detector (G).
     */
    const val FS_DOG: String = TOON_HEAD +
        "uniform sampler2D uSrc, uST;\n" +
        "uniform vec2 uTs;\n" +
        "float Ls(vec2 o) { return lum(texture2D(uSrc, v + o * uTs).rgb); }\n" +
        "void main() {\n" +
        "  vec2 g = gradDir(texture2D(uST, v));\n" +
        "  float s1 = 0.0, w1 = 0.0, s2 = 0.0, w2 = 0.0;\n" +
        "  for (int i = -5; i <= 5; i++) {\n" +
        "    float x = float(i);\n" +
        "    float l = Ls(g * x);\n" +
        "    float a = exp(-x * x * 0.5);\n" +
        "    float b = exp(-x * x / 5.12);\n" +
        "    s1 += l * a; w1 += a;\n" +
        "    s2 += l * b; w2 += b;\n" +
        "  }\n" +
        "  float D = s1 / w1 - s2 / w2;\n" +
        "  float L0 = Ls(vec2(0.0));\n" +
        "  float r1 = min(L0 - Ls(g * 2.5), L0 - Ls(-g * 2.5));\n" +
        "  float r2 = min(L0 - Ls(g * 6.0), L0 - Ls(-g * 6.0));\n" +
        "  gl_FragColor = vec4(clamp(D * 3.0 + 0.5, 0.0, 1.0), clamp(max(r1, r2) * 2.0, 0.0, 1.0), 0.0, 1.0);\n" +
        "}\n"

    /**
     * Pass 6e: Flow line integral along edge tangent to connect smooth strokes.
     */
    const val FS_FLOW: String = TOON_HEAD +
        "uniform sampler2D uSrc, uST;\n" +
        "uniform vec2 uTs;\n" +
        "void main() {\n" +
        "  vec4 acc = texture2D(uSrc, v);\n" +
        "  float ws = 1.0;\n" +
        "  vec2 g0 = gradDir(texture2D(uST, v));\n" +
        "  vec2 t0 = vec2(-g0.y, g0.x);\n" +
        "  for (int s = 0; s < 2; s++) {\n" +
        "    vec2 p = v;\n" +
        "    vec2 t = s == 0 ? t0 : -t0;\n" +
        "    for (int i = 1; i <= 8; i++) {\n" +
        "      vec2 g = gradDir(texture2D(uST, p));\n" +
        "      vec2 t2 = vec2(-g.y, g.x);\n" +
        "      t = dot(t2, t) < 0.0 ? -t2 : t2;\n" +
        "      p += t * uTs;\n" +
        "      float x = float(i);\n" +
        "      float w = exp(-x * x / 18.0);\n" +
        "      acc += texture2D(uSrc, p) * w;\n" +
        "      ws += w;\n" +
        "    }\n" +
        "  }\n" +
        "  gl_FragColor = acc / ws;\n" +
        "}\n"

    /**
     * Pass 6f: Cel shading + ink outlines + lane paint + optional split-screen compare.
     */
    const val FS_TOON: String = HEAD +
        "uniform sampler2D uBase, uEdge, uRaw;\n" +
        "uniform float p_levels, p_ink, p_edge, p_mono, uCompare, uSplit, uLineW;\n" +
        "uniform vec4 uOutUv;\n" +
        "void main() {\n" +
        "  vec2 uv = v * uOutUv.xy + uOutUv.zw;\n" +
        "  if (uCompare > 0.5) {\n" +
        "    if (abs(v.x - uSplit) < uLineW) { gl_FragColor = vec4(1.0); return; }\n" +
        "    if (v.x < uSplit) { gl_FragColor = vec4(texture2D(uRaw, uv).rgb, 1.0); return; }\n" +
        "  }\n" +
        "  vec3 c = texture2D(uBase, uv).rgb;\n" +
        "  float L = lum(c);\n" +
        "  vec3 ch = clamp(c / max(L, 0.02), 0.0, 2.0);\n" +
        "  float f = L * p_levels;\n" +
        "  float Lq = (floor(f) + smoothstep(0.3, 0.7, fract(f))) / p_levels;\n" +
        "  vec3 col = Lq * mix(vec3(1.0), ch, 0.85 * (1.0 - p_mono));\n" +
        "  vec4 e = texture2D(uEdge, uv);\n" +
        "  float D = (e.r - 0.5) / 3.0, R = e.g * 0.5;\n" +
        "  float ink = 1.0 - smoothstep(-0.025, -0.006, D);\n" +
        "  col = mix(col, vec3(0.02, 0.02, 0.03), ink * p_ink);\n" +
        "  float lane = smoothstep(0.03, 0.08, R);\n" +
        "  col = mix(col, vec3(1.0, 0.85, 0.2), lane * p_edge);\n" +
        "  gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);\n" +
        "}\n"

    val ALL_FRAGMENT_SHADERS: Map<String, String> = mapOf(
        "oes_to_2d" to FS_OES_TO_2D,
        "bitmap_flip_y" to FS_BITMAP_FLIP_Y,
        "acc" to FS_ACC,
        "down1" to FS_DOWN1,
        "down2" to FS_DOWN2,
        "blur" to FS_BLUR,
        "final" to FS_FINAL,
        "copy" to FS_COPY,
        "st" to FS_ST,
        "bilat" to FS_BILAT,
        "dog" to FS_DOG,
        "flow" to FS_FLOW,
        "toon" to FS_TOON,
    )
}
