// SPDX-License-Identifier: MPL-2.0
// Build the GitHub title screen as a single deterministic SVG. No fonts to fetch.
const {writeFileSync}=require('node:fs');
const {join}=require('node:path');
let seed=0x551eb, random=()=>((seed=Math.imul(1664525,seed)+1013904223>>>0)/4294967296);
const round=Math.round, cyan='#61f6fe',peach='#ff9262',ice='#e6faff',pink='#f577c7';
let out=`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1240 420" width="1240" height="420" role="img" aria-labelledby="title desc">
<title id="title">UMBRA · 64 KiB edition</title>
<desc id="desc">Two pilots approach a luminous eclipse above a wireframe horizon. One file, open skies, 9,999 sectors.</desc>
<defs>
<linearGradient id="void" x2="1" y2=".35"><stop stop-color="#040616"/><stop offset=".52" stop-color="#090d28"/><stop offset="1" stop-color="#14112d"/></linearGradient>
<radialGradient id="blue"><stop stop-color="#2a5f95" stop-opacity=".7"/><stop offset="1" stop-color="#091242" stop-opacity="0"/></radialGradient>
<radialGradient id="burn"><stop stop-color="#ff9954"/><stop offset=".37" stop-color="#ffc769"/><stop offset=".41" stop-color="#ff802a" stop-opacity=".83"/><stop offset=".52" stop-color="#ff4c41" stop-opacity=".34"/><stop offset=".72" stop-color="#cf385d" stop-opacity=".13"/><stop offset="1" stop-color="#830b44" stop-opacity="0"/></radialGradient>
<linearGradient id="ink" x2="0" y2="1"><stop stop-color="#fffbfa"/><stop offset=".56" stop-color="#edfaff"/><stop offset="1" stop-color="#87dff6"/></linearGradient>
<linearGradient id="wire"><stop stop-color="#357296"/><stop offset=".5" stop-color="#46c6fe"/><stop offset="1" stop-color="#ec8cff"/></linearGradient>
<linearGradient id="ring"><stop stop-color="#fc515d" stop-opacity="0"/><stop offset=".3" stop-color="#ffa05a"/><stop offset=".5" stop-color="#fffad2"/><stop offset=".68" stop-color="#ff9a77"/><stop offset="1" stop-color="#ff407b" stop-opacity="0"/></linearGradient>
<radialGradient id="core" cx=".37" cy=".73" r=".76"><stop offset=".65" stop-color="#05071a"/><stop offset=".94" stop-color="#160f29"/><stop offset="1" stop-color="#a32d34"/></radialGradient>
</defs>
<path fill="url(#void)" d="M0 0h1240v420H0z"/>
<ellipse cx="563" cy="377" rx="647" ry="324" fill="url(#blue)"/>
`;
function path(d,fill='none',stroke='none',width=1,alpha=1){
 out+='<path d="'+d+'" fill="'+fill+'" stroke="'+stroke+'" stroke-width="'+width+'" opacity="'+alpha+'"/>\n'
}
function type(x,y,label,size,spacing,color=ice){
 out+='<text x="'+x+'" y="'+y+'" font-family="DejaVu Sans Mono,monospace" font-weight="bold" font-size="'+size+'" letter-spacing="'+spacing+'" fill="'+color+'">'+label+'</text>\n'
}
for(let i=0;i<3;i++){
 let dots='';
 for(let n=0;n<180-i*63;n++)dots+='M'+round(random()*1240)+' '+round(random()*410)+'h1';
 path(dots,'none',[ice,cyan,ice][i],i*.5+1,.25+i*.25);
}
for(const [x,y,k] of [[1183,219,5],[729,75,4],[544,105,3],[1069,53,3],[204,284,3],[701,284,5],[34,200,3],[873,303,4]]){
 path('M'+x+' '+(y-k)+'l1 '+(k-1)+' '+(k*1.5)+' 1 -'+(k*1.5)+' 1 -1 '+(k-1)+' -1 -'+(k-1)+' -'+(k*1.5)+' -1 '+(k*1.5)+' -1z',ice)
}
// A disk drawn twice to put the back half behind the horizon of the eclipse.
out+='<g transform="translate(951 176) rotate(-13)">\n<circle r="297" fill="url(#burn)"/>\n';
for(let i=0;i<16;i++){
 let r=round(148+random()*183), h=round(9+random()*19);
 path('M-'+r+' 0A'+r+' '+h+' 0 1 1 '+r+' 0','none','url(#ring)',i%3+1,.38);
}
out+='<circle r="119" fill="url(#core)" stroke="#ffeeaa" stroke-width="2.4"/><circle r="116" fill="none" stroke="#ff7f50" stroke-width="1.4"/>\n';
for(let i=0;i<24;i++){
 let r=round(149+random()*194), h=round(7+random()*17), y=round((random()-.5)*7);
 path('M-'+r+' '+y+'a'+r+' '+h+' 0 0 0 '+(2*r)+' 0','none','url(#ring)',i%3+1,.48);
}
path('M-310 0Q0 32 310 0Q0 44 -310 0','url(#ring)');
out+='</g>\n';
for(let i=0;i<3;i++)out+='<ellipse cx="951" cy="176" rx="'+(186+i*39)+'" ry="'+(165+i*30)+'" transform="rotate(-32 951 176)" fill="none" stroke="#ffc299" stroke-width="1" stroke-opacity=".26" stroke-dasharray="'+(i==1?'2 9':'135 91 19 4 1 12')+'"/>\n';
// Perspective landscape. Reuse the same heightfield at all depths.
function point(row,column){
 const z=(row/17)**2, x=620+(column-22)*(29+z*80);
 const ridge=Math.sin(x/83+z*2)*.52+Math.sin(x/53-z*5)*.36+Math.cos(x/33-z*9)*.12;
 const y=327+z*152+(ridge-.08)*(20+37*Math.exp(-(((x-860)/390)**2)))*(1-z);
 return [round(x),round(y)]
}
const terrain=Array.from({length:18},(_,r)=>Array.from({length:45},(_,c)=>point(r,c)));
path('M'+terrain[0].join(' ')+'V420H0Z','#07112a');
for(let r=0;r<17;r++){
 let d='M'+terrain[r].join(' ');
 for(let c=0;c<45;c++){
  let [x,y]=terrain[r][c];
  if(x>-55&&x<1295)d+='M'+x+' '+y+'L'+terrain[r+1][c];
 }
 path(d,'none','url(#wire)',r===0?1.7:1,(.28+.58*Math.exp(-r*.59)).toFixed(2))
}
for(const [x,y,tint] of [[754,263,cyan],[823,287,pink]]){
 out+='<g transform="translate('+x+' '+y+') rotate(-30)">\n';
 path('M-104 0L-6 -2V2Z',tint,'none',1,.65);
 path('M17 0L-10 -7 -5 0 -10 7Z',tint);
 path('M12 0H-8L-1 -2Z',ice);
 out+='</g>\n'
}
// Hand-drawn logotype. Wide stencil cuts keep the mark legible at mobile widths.
out+='<g transform="translate(79 122) skewX(-12)" fill-rule="evenodd">\n';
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
for(let i=0;i<3;i++)path('M'+(66+i*10)+' 60h7l-6 14h-7z',[cyan,pink,peach][i]);
type(109,73,'64 KiB  /  CO-OP FLIGHT',16,2.6,cyan);
type(62,264,'ONE FILE   /   OPEN SKIES   /   9 999 SECTORS',16,2.25,ice);
type(62,393,'MPL–2.0',13,2.9,cyan);
type(1037,393,'RELEASE  '+require('../release.json').version.split('.')[0].padStart(2,'0'),13,3,peach);
path('M181 388H1011','none','#5bccf4',1,.36);
for(let x of [27,1213])for(let y of [25,395])path('M'+x+' '+(y+(y<26?10:-10))+'V'+y+'h'+(x===27?10:-10),'none',ice,1.5,.7);
writeFileSync(join(__dirname,'intro.svg'),out+'</svg>\n');
