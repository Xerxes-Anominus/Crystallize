#define HIGHP

uniform sampler2D u_texture;
uniform sampler2D u_lut;
uniform vec2  u_gdir;
uniform float u_ginv;
uniform float u_gshift;

varying vec4 v_color;
varying vec4 v_mix_color;
varying vec2 v_texCoords;
varying vec2 v_local;

void main(){
    vec4 c = texture2D(u_texture, v_texCoords);
    float t = dot(v_local, u_gdir) * u_ginv + u_gshift;
    c.rgb *= texture2D(u_lut, vec2(fract(t), 0.5)).rgb;
    gl_FragColor = v_color * mix(c, vec4(v_mix_color.rgb, c.a), v_mix_color.a);
}