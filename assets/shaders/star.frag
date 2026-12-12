#define HIGHP

uniform float u_time;
uniform vec3 u_campos;
uniform vec3 u_c0;
uniform vec3 u_c1;
uniform vec3 u_c2;
uniform vec3 u_c3;
uniform float u_corona;
uniform float u_scale;
uniform float u_radius;
uniform mat4 u_inv;
uniform float u_expo;

const int LOOPS = 6;
const float TAU = 6.2831853;

struct Site{ vec3 n; vec3 tg; vec3 bt; vec4 P; vec2 L; };

varying vec3 v_obj;
varying vec3 v_wnorm;
varying vec3 v_wpos;

vec3 hash33(vec3 p){
    p = vec3(dot(p, vec3(127.1, 311.7, 74.7)), dot(p, vec3(269.5, 183.3, 246.1)), dot(p, vec3(113.5, 271.9, 124.6)));
    return fract(sin(p) * 43758.5453123);
}

float hash13(vec3 p){
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float vnoise(vec3 x){
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash13(i + vec3(0, 0, 0)), hash13(i + vec3(1, 0, 0)), f.x),
                   mix(hash13(i + vec3(0, 1, 0)), hash13(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash13(i + vec3(0, 0, 1)), hash13(i + vec3(1, 0, 1)), f.x),
                   mix(hash13(i + vec3(0, 1, 1)), hash13(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p){
    float a = 0.5;
    float s = 0.0;
    for(int i = 0; i < 5; i++){
        s += a * vnoise(p);
        p = p * 2.03 + vec3(17.1, 3.7, 9.2);
        a *= 0.5;
    }
    return s / 0.96875;
}

vec2 worley(vec3 p, float t){
    vec3 i = floor(p);
    vec3 f = fract(p);
    float f1 = 8.0;
    float f2 = 8.0;

    for(int z = -1; z <= 1; z++){
        for(int y = -1; y <= 1; y++){
            for(int x = -1; x <= 1; x++){
                vec3 g = vec3(float(x), float(y), float(z));
                vec3 o = hash33(i + g);
                o = 0.5 + 0.45 * sin(t + 6.2831 * o);
                vec3 r = g + o - f;
                float d = dot(r, r);

                if(d < f1){
                    f2 = f1;
                    f1 = d;
                }else if(d < f2){
                    f2 = d;
                }
            }
        }
    }

    return vec2(sqrt(f1), sqrt(f2));
}


float h11(float x){
    return fract(sin(x * 91.3458) * 47453.5453);
}

float gauss(float x, float c, float w){
    float d = (x - c) / w;
    return exp(-d * d);
}

Site site(int i){
    {
        float fi = float(i);
        float period = 15.0 + 11.0 * h11(fi * 3.17 + 1.0);
        float ph = u_time / period + h11(fi * 7.31 + 2.0) * 3.0;
        float cyc = floor(ph);
        float life = fract(ph);
        float sd = fi * 17.31 + cyc * 3.77;

        float y = (h11(sd + 0.1) * 2.0 - 1.0) * 0.82;
        float lon = h11(sd + 0.2) * TAU;
        float rr = sqrt(1.0 - y * y);
        vec3 n = vec3(rr * cos(lon), y, rr * sin(lon));
        vec3 east = normalize(cross(vec3(0.0, 1.0, 0.0), n));
        vec3 north = cross(n, east);
        float ang = h11(sd + 0.3) * 3.14159;
        vec3 tg = east * cos(ang) + north * sin(ang);

        float erupts = step(0.45, h11(sd + 0.4));
        float span = 0.10 + 0.15 * h11(sd + 0.5);
        float height = 0.16 + 0.34 * h11(sd + 0.6);
        float fadeIn = smoothstep(0.0, 0.10, life);
        float fadeOut = 1.0 - smoothstep(erupts > 0.5 ? 0.80 : 0.72, 1.0, life);

        float flash = erupts > 0.5 ? gauss(life, 0.56, 0.06) : 0.45 * gauss(life, 0.14, 0.05);

        return Site(n, tg, cross(n, tg), vec4(span, height, fadeIn * fadeOut, erupts), vec2(life, flash));
    }
}

float plasma(Site S, vec3 p, out float heightFrac){
    vec3 n = S.n;
    vec4 P = S.P;
    float life = S.L.x;
    heightFrac = 0.0;

    float pn = dot(p, n);
    if(pn < 0.25) return 0.0;

    float lift = P.w * smoothstep(0.55, 1.0, life);
    float span = P.x * (1.0 + 0.9 * lift);
    float u = atan(dot(p, S.tg), pn);
    float au = abs(u);
    if(au > span) return 0.0;

    float grow = smoothstep(0.0, 0.5, life);
    float h = P.y * grow * (1.0 + 2.6 * lift) * sqrt(max(0.0, 1.0 - (u / span) * (u / span)));
    float r = length(p);
    float dr = r - (1.0 + h);
    float lat = dot(p, S.bt);
    float th = 0.03 + 0.03 * grow;
    float lw = 0.045 + 0.04 * grow;

    float strands = 0.55 + 0.9 * vnoise(vec3(u * 26.0, lat * 55.0, u_time * 0.4 + S.P.x * 40.0));
    float d = exp(-(dr * dr) / (th * th)) * exp(-(lat * lat) / (lw * lw)) * strands;

    d += 0.5 * exp(-((dr + 0.045) * (dr + 0.045)) / (th * th * 2.0)) * exp(-(lat * lat) / (lw * lw * 1.6)) * strands;

    heightFrac = clamp(h / 0.9, 0.0, 1.0);
    return d * P.z;
}

float blob(Site S, vec3 p){
    vec4 P = S.P;
    float life = S.L.x;
    if(P.w < 0.5 || life < 0.56) return 0.0;

    float q = (life - 0.56) / 0.44;
    vec3 c = S.n * (1.0 + P.y * 1.3 + q * 2.1);
    float rad = 0.06 + 0.14 * q;
    vec3 dp = p - c;
    float body = exp(-dot(dp, dp) / (rad * rad));

    float along = dot(p, S.n);
    float tail = exp(-dot(p - S.n * along, p - S.n * along) / (0.03 * 0.03))
        * smoothstep(1.0 + P.y, length(c), along) * step(along, length(c)) * 0.2;
    return (body + tail) * (1.0 - q) * smoothstep(0.56, 0.62, life);
}

float flareAt(vec3 d){
    float f = 0.0;

    for(int i = 0; i < LOOPS; i++){
        Site S = site(i);
        float flash = S.L.y * S.P.z;
        if(flash < 0.01) continue;
        float span = S.P.x;
        vec3 f1 = normalize(S.n * cos(span) + S.tg * sin(span));
        vec3 f2 = normalize(S.n * cos(span) - S.tg * sin(span));
        float a1 = 1.0 - dot(d, f1);
        float a2 = 1.0 - dot(d, f2);
        float feet = exp(-a1 * 700.0) + exp(-a2 * 700.0);
        float lat = dot(d, S.bt);
        float u = atan(dot(d, S.tg), dot(d, S.n));
        float ribbon = exp(-(lat * lat) / 0.00045) * (1.0 - smoothstep(span * 0.8, span, abs(u))) * step(0.0, dot(d, S.n)) * 0.45;
        f += flash * (feet * 1.6 + ribbon);
    }

    return f;
}

vec3 ramp(float h){
    if(h < 0.34) return mix(u_c0, u_c1, smoothstep(0.0, 0.34, h));
    if(h < 0.68) return mix(u_c1, u_c2, smoothstep(0.34, 0.68, h));
    return mix(u_c2, u_c3, smoothstep(0.68, 1.0, h));
}

void main(){
    vec3 N = normalize(v_wnorm);
    vec3 V = normalize(u_campos - v_wpos);
    float mu = clamp(dot(N, V), 0.0, 1.0);

    if(u_corona > 0.5){
        float sc = u_scale * sqrt(max(0.0, 1.0 - mu * mu));
        vec3 glow = vec3(0.0);

        if(sc >= 1.0){
            float x = (sc - 1.0) / (u_scale - 1.0);
            float a = exp(-x * 6.5) * (1.0 - x);
            vec3 d = normalize(v_obj);
            float streak = fbm(d * 3.5 + vec3(0.0, u_time * 0.02, 0.0));
            a *= 0.45 + 1.1 * streak;
            float inner = exp(-x * 26.0);
            vec3 gc = mix(u_c2, u_c1, clamp(x * 2.2, 0.0, 1.0)) * 1.15;
            glow = gc * clamp(a * 0.85 + inner * 0.28, 0.0, 1.0);
        }

        vec3 camO = (u_inv * vec4(u_campos, 1.0)).xyz / u_radius;
        vec3 pO = v_obj / u_radius;
        vec3 rd = normalize(pO - camO);

        float bq = dot(pO, rd);
        float cq = dot(pO, pO) - u_scale * u_scale * 0.9999;
        float tEnd = -bq + sqrt(max(0.0, bq * bq - cq));
        float sb = bq * bq - (dot(pO, pO) - 1.0);
        if(sb > 0.0){
            float tStar = -bq - sqrt(sb);
            if(tStar > 0.0) tEnd = min(tEnd, tStar);
        }

        float dt = tEnd / 30.0;
        float jitter = hash13(v_obj * 91.7 + u_time);
        vec3 acc = vec3(0.0);

        for(int i = 0; i < LOOPS; i++){
            Site S = site(i);

            for(int k = 0; k < 30; k++){
                vec3 q = pO + rd * (dt * (float(k) + jitter));
                float rq = length(q);
                if(rq < 1.0) break;
                if(dot(q, S.n) < 0.25 * rq) continue;

                float h;
                float dens = plasma(S, q, h) + blob(S, q) * 1.4;

                if(dens > 0.001){
                    float height = clamp((rq - 1.0) * 1.1, 0.0, 1.0);
                    vec3 pc = mix(u_c3, u_c1, smoothstep(0.0, 0.6, height));
                    pc = mix(pc, u_c0 * 2.0 + u_c1 * 0.3, smoothstep(0.55, 1.0, height) * 0.5);
                    acc += pc * dens * dt * 5.5;
                }
            }
        }

        vec3 rgb = glow + acc * (1.0 + 0.5 * u_expo);
        gl_FragColor = vec4(rgb, 1.0);
        return;
    }

    vec3 p = normalize(v_obj);
    vec3 d0 = p;
    float lat = p.y;

    float rot = u_time * 0.02 * (1.0 - 0.3 * lat * lat);
    float cs = cos(rot);
    float sn = sin(rot);
    p = vec3(cs * p.x - sn * p.z, p.y, sn * p.x + cs * p.z);

    float t = u_time * 0.2;
    vec3 w = vec3(fbm(p * 3.0 + t * 0.05), fbm(p * 3.0 + 7.3 - t * 0.05), fbm(p * 3.0 + 3.1));
    vec3 q = p + (w - 0.5) * 0.07;

    vec2 g = worley(q * 30.0, t * 0.6);
    float lane = 1.0 - smoothstep(0.0, 0.30, g.y - g.x);
    float core = 1.0 - smoothstep(0.0, 0.7, g.x);
    float heat = 0.60 + 0.30 * core - 0.40 * lane;

    vec2 sg = worley(q * 9.0, t * 0.15);
    heat -= 0.12 * (1.0 - smoothstep(0.0, 0.22, sg.y - sg.x));
    heat += (fbm(q * 16.0 + t * 0.08) - 0.5) * 0.22;

    float sp = fbm(q * vec3(2.4, 3.2, 2.4) + vec3(11.0));
    float belt = smoothstep(0.66, 0.34, abs(p.y)) * smoothstep(0.02, 0.16, abs(p.y));
    float pen = smoothstep(0.575, 0.635, sp) * belt;
    float umb = smoothstep(0.655, 0.71, sp) * belt;
    heat = mix(heat, heat - 0.30, pen);
    heat = mix(heat, 0.0, umb);

    float fac = smoothstep(0.56, 0.74, fbm(q * 6.5 + vec3(5.0)));
    heat += fac * (0.06 + 0.22 * pow(1.0 - mu, 2.0)) * (1.0 - umb);
    heat = clamp(heat, 0.0, 1.0);

    float flare = flareAt(d0);
    vec3 col = ramp(heat) * 1.18;
    col += u_c3 * flare * 2.2;

    float limb = 1.0 - 0.68 * (1.0 - mu);
    col *= limb;
    col = mix(col, col * (u_c1 / max(max(u_c1.r, u_c1.g), u_c1.b)), (1.0 - mu) * 0.6);

    vec3 white = vec3(1.0, 0.93, 1.0) * (1.25 + 0.5 * pow(mu, 0.6));
    col = mix(col, mix(white, col * 1.6, 0.18 * (1.0 - mu)), u_expo * 0.92);

    gl_FragColor = vec4(col, 1.0);
}