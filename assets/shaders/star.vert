attribute vec4 a_position;

uniform mat4 u_proj;
uniform mat4 u_trans;

varying vec3 v_obj;
varying vec3 v_wnorm;
varying vec3 v_wpos;

void main(){
    vec4 wp = u_trans * a_position;
    v_obj = a_position.xyz;
    v_wpos = wp.xyz;
    v_wnorm = normalize(wp.xyz - (u_trans * vec4(0.0, 0.0, 0.0, 1.0)).xyz);
    gl_Position = u_proj * wp;
}