const workspace = document.querySelector('#demo-workspace');
const moduleList = document.querySelector('#demo-modules');
const layouts = document.querySelectorAll('[data-layout][aria-pressed]');
const categories = document.querySelectorAll('button[data-category]');
const demoModules = {
  Render: [['Target HUD', true], ['Sky Shader', true], ['Media Player', false], ['Click GUI', true]],
  Player: [['AutoFish', false], ['ChestStealer', false], ['AppleFarmer', true], ['AutoWarden', false]]
};

function select(buttons, selected) {
  buttons.forEach(button => button.setAttribute('aria-pressed', String(button === selected)));
}

function renderModules(category) {
  moduleList.replaceChildren(...demoModules[category].map(module => {
    const button = document.createElement('button');
    const toggle = document.createElement('span');
    button.type = 'button';
    button.className = 'module';
    button.textContent = module[0];
    button.setAttribute('aria-pressed', String(module[1]));
    toggle.className = 'toggle';
    toggle.setAttribute('aria-hidden', 'true');
    button.append(toggle);
    button.addEventListener('click', () => {
      module[1] = !module[1];
      button.setAttribute('aria-pressed', String(module[1]));
    });
    return button;
  }));
}

layouts.forEach(button => button.addEventListener('click', () => {
  select(layouts, button);
  workspace.dataset.layout = button.dataset.layout;
}));
categories.forEach(button => button.addEventListener('click', () => {
  select(categories, button);
  renderModules(button.dataset.category);
}));
renderModules('Render');

const historyList = document.querySelector('#history');
if (typeof changelogHistory !== 'undefined') {
  changelogHistory.forEach(entry => {
    const details = document.createElement('details');
    const summary = document.createElement('summary');
    const date = document.createElement('span');
    const intro = document.createElement('p');
    const list = document.createElement('ul');
    summary.textContent = entry.version;
    date.textContent = entry.dateRu;
    summary.append(date);
    intro.textContent = entry.summaryRu;
    entry.items.forEach(item => {
      const row = document.createElement('li');
      // These descriptions are maintained in the local releases.js file.
      row.innerHTML = item.ru;
      list.append(row);
    });
    details.append(summary, intro, list);
    historyList.append(details);
  });
}

function drawVoxel() {
  const canvas = document.querySelector('#voxel');
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  const cx = 500, cy = 460;
  const point = (x, y, z) => [cx + (x - y) * 67, cy + (x + y) * 34 - z * 74];

  function polygon(points, color, edge) {
    ctx.beginPath();
    points.forEach(([x, y], i) => i ? ctx.lineTo(x, y) : ctx.moveTo(x, y));
    ctx.closePath();
    ctx.fillStyle = color;
    ctx.fill();
    if (edge) {
      ctx.strokeStyle = edge;
      ctx.lineWidth = 1.6;
      ctx.stroke();
    }
  }

  function box(x, y, z, size, colors, height = size) {
    const edge = '#2c1e426e';
    const a = point(x, y, z + height), b = point(x + size, y, z + height);
    const c = point(x + size, y + size, z + height), d = point(x, y + size, z + height);
    const e = point(x + size, y, z), f = point(x + size, y + size, z), g = point(x, y + size, z);
    polygon([d, c, f, g], colors[1], edge);
    polygon([b, c, f, e], colors[2], edge);
    polygon([a, b, c, d], colors[0], edge);
    ctx.strokeStyle = '#ffffff52';
    ctx.lineWidth = 1.8;
    ctx.beginPath(); ctx.moveTo(...d); ctx.lineTo(...a); ctx.lineTo(...b); ctx.stroke();
  }

  const lilac = ['#d3b6fd', '#8965c0', '#644397'];
  const dusk = ['#a88fdc', '#694699', '#4b326e'];
  const bright = ['#eeffb6', '#b0cf69', '#79973c'];
  const lime = ['#dff78d', '#a8c659', '#7e9c43'];

  function orbit(rx, ry, angle, stroke, dashed) {
    ctx.setLineDash(dashed ? [5, 10] : []);
    ctx.beginPath();
    ctx.ellipse(cx, 425, rx, ry, angle, 0, Math.PI * 2);
    ctx.strokeStyle = stroke;
    ctx.lineWidth = 1.5;
    ctx.stroke();
    ctx.setLineDash([]);
  }
  orbit(380, 240, -.4, '#e2caff62', true);
  orbit(355, 197, .28, '#f4e3ff7b', false);
  orbit(400, 267, -.38, '#e2caff29', false);

  const halo = ctx.createRadialGradient(cx, 378, 15, cx, 378, 267);
  halo.addColorStop(0, '#ddfb8d62');
  halo.addColorStop(1, '#ddfb8d00');
  ctx.fillStyle = halo;
  ctx.fillRect(220, 100, 560, 560);

  const voxels = [];
  for (let x = -2; x <= 2; x++) {
    for (let y = -2; y <= 2; y++) {
      if (Math.abs(x) === 2 || Math.abs(y) === 2) {
        if (x === y && Math.abs(x) === 2) continue;
        const palette = (x - y) % 3 === 0 ? dusk : lilac;
        voxels.push([x, y, -.95, .96, palette, .54]);
        if ((x + 2 * y + 6) % 4 === 0) voxels.push([x, y, -.37, .96, palette, .32]);
      }
    }
  }
  voxels.push([-1.9,-1.7,-1.75,.65,dusk], [1.32,1.34,-1.6,.65,dusk],
    [-.86,-.87,-.25,1.72,lime], [-.65,-.66,1.51,1.29,bright,.42],
    [-.31,-.32,1.97,.61,bright,.24], [-3.23,.72,-.3,.51,lilac],
    [.95,-3.55,1.25,.62,lime], [3.03,1.36,-.35,.49,lilac], [-1.23,2.96,-1.3,.37,dusk]);
  voxels.sort((a,b) => a[0] + a[1] - b[0] - b[1] || a[2] - b[2]);
  voxels.forEach(voxel => box(...voxel));
  [[197,248,14],[824,305,11],[710,158,17],[239,563,10],[819,555,9],[300,687,8],[604,677,12],[425,132,7]].forEach(([x,y,r], index) => {
    polygon([[x-r,y],[x-r*.18,y-r*.18],[x,y-r],[x+r*.18,y-r*.18],[x+r,y],
      [x+r*.18,y+r*.18],[x,y+r],[x-r*.18,y+r*.18]], index % 3 === 0 ? '#eaffac' : '#f1e0ff');
  });
}
drawVoxel();
