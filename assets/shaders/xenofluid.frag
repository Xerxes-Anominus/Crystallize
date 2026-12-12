#define HIGHP

uniform sampler2D u_texture;

uniform vec2 u_campos;
uniform vec2 u_resolution;
uniform float u_time;

varying vec2 v_texCoords;

float hash(vec2 p){
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

vec2 hash2(vec2 p){
    return vec2(hash(p), hash(p + 19.19));
}

void main(){
    vec2 c = v_texCoords;
    vec2 v = vec2(1.0 / u_resolution.x, 1.0 / u_resolution.y);
    vec2 coords = vec2(c.x / v.x + u_campos.x, c.y / v.y + u_campos.y);
    float t = u_time / 60.0;

    vec2 warp = vec2(sin(coords.y / 9.0 + t * 1.3), cos(coords.x / 11.0 + t * 1.1)) * v * 1.5;
    vec4 sampled = texture2D(u_texture, c + warp);

    vec2 p = coords / 14.0;
    vec2 ip = floor(p);
    vec2 fp = fract(p);
    float d1 = 8.0;
    float d2 = 8.0;
    vec2 id = vec2(0.0);

    for(int j = -1; j <= 1; j++){
        for(int i = -1; i <= 1; i++){
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash2(ip + g);
            o = 0.5 + 0.45 * sin(t * 0.6 + 6.2831 * o);
            float d = length(g + o - fp);

            if(d < d1){
                d2 = d1;
                d1 = d;
                id = ip + g;
            }else if(d < d2){
                d2 = d;
            }
        }
    }

    float edge = smoothstep(0.0, 0.12, d2 - d1);
    float cell = hash(id);
    float pulse = 0.5 + 0.5 * sin(t * 1.6 + cell * 6.2831);

    vec3 dark = vec3(0.32, 0.05, 0.45);
    vec3 light = vec3(0.93, 0.70, 1.0);
    vec3 col = mix(sampled.rgb, mix(dark, light, cell * 0.55 + pulse * 0.25), 0.55);

    col += (1.0 - edge) * 0.35 * light;
    col *= 0.85 + 0.3 * pulse * step(0.82, cell);

    gl_FragColor = vec4(col, min(sampled.a * 100.0, 1.0));
}