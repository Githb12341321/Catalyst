#version 330

layout(std140) uniform EvaParams {
    mat4 invProjection;
    mat4 invView;
    vec4 skyConfig; // x = time, y = rotation, z = brightness, w = opacity
};

uniform sampler2D SkySampler;
uniform sampler2D MainDepthSampler;

in vec2 texCoord;

out vec4 fragColor;

const float PI = 3.141592653589793;

void main() {
    float depth = texelFetch(MainDepthSampler, ivec2(gl_FragCoord.xy), 0).r;
    if (depth < 0.999999) discard;

    float time = skyConfig.x;
    float rotation = skyConfig.y;
    float brightness = skyConfig.z;
    float opacity = skyConfig.w;

    vec2 ndc = texCoord * 2.0 - 1.0;
    vec4 viewPos = invProjection * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(viewPos.xyz / viewPos.w);
    dir = normalize((invView * vec4(dir, 0.0)).xyz);

    float angle = rotation + time * 0.005;
    float c = cos(angle);
    float s = sin(angle);
    dir = vec3(c * dir.x - s * dir.z, dir.y, s * dir.x + c * dir.z);

    float u = atan(dir.z, dir.x) / (2.0 * PI) + 0.5;
    float v = acos(clamp(dir.y, -1.0, 1.0)) / PI;
    vec3 sky = textureLod(SkySampler, vec2(u, v), 0.0).rgb;

    // Subtle shimmer on the brightest texels so the star field feels alive.
    float luminance = dot(sky, vec3(0.299, 0.587, 0.114));
    float twinkle = smoothstep(0.45, 0.95, luminance) * sin(time * 1.7 + u * 97.0 + v * 53.0);
    sky += twinkle * 0.035;

    // Deepen the zenith slightly and let the horizon breathe.
    sky *= mix(1.06, 0.92, smoothstep(0.35, 0.62, v));

    fragColor = vec4(max(sky, 0.0) * brightness, opacity);
}
