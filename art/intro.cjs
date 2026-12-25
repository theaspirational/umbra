// SPDX-License-Identifier: MPL-2.0
// Plot everything there is to gather in the game. Needs python3 cljs.py tests, or check.py, first.
const {writeFileSync} = require('node:fs');
const {join} = require('node:path');
const run = require('../tests/compat.cjs')(join(__dirname, '../.dev/tests.html'));
// Metres from its sun. belt(n) is the same generator that fills a square in flight.
const {found, squares, edge, sun, heat, others} = JSON.parse(run(`(() => {
  home.n = 0;
  const all = Array.from({length:cols*rows*suns.length}, (_,i) => i+1).filter(inside);
  return JSON.stringify({squares:all.length, edge:rim*span, sun:sunR, heat:limits,
    others:suns.slice(1).map(s => ({name:s.name, tint:s.tint, edge:s.reach*span, r:s.r})),
    found:all.flatMap(n => { const s = suns[floor((n-1)/perSun)];
      return belt(n).filter(q => q.reset !== 1/0)
        .map(q => [(gx(n)-s.x)*span+q.x, (gy(n)-s.y)*span+q.y, ringOf(deepAt((gx(n)-gx(stage))*span+q.x, (gy(n)-gy(stage))*span+q.y)), s.k]); })});
})()`));

