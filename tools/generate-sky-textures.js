// Generates the Offline client sky panoramas (2:1 equirectangular PNGs).
// Usage: node tools/generate-sky-textures.js
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const WIDTH = 1024;
const HEIGHT = 512;

/* ---------- tiny PNG encoder ---------- */

const CRC_TABLE = (() => {
    const table = new Uint32Array(256);
    for (let n = 0; n < 256; n++) {
        let c = n;
        for (let k = 0; k < 8; k++) c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
        table[n] = c >>> 0;
    }
    return table;
})();

function crc32(buffer) {
    let c = 0xffffffff;
    for (let i = 0; i < buffer.length; i++) c = CRC_TABLE[(c ^ buffer[i]) & 0xff] ^ (c >>> 8);
    return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
    const length = Buffer.alloc(4);
    length.writeUInt32BE(data.length, 0);
    const typeAndData = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    const crc = Buffer.alloc(4);
    crc.writeUInt32BE(crc32(typeAndData), 0);
    return Buffer.concat([length, typeAndData, crc]);
}

function encodePng(width, height, rgb) {
    const stride = width * 3;
    const raw = Buffer.alloc((stride + 1) * height);
    for (let y = 0; y < height; y++) {
        raw[y * (stride + 1)] = 0;
        rgb.copy(raw, y * (stride + 1) + 1, y * stride, y * stride + stride);
    }
    const ihdr = Buffer.alloc(13);
    ihdr.writeUInt32BE(width, 0);
    ihdr.writeUInt32BE(height, 4);
    ihdr[8] = 8;
    ihdr[9] = 2;
    ihdr[10] = 0;
    ihdr[11] = 0;
    ihdr[12] = 0;
    return Buffer.concat([
        Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
        chunk('IHDR', ihdr),
        chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
        chunk('IEND', Buffer.alloc(0)),
    ]);
}

/* ---------- seamless value noise / fbm ---------- */

function hash(x, y, seed) {
    let h = Math.imul(x | 0, 374761393) ^ Math.imul(y | 0, 668265263) ^ Math.imul(seed | 0, 2246822519);
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    h ^= h >>> 16;
    return (h >>> 0) / 4294967295;
}

function smooth(t) {
    return t * t * (3 - 2 * t);
}

function lerp(a, b, t) {
    return a + (b - a) * t;
}

// x is periodic with `period` lattice cells so the panorama wraps seamlessly.
function noise2(x, y, period, seed) {
    const ix = Math.floor(x);
    const iy = Math.floor(y);
    const fx = smooth(x - ix);
    const fy = smooth(y - iy);
    const wrap = (n) => ((n % period) + period) % period;
    const a = hash(wrap(ix), iy, seed);
    const b = hash(wrap(ix + 1), iy, seed);
    const c = hash(wrap(ix), iy + 1, seed);
    const d = hash(wrap(ix + 1), iy + 1, seed);
    return lerp(lerp(a, b, fx), lerp(c, d, fx), fy);
}

function fbm(u, v, period, octaves, seed, gain = 0.5) {
    let sum = 0;
    let amplitude = 0.5;
    let total = 0;
    let p = period;
    for (let i = 0; i < octaves; i++) {
        sum += noise2(u * p, v * p, p, seed + i * 1013) * amplitude;
        total += amplitude;
        amplitude *= gain;
        p *= 2;
    }
    return sum / total;
}

function clamp01(x) {
    return Math.max(0, Math.min(1, x));
}

function smoothstep(edge0, edge1, x) {
    const t = clamp01((x - edge0) / (edge1 - edge0));
    return t * t * (3 - 2 * t);
}

function mix(a, b, t) {
    return [lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t)];
}

function add(target, color) {
    target[0] += color[0];
    target[1] += color[1];
    target[2] += color[2];
}

/* ---------- shared star field ---------- */

function seededRandom(seed) {
    let s = seed >>> 0;
    return () => {
        s = (Math.imul(s, 1664525) + 1013904223) >>> 0;
        return s / 4294967296;
    };
}

