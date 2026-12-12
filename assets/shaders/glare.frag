#define HIGHP

uniform float u_time;
uniform float u_expo;
uniform vec3 u_c1;
uniform vec3 u_c2;
uniform vec3 u_c3;

varying vec2 v_uv;

void main(){
    float r = length(v_uv);
    if(r >= 1.0) discard;

    float edge = 1.0 - smoothstep(0.7, 1.0, r);
    float ang = atan(v_uv.y, v_uv.x);

    float core = exp(-r * 5.5);
    float halo = 0.045 / (r * r * 14.0 + 0.045);

    float rays = pow(abs(cos(ang * 4.0 + 0.4)), 90.0) + 0.5 * pow(abs(cos(ang * 4.0 + 0.4 + 0.7854)), 160.0);
    rays *= exp(-r * 4.2) * (0.85 + 0.15 * sin(u_time * 0.9 + ang * 3.0));

    float k = (0.08 + 0.92 * u_expo);
    float i = (core * 0.9 + halo * 1.2 + rays * 0.8) * k * edge;
    vec3 col = mix(u_c1, u_c3, clamp(core * 1.6 + halo * 0.4, 0.0, 1.0));
    col = mix(col, vec3(1.0), clamp(core * 0.9, 0.0, 1.0) * u_expo);

    gl_FragColor = vec4(col * i, 1.0);
}