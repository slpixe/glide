// A deterministic, layered skyline based on Glide's native Canvas header.
export function scene() {
  let seed = 141;
  const rand = n => Math.floor((seed = seed * 16807 % 2147483647) / 2147483647 * n);
  const horizon = 535;
  const sun = 935;
  // Keep the skyline as a cacheable image. Only a few foreground lights
  // need to be inline so that page motion can be paused without JavaScript timers.
  const stars = ['', '', ''];
  const windowsLit = ['', '', '', ''];
  let beacons = '';
  let svg = `<svg xmlns="http://www.w3.org/2000/svg" width="1800" height="760" viewBox="0 0 1800 760">
  <defs>
    <radialGradient id="sky" cx="56%" cy="65%" r="52%">
      <stop stop-color="#ec438c"/><stop offset=".28" stop-color="#872276"/><stop offset=".55" stop-color="#381453"/><stop offset=".85" stop-color="#130d2d"/><stop offset="1" stop-color="#09091b"/>
    </radialGradient>
    <linearGradient id="sun" x2="0" y2="1"><stop stop-color="#ffdf87"/><stop offset=".29" stop-color="#ff9a68"/><stop offset=".57" stop-color="#ff597e"/><stop offset="1" stop-color="#ff1da7"/></linearGradient>
    <radialGradient id="halo"><stop offset=".35" stop-color="#ff376f" stop-opacity=".78"/><stop offset="1" stop-color="#ff2869" stop-opacity="0"/></radialGradient>
    <linearGradient id="ground" x2="0" y2="1"><stop stop-color="#4d175e"/><stop offset=".25" stop-color="#1e103f"/><stop offset="1" stop-color="#09091b"/></linearGradient>
    <linearGradient id="road" x2="0" y2="1"><stop stop-color="#fb49ba"/><stop offset=".28" stop-color="#a754ff"/><stop offset="1" stop-color="#482779"/></linearGradient>
    <linearGradient id="haze" x2="0" y2="1"><stop stop-color="#e55bff" stop-opacity="0"/><stop offset="1" stop-color="#d040ff" stop-opacity=".29"/></linearGradient>
    <clipPath id="disc"><circle cx="${sun}" cy="375" r="157"/></clipPath>
  </defs><path fill="url(#sky)" d="M0 0H1800V540H0z"/>`;
  for (let i=0;i<200;i++) {
    const x = rand(1800), y = rand(460);
    svg += `<circle fill="#ecdfff" opacity=".${rand(6)+2}" cx="${x}" cy="${y}" r="${rand(3)*.36+.48}"/>`;
    if(i%21===0) svg += `<path stroke="#c7acff" stroke-width=".7" d="M${x-3} ${y}h6m-3 -3v6"/>`;
    if (i % 4 === 0 && y < 294) stars[i%3] += `M${x-1} ${y}h2`;
  }
  svg += `<circle fill="url(#halo)" cx="${sun}" cy="382" r="350"/>
  <path clip-path="url(#disc)" fill="url(#sun)" d="M750 218h350v117H750z M750 339h350v25H750z M750 370h350v21H750z M750 398h350v19H750z M750 425h350v16H750z M750 451h350v13H750z M750 475h350v10H750z M750 498h350v6H750z M750 517h350v4H750z"/>`;
  for (let layer=0;layer<3;layer++) {
    const shade = ['#502057','#24143f','#0c0a23'][layer];
    const windows = ['', '', '', ''];
    for (let x=0; x<1800;) {
      const w = 13 + rand(28) + layer*5;
      const scale = Math.min(1, Math.abs(x + w / 2 - sun) / 240);
      const h = Math.floor(14+rand(29)+scale*(rand(90)+[50,56,12][layer]));
      const top = horizon - h;
      const tower = rand(5) === 1 && scale > .62;
      const color = rand(4);
      svg += `<path fill="${shade}" d="M${x} ${top}h${w}v${h}H${x}zM${x+3} ${top}v-${rand(12)}h${w-11}V${top}z"/>`;
      if(tower){
        const a = x+Math.floor(w*.6), t = top-18-rand(48);
        svg += `<path stroke="${shade}" stroke-width="2" d="M${a} ${top}V${t}"/><circle fill="#ff6eb8" cx="${a}" cy="${t}" r="1.6"/>`;
        if (layer === 2 || (layer === 1 && t < 405)) beacons += `M${a} ${t}h.1`;
      }
      if (layer>0) {
        if (rand(4)===0) windows[color]+=`M${x+1} ${top}v${h}`;
        const dense=rand(3);
        for(let j=top+7;j<horizon-2;j+=7) {
          if(rand(15)===1) windows[color]+=`M${x+4} ${j}h${w-8}`;
          else if (layer===1 || dense) for(let a=x+5;a<x+w-5;a+=7) {
            if(rand(5)<dense) {
              const pane = `M${a} ${j}h3`;
              windows[color] += pane;
              if (layer === 2 && (a + j) % 5 === 0) windowsLit[color] += pane;
            }
          }
        }
      }
      x+=w+rand(6);
    }
    windows.forEach((path,i)=>{if(path) svg+=`<path stroke="${['#9570ff','#ff50c8','#30f5ff','#ffc27d'][i]}" opacity=".${layer===1?6:4}" stroke-width="1.35" d="${path}"/>`});
    if(layer!==2)svg+=`<path fill="url(#haze)" d="M0 385H1800V535H0z"/>`;
  }
  let lines='';
  for(let i=-32;i<=32;i++) lines+=`M${sun+i*42} 535L${sun+i*248} 762`;
  for(const d of [1,6,12,20,30,43,60,82,111,149,198]) lines+=`M0 ${horizon+d}H1800`;
  svg += `<path fill="url(#ground)" d="M0 535H1800V760H0z"/><path fill="none" stroke="url(#road)" stroke-width="1.3" opacity=".66" d="${lines}"/></svg>`;
  const lights = `<svg class="atmosphere" viewBox="0 0 1800 760" focusable="false">
    <defs>
      <radialGradient id="solar"><stop stop-color="#ffb171" stop-opacity=".52"/><stop offset="1" stop-color="#ff4293" stop-opacity="0"/></radialGradient>
      <linearGradient id="tail"><stop stop-color="#ab96ff" stop-opacity="0"/><stop offset="1" stop-color="#e2faff"/></linearGradient>
    </defs>
    <circle class="solar" cx="${sun}" cy="366" r="204" fill="url(#solar)" stroke="none"/>
    <g class="constellation">${stars.map(d=>`<path d="${d}"/>`).join('')}</g>
    <g class="meteor"><path d="M0 0h90" stroke="url(#tail)"/><circle cx="90" r="1.4" fill="white" stroke="none"/></g>
    <g class="lit">${windowsLit.map((d,i)=>`<path stroke="${['#ba9aff','#ff87dd','#69faff','#ffd094'][i]}" d="${d}"/>`).join('')}</g>
    <path class="beacons" d="${beacons}"/>
    <g class="traffic">${[1,-2,4,-5].map(i=>`<path pathLength="100" d="M${sun+i*42} 535L${sun+i*248} 762"/>`).join('')}</g>
  </svg>`;
  return {svg,lights};
}
