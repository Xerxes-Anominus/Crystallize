#define HIGHP

uniform sampler2D u_texture;
uniform sampler2D u_scene;
uniform float u_time;
uniform float u_cloak;
uniform float u_rim;
uniform float u_distort;
uniform float u_flash;
uniform float u_radius;
uniform float u_pxPerUnit;
uniform float u_hasScene;
uniform vec2  u_sceneSize;
uniform vec2  u_uvMin;
uniform vec2  u_uvMax;
uniform vec2  u_texel;
uniform vec3  u_color;
uniform sampler2D u_lut;
uniform float u_gon;
uniform vec2  u_gdir;
uniform float u_ginv;
uniform float u_gshift;

varying vec4 v_color;
varying vec4 v_mix_color;
varying vec2 v_texCoords;
varying vec2 v_local;

float hash21(vec2 p){
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p){
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x), f.y);
}

void main(){
    vec4 c = texture2D(u_texture, v_texCoords);
    if(c.a < 0.01) discard;

    float gt   = dot(v_local, u_gdir) * u_ginv + u_gshift;
    vec3  gcol = mix(vec3(1.0), texture2D(u_lut, vec2(fract(gt), 0.5)).rgb, u_gon);
    vec3  base = mix(c.rgb * gcol * v_color.rgb, v_mix_color.rgb, v_mix_color.a);
    float a0   = c.a * v_color.a;

    float n     = hash21(floor(v_local * 2.0));
    float r     = 1.0 - u_cloak;
    float solid = step(n, r);
    float edge  = (1.0 - solid) * (1.0 - smoothstep(0.0, 0.16, n - r)) * step(0.001, r);

    float nb = texture2D(u_texture, v_texCoords + vec2( u_texel.x * 1.5, 0.0)).a
             + texture2D(u_texture, v_texCoords + vec2(-u_texel.x * 1.5, 0.0)).a
             + texture2D(u_texture, v_texCoords + vec2(0.0,  u_texel.y * 1.5)).a
             + texture2D(u_texture, v_texCoords + vec2(0.0, -u_texel.y * 1.5)).a;
    float rimMask = clamp(1.0 - nb * 0.25, 0.0, 1.0) * c.a;
    float shim    = 0.6 + 0.4 * sin(u_time * 2.0 + (v_local.x + v_local.y) * 0.35);

    float R  = max(u_radius, 1.0);
    vec2  q  = v_local / R;
    float ql = length(q);
    vec2  qn = q / max(1.0, ql);
    float dome = sqrt(max(0.0, 1.0 - min(dot(qn, qn), 1.0)));
    vec2  lens = -qn * (1.0 - dome) * 0.9 + qn * dome * 0.25;

    vec2 sp  = v_local * 0.3;
    vec2 wob = vec2(noise(sp + vec2(u_time * 0.9, 0.0)),
                    noise(sp + vec2(7.3, u_time * 0.8 + 3.1))) - 0.5;

    vec2 offW  = (lens * 0.8 + wob * 1.2) * u_distort;
    vec2 offUV = offW * u_pxPerUnit / u_sceneSize;
    vec2 suv   = clamp(gl_FragCoord.xy / u_sceneSize + offUV, u_uvMin, u_uvMax);
    vec3 bg    = texture2D(u_scene, suv).rgb;

    float ga  = u_hasScene;
    vec3  rgb = bg;
    rgb = mix(rgb, v_mix_color.rgb, v_mix_color.a * u_flash);
    float rim = clamp(rimMask * u_rim * shim, 0.0, 1.0);
    rgb = mix(rgb, u_color, rim);
    rgb += u_color * edge * 1.2;
    float gA = max(ga, max(rim, edge * 0.9));

    vec3  outRgb = mix(rgb, base, solid);
    float outA   = mix(gA, 1.0, solid) * a0;

    gl_FragColor = vec4(min(outRgb, vec3(1.0)), clamp(outA, 0.0, 1.0));
}