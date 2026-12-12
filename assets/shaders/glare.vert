attribute vec4 a_position;

uniform mat4 u_proj;
uniform mat4 u_trans;
uniform vec2 u_pscale;
uniform float u_size;

varying vec2 v_uv;

void main(){
    vec4 c = u_proj * u_trans * vec4(0.0, 0.0, 0.0, 1.0);
    v_uv = a_position.xy;
    
    c.xy += a_position.xy * u_size * u_pscale;
    gl_Position = c;
}