const {sin, cos, PI, round, hypot} = Math;
const mint = '#78ffdf', ice = '#edffff', amber = '#ffcf78';
const count = found.length.toLocaleString('en');
let out = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1280 440" width="1280" height="440" role="img" aria-labelledby="title desc">
<title id="title">UMBRA · Four suns, ${squares} squares, one HTML file</title>
<desc id="desc">The game's solar system seen at a tilt. Each dot is an asteroid or a creature a player can gather light from. They crowd toward its sun. Three more suns shine far behind it, each a different one. A spirit carries a tail of light from there to a small planet on the rim.</desc>
<defs>
<linearGradient id="ink" x2="0" y2="1"><stop stop-color="white"/><stop offset=".64" stop-color="#efffff"/><stop offset="1" stop-color="#bcf9ed"/></linearGradient>
<radialGradient id="air"><stop stop-color="#3a1408"/><stop offset=".3" stop-color="#1c0a12"/><stop offset=".7" stop-color="#040b16"/><stop offset="1" stop-color="#000207" stop-opacity="0"/></radialGradient>
<radialGradient id="halo"><stop stop-color="#bffff1"/><stop offset=".09" stop-color="#48ffdd" stop-opacity=".7"/><stop offset=".34" stop-color="#21eace" stop-opacity=".22"/><stop offset="1" stop-color="#00b8fa" stop-opacity="0"/></radialGradient>
<radialGradient id="fire"><stop stop-color="#fff6dc"/><stop offset=".13" stop-color="#ffd58a"/><stop offset=".17" stop-color="#ff9a3d" stop-opacity=".75"/><stop offset=".42" stop-color="#ff7a2e" stop-opacity=".2"/><stop offset="1" stop-color="#ff6a26" stop-opacity="0"/></radialGradient>
</defs>
<path fill="#000207" d="M0 0h1280v440H0z"/>
`;
function path(d, stroke, width, opacity=1, fill='none', more='') {
  out += `<path d="${d}" fill="${fill}" stroke="${stroke}" stroke-width="${width}" opacity="${opacity}"${more}/>\n`;
}
function glow(x,y,r,id='halo',opacity=1) {
  out += `<circle cx="${x}" cy="${y}" r="${r}" fill="url(#${id})" opacity="${opacity}"/>\n`;
}
function label(x,y,text,size,spacing,colour) {
  out += `<text x="${x}" y="${y}" font-family="DejaVu Sans Mono,monospace" font-weight="bold" font-size="${size}" letter-spacing="${spacing}" fill="${colour}">${text}</text>\n`;
}

// Look down at the disc from a low angle, with a slight roll.
const scale = 322/edge, tilt = .56, roll = -.2;
function project(x,y) {
  const u = x*scale, v = y*scale*tilt;
  return [u*cos(roll)-v*sin(roll), u*sin(roll)+v*cos(roll)];
}
out += '<ellipse cx="946" cy="220" rx="430" ry="290" fill="url(#air)"/>\n<g transform="translate(946 220)" stroke-linecap="round">\n';
const ring = (share,colour,width,opacity,dash) => {
  out += `<ellipse rx="${round(edge*share*scale)}" ry="${round(edge*share*scale*tilt)}" transform="rotate(${round(roll*180/PI)})" fill="none" stroke="${colour}" stroke-width="${width}" opacity="${opacity}"${dash?' stroke-dasharray="2 7"':''}/>\n`;
};
ring(1,'#b8c9e0',1.2,.5,true); ring(.66,'#ff9aa4',1.2,.5,true);
// A closed zero-length subpath with a round cap is a dot. Narrow strips
// keep successive relative moves small enough for single-digit deltas.
['#6f93c4','#7ff0d8','#ffc07a'].forEach((colour,i) => {
  const strip = x => Math.floor(x/6);
  const points = found.filter(q => q[2] === i && !q[3]).map(([x,y]) => project(x,y).map(round));
  points.sort(([a,b],[c,d]) => strip(a)-strip(c) || d-b || a-c);
  let lastX=0, lastY=0, d='';
  for (const [x,y] of points) {
    if (d && x===lastX && y===lastY) continue;
    d += 'm'+(x-lastX)+(y<lastY?'':' ')+(y-lastY)+'z';
    lastX=x; lastY=y;
  }
  path(d,colour,[1.5,1.35,1.4][i],[.8,.62,.8][i]);
});
// The other suns, far away. Every ninth thing to gather is enough at this size.
[[-300,150],[262,-168],[292,150]].forEach(([x,y],i) => {
  const {tint, edge:reach} = others[i], near = [30,24,27][i]/reach;
  out += `<g transform="translate(${x} ${y})">`;
  glow(0,0,34,'halo',.12);
  path(found.filter(q => q[3] === i+1).filter((_,j) => j%9 === 0).map(([u,v]) => {
    const a = u*near, b = v*near*tilt;
    return `M${(a*cos(roll)-b*sin(roll)).toFixed(1)} ${(a*sin(roll)+b*cos(roll)).toFixed(1)}z`;
  }).join(''),tint,1.1,.75);
  out += i === 2 ? `<circle r="5" fill="#000207" stroke="${tint}" stroke-width="1.6"/>` : `<circle r="${[6,3.4][i]}" fill="${tint}"/>`;
  out += '</g>\n';
});
// How close the bare spirit and the best armour may go.
ring(heat[0],'#ff7a3c',1.3,.55); ring(heat.at(-1),'#ff7a3c',1.3,.9);
glow(0,0,round(sun*scale*7),'fire');
// The road home: bright and full near the sun, a planet waiting on the rim.
const at = t => {
  const a = 2.36+.5*sin(t*PI*.5), r = edge*(.13+.76*t);
  return project(r*cos(a), r*sin(a));
};
const [hx,hy] = at(1).map(round);
glow(hx,hy,40,'halo',.8);
out += `<circle cx="${hx}" cy="${hy}" r="9" fill="#04121c" stroke="#72f3ff" stroke-width="1.6"/>\n`;
path(`M${hx-3} ${hy-9}v-7M${hx+3} ${hy-8}l3 -7M${hx-8} ${hy-6}l-6 -6`,mint,1.4);
const tail = 26;
for (let i=0; i<tail; i++) {
  const t = .1+.52*i/tail, [x,y] = at(t), s = 1.3+2.1*i/tail, w = 4*sin(i*2.4);
  const gold = i%3===0;
  path(`M${round(x+w)} ${round(y-s*1.4)}l${s.toFixed(1)} ${(s*1.4).toFixed(1)}l-${s.toFixed(1)} ${(s*1.4).toFixed(1)}l-${s.toFixed(1)} -${(s*1.4).toFixed(1)}z`,'none',0,(.45+.55*i/tail).toFixed(2),gold?'#ffe2a0':'#9dffe2');
}
const [px,py] = at(.66).map(round), [qx,qy] = at(.7);
const turn = Math.atan2(qy-py,qx-px)*180/PI;
glow(px,py,44); glow(px+15,py-13,18,'fire');
out += `<g transform="translate(${px} ${py}) rotate(${round(turn)})"><path d="M9 0Q-2 -13 -19 -11Q-10 -5 -21 0Q-10 5 -19 11Q-2 13 9 0Z" fill="#72f3ff" opacity=".85"/><circle cx="2" r="4.2" fill="${ice}"/></g>\n`;
path(`M${px+10} ${py-17}l5 4l6 -5l-3 8h-6z`,amber,1,1,'#ffebbb');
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
label(70,116,'FOUR SUNS  ·  ONE HTML FILE',18,3.5,mint);
path('M442 110H505',mint,1,.65);
label(68,306,'GATHER LIGHT  /  CARRY IT HOME',22,4.8,mint);
writeFileSync(join(__dirname,'intro.svg'), out+'</svg>\n');
console.log(count,'things to gather in',squares,'squares');