function drawStars(pixels, count, seed, maxRadius = 1.6) {
    const random = seededRandom(seed);
    for (let i = 0; i < count; i++) {
        const cx = random() * WIDTH;
        const cy = Math.pow(random(), 1.35) * HEIGHT;
        const brightness = 0.35 + Math.pow(random(), 3.0) * 0.9;
        const radius = 0.35 + Math.pow(random(), 4.0) * maxRadius;
        const tint = random();
        const color = tint > 0.92 ? [190, 210, 255] : tint < 0.08 ? [255, 226, 190] : [235, 240, 255];
        const reach = Math.ceil(radius * 3);
        for (let oy = -reach; oy <= reach; oy++) {
            const y = Math.round(cy + oy);
            if (y < 0 || y >= HEIGHT) continue;
            for (let ox = -reach; ox <= reach; ox++) {
                let x = Math.round(cx + ox);
                x = ((x % WIDTH) + WIDTH) % WIDTH;
                const d = Math.sqrt(ox * ox + oy * oy);
                let falloff = Math.exp(-(d * d) / (2 * radius * radius));
                if (d > radius * 2.5) continue;
                falloff *= brightness;
                const idx = (y * WIDTH + x) * 3;
                pixels[idx] = Math.min(255, pixels[idx] + color[0] * falloff);
                pixels[idx + 1] = Math.min(255, pixels[idx + 1] + color[1] * falloff);
                pixels[idx + 2] = Math.min(255, pixels[idx + 2] + color[2] * falloff);
            }
        }
    }
}

/* ---------- panorama painters ---------- */

function paintGalaxy() {
    const pixels = Buffer.alloc(WIDTH * HEIGHT * 3);
    // Band of the milky way, gently diagonal in the panorama.
    for (let y = 0; y < HEIGHT; y++) {
        const v = y / HEIGHT;
        for (let x = 0; x < WIDTH; x++) {
            const u = x / WIDTH;
            const zenith = [2, 3, 10];
            const horizon = [9, 8, 26];
            let color = mix(zenith, horizon, smoothstep(0.0, 1.0, v));

            const bandCenter = 0.52 + 0.06 * Math.sin(u * Math.PI * 2);
            const band = Math.exp(-Math.pow((v - bandCenter) / 0.16, 2));
            const cloud = fbm(u, v, 6, 6, 17);
            const detail = fbm(u + 0.3, v * 1.7, 12, 5, 91);

            const nebula = clamp01(band * (0.28 + cloud * 0.62) + cloud * 0.14 + detail * 0.075);
            const violet = [86, 52, 158];
            const cyan = [38, 108, 165];
            const magenta = [138, 48, 128];
            const tint = fbm(u * 0.7 + 0.21, v * 0.7, 4, 4, 55);
            let nebulaColor = mix(violet, cyan, smoothstep(0.35, 0.8, tint));
            nebulaColor = mix(nebulaColor, magenta, smoothstep(0.55, 0.95, detail) * 0.5);
            add(color, nebulaColor.map((c) => c * nebula * 0.34));

            const brightCore = Math.exp(-Math.pow((v - bandCenter) / 0.055, 2)) * Math.exp(-Math.pow((u - 0.62) / 0.10, 2));
            add(color, [120, 118, 160].map((c) => c * brightCore * 0.20));

            const ember = Math.pow(fbm(u * 1.9, v * 1.9, 24, 4, 301), 6) * band;
            add(color, [205, 120, 170].map((c) => c * ember * 0.22));

            const idx = (y * WIDTH + x) * 3;
            pixels[idx] = Math.min(255, color[0]);
            pixels[idx + 1] = Math.min(255, color[1]);
            pixels[idx + 2] = Math.min(255, color[2]);
        }
    }
    drawStars(pixels, 2400, 20261210, 1.5);
    return pixels;
}

