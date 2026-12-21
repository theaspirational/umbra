// SPDX-License-Identifier: MPL-2.0
// Project every gate in the packaged game onto its torus. No dependencies.
const {writeFileSync} = require('node:fs');
const {join} = require('node:path');
const run = require('../tests/compat.cjs')(join(__dirname, '..', 'universe.html'));
const gates = run(`Array.from({length:cols*rows}, (_,i) => {
  const n = i+1, p = waygate(n);
  return [(gx(n)+p.x/span)/cols, (gy(n)+p.y/span)/rows, zone(n)];
})`);

const {sin, cos, PI, round} = Math, tau = 2*PI;
const mint = '#78ffdf', ice = '#edffff', amber = '#ffcf78';
let out = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1280 440" width="1280" height="440" role="img" aria-labelledby="title desc">
<title id="title">UMBRA · 9,999 sectors in one HTML file</title>
<desc id="desc">The game's 101 by 99 map wraps in both directions. Each point on the tilted torus marks one gate. Two lights trace a path through the middle.</desc>
<defs>
<linearGradient id="ink" x2="0" y2="1"><stop stop-color="white"/><stop offset=".64" stop-color="#efffff"/><stop offset="1" stop-color="#bcf9ed"/></linearGradient>
<linearGradient id="thread" x2="1" y2=".25"><stop stop-color="#3f88ee" stop-opacity=".38"/><stop offset=".39" stop-color="#61caff"/><stop offset="1" stop-color="#abffec"/></linearGradient>
<radialGradient id="air"><stop stop-color="#042937"/><stop offset=".62" stop-color="#031321"/><stop offset="1" stop-color="#000207" stop-opacity="0"/></radialGradient>
<radialGradient id="halo"><stop stop-color="#bffff1"/><stop offset=".09" stop-color="#48ffdd" stop-opacity=".7"/><stop offset=".34" stop-color="#21eace" stop-opacity=".22"/><stop offset="1" stop-color="#00b8fa" stop-opacity="0"/></radialGradient>
<radialGradient id="fire"><stop stop-color="#ffefd4"/><stop offset=".1" stop-color="#ffb339" stop-opacity=".85"/><stop offset=".34" stop-color="#ff8a14" stop-opacity=".25"/><stop offset="1" stop-color="#ff9039" stop-opacity="0"/></radialGradient>
</defs>
<path fill="#000207" d="M0 0h1280v440H0z"/>
<ellipse cx="944" cy="220" rx="471" ry="315" fill="url(#air)"/>
`;
function path(d, stroke, width, opacity=1, fill='none') {
  out += `<path d="${d}" fill="${fill}" stroke="${stroke}" stroke-width="${width}" opacity="${opacity}"/>\n`;
}
function glow(x,y,r,id='halo',opacity=1) {
  out += `<circle cx="${x}" cy="${y}" r="${r}" fill="url(#${id})" opacity="${opacity}"/>\n`;
}
function label(x,y,text,size,spacing,colour) {
  out += `<text x="${x}" y="${y}" font-family="DejaVu Sans Mono,monospace" font-weight="bold" font-size="${size}" letter-spacing="${spacing}" fill="${colour}">${text}</text>\n`;
}

// The two angles are the horizontal and vertical addresses. Twist the
// minor circle three turns per lap, so both map seams still meet.
function project(u,v) {
  const a = tau*u, b = tau*v + 3*a, r = 201 + 57*cos(b);
  const x = r*cos(a), y = .55*r*sin(a) + 48*sin(b);
  return [.925*x+.38*y, -.38*x+.925*y, .84*r*sin(a)-31*sin(b)];
}
out += '<g transform="translate(960 220)" stroke-linecap="round">\n';
// One closed orbit winds around the ring 13 times. Reflecting the
// incoming handle (SVG S) saves a control point per cubic segment.
const orbit = t => project(t, t*3/13);
const point = t => orbit(t).slice(0,2).map(round);
const steps = 16;
function handle(t,sign) {
  const p = orbit(t), a = orbit(t-.001), b = orbit(t+.001);
  return [0,1].map(i=>round(p[i]+sign*(b[i]-a[i])/(.006*steps)));
}
let route = 'M'+point(0)+'C'+handle(0,1);
for (let j=1; j<=13*steps; j++) {
  const t = j/steps;
  route += (j===2?'S':' ') + handle(t,-1)+' '+point(t);
}
path(route,'url(#thread)',1.3,.78);
const bands = ['#307ca9','#459bd1','#54dbdf','#7bffdc','#c5fff6'];
const dots = bands.map(()=> []);
for (const [u,v,zone] of gates) {
  const [x,y,z] = project(u,v);
  const band = round(1.88+z/152+(zone-2)*.26);
  dots[band].push([round(x),round(y)]);
}
// A closed zero-length subpath with a round cap is a dot. Narrow strips
// keep successive relative moves small enough for single-digit deltas.
dots.forEach((points,i)=>{
  const strip = x => Math.floor(x/10);
  points.sort(([a,b],[c,d])=>strip(a)-strip(c) || d-b);
  let lastX=0, lastY=0, d='';
  for (const [x,y] of points) {
    d += 'm'+(x-lastX)+(y<lastY?'':' ')+(y-lastY)+'z';
    lastX=x; lastY=y;
  }
  path(d,bands[i],1+i*.32,.58+i*.1);
});
// Light a few addressable gates along the orbit.
for (const n of [1,1437,2027,3141,6323,7504,8244,9339]) {
  const [u,v] = gates[n-1];
  const [x,y] = project(u,v).map(round);
  glow(x,y,32,'halo',.9);
  path('M'+(x-5)+' '+y+'h10m-5 -5v10',ice,1.3);
}
out += '</g>\n';
// Hand-drawn logotype. Wide stencil cuts keep the mark legible at mobile widths.
out+='<g transform="translate(78 162) skewX(-12) scale(.925)" fill-rule="evenodd">\n';
const letters=[
'M0 0H25V63L33 71H75L83 63V0H108V74L89 93H19L0 74Z',
'M0 93V0H31L66 45L101 0H131V93H106V34L66 82L25 34V93Z',
'M0 0H91L107 16V36L96 46L109 58V77L93 93H0ZM25 20V37H77L82 32V25L77 20ZM25 56V73H79L84 68V61L79 56Z',
'M0 0H92L109 17V46L91 63H83L114 93H80L49 61H25V93H0ZM25 21V41H78L84 35V27L78 21Z',
'M0 93L53 0H82L135 93H106L68 23L42 71H79L91 93Z'];
[0,121,265,388,505].forEach((x,i)=>{
 out+='<path transform="translate('+x+' 0)" d="'+letters[i]+'" fill="url(#ink)"/>\n'
});
out+='</g>\n';
// A spirit and its familiar travel through the hole in the torus.
for (let i=0; i<6; i++) {
  path('M'+(363+i*36)+' 440 Q'+(688+i*66)+' '+(410-i*16)+' 995 199', 'url(#thread)', 1.4, .37);
}
path('M518 440 Q848 371 995 199 Q844 381 518 440','none',0,1,ice);
path('M689 411 Q865 334 981 237 Q863 335 689 411','none',0,1,amber);
glow(995,199,92);
glow(995,199,38);
glow(981,237,33,'fire');
path('M987 204 Q997 181 1004 191 Q1011 198 987 207Z', ice, 1, 1, ice);
path('M974 243 L978 233 L987 232 L985 240Z', amber, 1, 1, '#ffebbb');
label(70,116,'64 KiB  ·  CO-OP FLIGHT',18,3.5,mint);
path('M418 110H505',mint,1,.65);
label(68,306,'9,999 SECTORS  /  ONE HTML FILE',22,4.8,mint);
writeFileSync(join(__dirname,'intro.svg'), out+'</svg>\n');
