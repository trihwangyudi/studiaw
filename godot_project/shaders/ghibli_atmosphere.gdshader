shader_type canvas_item;

uniform float time_sec = 0.0;
uniform float rays_intensity = 0.20;
uniform float warmth_amount = 0.14;
uniform float grain_amount = 0.045;
uniform float vignette_amount = 0.24;
uniform vec2 sun_origin = vec2(0.84, -0.08);

float hash12(vec2 p) {
	vec3 p3 = fract(vec3(p.xyx) * 0.1031);
	p3 += dot(p3, p3.yzx + 33.33);
	return fract((p3.x + p3.y) * p3.z);
}

void fragment() {
	vec2 uv = SCREEN_UV;

	// 1. Volumetric Ghibli diagonal god-rays from upper-right sun
	vec2 delta = uv - sun_origin;
	float dist = length(delta);
	float ang = atan(delta.y, delta.x);
	float ray_wave = sin(ang * 14.0 + time_sec * 0.55) * 0.5 + 0.5;
	float ray_wave2 = sin(ang * 23.0 - time_sec * 0.35 + 1.4) * 0.5 + 0.5;
	float rays = pow(ray_wave * 0.65 + ray_wave2 * 0.35, 2.2) * smoothstep(1.35, 0.08, dist);

	// 2. Warm golden-hour halation wash
	vec3 warm_col = vec3(1.0, 0.90, 0.68);
	vec3 sky_cool = vec3(0.35, 0.52, 0.78);
	float corner_warm = smoothstep(1.2, 0.0, dist);
	vec3 wash = mix(sky_cool * 0.12, warm_col, corner_warm);

	// 3. Cold-press watercolor paper grain
	float n = hash12(floor(FRAGCOORD.xy * 0.75)) - 0.5;

	// 4. Subtle 35mm anime celluloid vignette
	vec2 centered = uv - vec2(0.5, 0.48);
	float vig = smoothstep(0.38, 0.86, length(centered));

	vec3 rgb = warm_col * (rays * rays_intensity + corner_warm * warmth_amount * 0.4) + wash * warmth_amount * 0.25;
	rgb += vec3(n * grain_amount);
	float alpha = clamp(rays * rays_intensity + corner_warm * warmth_amount * 0.35 + vig * vignette_amount, 0.0, 0.65);

	// Darken edges slightly with warm charcoal violet while brightening sunbeams
	vec3 final_col = mix(rgb, vec3(0.09, 0.07, 0.12), vig * vignette_amount * 1.4);
	COLOR = vec4(final_col, alpha);
}