function paintSunset() {
    const pixels = Buffer.alloc(WIDTH * HEIGHT * 3);
    for (let y = 0; y < HEIGHT; y++) {
        const v = y / HEIGHT;
        for (let x = 0; x < WIDTH; x++) {
            const u = x / WIDTH;
            let color;
            if (v < 0.52) {
                const t = smoothstep(0.0, 0.52, v);
                const zenith = [32, 46, 104];
                const middle = [126, 92, 148];
                const low = [255, 168, 102];
                color = t < 0.55 ? mix(zenith, middle, smoothstep(0.0, 0.55, t)) : mix(middle, low, smoothstep(0.55, 1.0, t));
            } else {
                const t = smoothstep(0.52, 1.0, v);
                color = mix([214, 132, 94], [40, 34, 46], t);
            }

            // Sun glow just above the horizon.
            const du = Math.min(Math.abs(u - 0.68), 1 - Math.abs(u - 0.68));
            const sun = Math.exp(-Math.pow(du / 0.11, 2)) * Math.exp(-Math.pow((v - 0.51) / 0.085, 2));
            add(color, [255, 176, 96].map((c) => c * sun * 0.9));
            add(color, [255, 230, 170].map((c) => c * sun * sun * 0.8));

            // Stretched cloud banks.
            const cloudNoise = fbm(u + v * 0.12, v * 3.2, 7, 5, 401);
            const bandMask = smoothstep(0.40, 0.50, v) * (1 - smoothstep(0.5, 0.62, v));
            const cloud = clamp01((cloudNoise - 0.47) * 3.4) * bandMask;
            const lit = smoothstep(0.0, 0.5, 1 - Math.abs(u - 0.68));
            const cloudColor = mix([120, 74, 96], [255, 196, 146], lit);
            add(color, cloudColor.map((c) => c * cloud * 0.85));

            const high = fbm(u * 1.2, v * 6.0, 5, 4, 777);
            const highMask = smoothstep(0.18, 0.34, v) * (1 - smoothstep(0.5, 0.6, v));
            const wisps = clamp01((high - 0.58) * 4) * highMask;
            add(color, [236, 178, 190].map((c) => c * wisps * 0.35));

            const idx = (y * WIDTH + x) * 3;
            pixels[idx] = Math.min(255, color[0]);
            pixels[idx + 1] = Math.min(255, color[1]);
            pixels[idx + 2] = Math.min(255, color[2]);
        }
    }
    drawStars(pixels, 0, 7717, 1.0);
    return pixels;
}

function paintAurora() {
    const pixels = Buffer.alloc(WIDTH * HEIGHT * 3);
    for (let y = 0; y < HEIGHT; y++) {
        const v = y / HEIGHT;
        for (let x = 0; x < WIDTH; x++) {
            const u = x / WIDTH;
            let color = mix([2, 5, 16], [8, 18, 38], smoothstep(0.0, 0.62, v));
            color = mix(color, [4, 10, 22], smoothstep(0.62, 1.0, v));

            // Several aurora curtains.
            for (let layer = 0; layer < 3; layer++) {
                const seed = 51 + layer * 733;
                const tilt = 0.02 * Math.sin(u * Math.PI * 2 + layer * 1.7);
                const center = 0.40 - layer * 0.075 + tilt + (fbm(u, layer * 0.3, 4, 4, seed) - 0.5) * 0.10;
                const width = 0.055 + layer * 0.02;

                // Vertical rays: high frequency along u, smooth along the curtain.
                const rays = fbm(u * 2.4, v * 0.6 + layer, 48, 4, seed + 11);
                const rayMask = 0.55 + rays * 0.9;

                const distance = Math.abs(v - center);
                let intensity = Math.exp(-Math.pow(distance / width, 2)) * rayMask;
                intensity *= smoothstep(1.0, 0.0, distance / (width * 2.6));
                intensity *= 0.75 + 0.25 * Math.sin(u * Math.PI * 2 * 3 + layer);

                const green = [52, 255, 168];
                const teal = [40, 196, 210];
                const violet = [128, 88, 220];
                const vertical = smoothstep(center - 0.03, center + 0.10, v);
                let auroraColor = mix(green, teal, smoothstep(0.2, 0.8, rays));
                auroraColor = mix(auroraColor, violet, smoothstep(0.55, 1.0, vertical) * 0.55);
                add(color, auroraColor.map((c) => c * intensity * (0.55 - layer * 0.10)));
            }

            // Faint glow near the horizon.
            const horizonGlow = Math.exp(-Math.pow((v - 0.6) / 0.10, 2)) * 0.16;
            add(color, [30, 90, 100].map((c) => c * horizonGlow));

            const idx = (y * WIDTH + x) * 3;
            pixels[idx] = Math.min(255, color[0]);
            pixels[idx + 1] = Math.min(255, color[1]);
            pixels[idx + 2] = Math.min(255, color[2]);
        }
    }
    drawStars(pixels, 3600, 99173, 1.4);
    return pixels;
}

/* ---------- main ---------- */

const output = path.join(__dirname, '..', 'src', 'main', 'resources', 'assets', 'catalyst', 'images', 'sky');
fs.mkdirSync(output, { recursive: true });

const targets = [
    ['galaxy', paintGalaxy],
    ['sunset', paintSunset],
    ['aurora', paintAurora],
];

for (const [name, painter] of targets) {
    const png = encodePng(WIDTH, HEIGHT, painter());
    const file = path.join(output, `${name}.png`);
    fs.writeFileSync(file, png);
    console.log(`${file} (${(png.length / 1024).toFixed(0)} KiB)`);
}
