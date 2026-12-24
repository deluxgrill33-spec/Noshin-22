// The notebook: pages come from content.js. Tap a German sentence and the phone reads it aloud.
const $$=i=>document.getElementById(i),esc=s=>String(s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const nb=s=>s.replace(/(^|[ (])(-[a-zäöü]+)/g,'$1<span class="nb">$2</span>'),hi=s=>nb(esc(s)).replace(/\*(.+?)\*/g,'<i>$1</i>'),ar=s=>esc(s).replace(/\{(.+?)\}/g,(m,x)=>`<bdi dir="ltr"${x.length<22?' class="nb"':''}>${nb(x)}</bdi>`);
const say=l=>{const[d,a]=l.split('|');return`<button type="button" class="s"><b lang="de">${hi(d)}</b><span>${ar(a||'')}</span></button>`};
const block=b=>typeof b==='string'?`<p class="r">${ar(b)}</p>`:b.tip?`<p class="t">${ar(b.tip)}</p>`:b.v?`<div class="v">${b.v.map(say).join('')}</div>`
 :b.t?`<table>${b.t.map((r,i)=>`<tr>${r.split('|').map(c=>i||b.nohead?`<td>${hi(c)}</td>`:`<th>${hi(c)}</th>`).join('')}</tr>`).join('')}</table>`
 :b.sol?`<button type="button" class="go" data-show="${b.id}">أظهر الحل</button><div class="b" id="${b.id}" hidden>${b.sol.map(say).join('')}</div>`:b.e.map(say).join('');
function build(){const n=PAGES.length+3,P=[];let k=0;
 const page=(c,h,cls='')=>P.push(`<section class="pg"><div class="in" style="--c:${c}"><div class="c ${cls}">${h}</div></div></section>`);
 page('#b3261e',`<div class="lab"><h1 lang="de">B1</h1><p>دفتر الألماني</p><p>كل صفحة فكرة واحدة<br>اضغط أي جملة ألمانية لتسمعها</p></div><div class="st">${CH.map(c=>`<i style="background:${c[1]}"></i>`).join('')}</div>`,'cov');
 [[0,1],[2,3,4]].forEach(g=>page('#263248',`<h3>الفهرس</h3><div class="ix">${g.map(j=>`<h4 style="color:${CH[j][1]}">${CH[j][0]}</h4>`+PAGES.map((p,i)=>p[0]===j?`<button type="button" data-go="${i+3}"><span>${esc(p[3]||p[1])}</span><span>${i+4}</span></button>`:'').join('')).join('')}</div>`));
 PAGES.forEach((p,i)=>{const[c,de,a,,...b]=p;page(CH[c][1],`<i class="tab" style="top:${10+c*25}cqw"></i><h2 lang="de" class="${de.length>19?'l':''}">${esc(de)}</h2><h3>${ar(a)}</h3><div class="b">${b.map(block).join('')}</div><footer><span>${CH[c][0]}</span><span>${i+4}</span></footer>`)});
 page('#b3261e',`<div class="lab"><p lang="de" dir="ltr" style="font:800 9cqw/1.2 Fig">Gut gemacht!</p><p>خمس جمل كل يوم<br>أفضل من خمسين جملة مرة واحدة</p></div>`,'cov');
 return P}
// Shrinks the type of a full page a little until everything fits.
function fit(){const bad=[];let low=1;document.querySelectorAll('.pg').forEach((p,i)=>{p.style.cssText='width:400px;height:600px;visibility:hidden';p.classList.add('on');
 const c=p.querySelector('.c'),hid=[...p.querySelectorAll('[hidden]')];hid.forEach(x=>x.hidden=false);let z=1.22;c.style.setProperty('--z',z);
 while((c.scrollHeight>c.clientHeight+1||c.scrollWidth>c.clientWidth+1)&&z>.8){z-=.02;c.style.setProperty('--z',z)}
 if(c.scrollHeight>c.clientHeight+1)bad.push(i+1);low=Math.min(low,z);hid.forEach(x=>x.hidden=true);p.style.cssText='';p.classList.remove('on')});self.__bad=bad;console.info('tight '+bad+' smallest '+low.toFixed(2))}
/* ---------- a picture of a page, for the turning sheet ---------- */
const asData=u=>u.startsWith('data:')?u:asData[u]??=fetch(u).then(r=>r.blob()).then(b=>new Promise(k=>{const f=new FileReader;f.onload=()=>k(f.result);f.readAsDataURL(b)}));
let sheet=null;const styles=()=>sheet??=(async()=>{let s=await(await fetch('style.css')).text();s=s.slice(0,s.indexOf('#wait{'));
 const parts=await Promise.all(s.split('\n').map(async l=>{const m=l.match(/url\(([^)]+)\)/);if(!m)return l;return l.replace(m[1],await asData(m[1]))}));return parts.join('\n')})();
let busy=Promise.resolve();
async function render(i){const c=await styles(),p=document.querySelectorAll('.pg')[i],W=__mag.width(),H=Math.round(W*1.5),n=p.querySelector('.in').cloneNode(true);
 await Promise.all([...n.querySelectorAll('img')].map(async m=>m.setAttribute('src',await asData(m.getAttribute('src')))));
 const css=c,x=new XMLSerializer().serializeToString(n),w=Math.min(1100,Math.max(720,Math.round(W*Math.min(devicePixelRatio||1,2.25))));
 const svg=`<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${w*1.5}" viewBox="0 0 ${W} ${H}"><foreignObject width="${W}" height="${H}"><div xmlns="http://www.w3.org/1999/xhtml" dir="rtl" lang="ar" class="raster" style="position:relative;width:${W}px;height:${H}px;background:#fff;color:#23282d;font:400 16px/1.6 Naskh,serif;overflow:hidden"><style>${css.replace(/&/g,'&amp;').replace(/</g,'&lt;')}</style>${x}</div></foreignObject></svg>`;
 const im=new Image;im.src='data:image/svg+xml;charset=utf-8,'+encodeURIComponent(svg);await im.decode();
 const k=document.createElement('canvas');k.width=w;k.height=w*1.5;const z=k.getContext('2d');z.fillStyle='#fff';z.fillRect(0,0,w,w*1.5);z.drawImage(im,0,0,w,w*1.5);return k}
const queue=[];let running=false;
const picture=(i,dist)=>new Promise((ok,no)=>{queue.push({i,dist,ok,no});pump()});
async function pump(){if(running)return;running=true;while(queue.length){queue.sort((a,b)=>a.dist()-b.dist());const q=queue.shift();try{q.ok(await render(q.i))}catch(e){console.warn('page picture',q.i,e);q.no(e)}await new Promise(r=>setTimeout(r,15))}running=false}

const msg=t=>{$$('msg').textContent=t;$$('msg').hidden=false;clearTimeout(msg.t);msg.t=setTimeout(()=>$$('msg').hidden=true,5000)};
const KEY='daftar.page';
async function main(){$$('book').innerHTML=build().join('');await document.fonts.ready;await Promise.all(['500 16px Fig','700 16px Fig','800 16px Fig','400 16px Naskh','700 16px Naskh','700 16px Markazi'].map(f=>document.fonts.load(f,'aب')));fit();
 let at=0;try{at=+localStorage.getItem(KEY)||0}catch{}
 startViewer(picture);if(at)__mag.jump(at);self.onPage=i=>{try{localStorage.setItem(KEY,i)}catch{}};
 $$('book').addEventListener('click',e=>{const g=e.target.closest('[data-go]');if(g)return __mag.jump(+g.dataset.go);
  const s=e.target.closest('.s');if(!s)return;const t=s.querySelector('b').textContent.replace(/\s*\/\s*/g,', ').replace(/[→=]/g,', ').replace(/_+/g,'…');
  const ok=self.App?App.say(t):self.speechSynthesis&&(()=>{const u=new SpeechSynthesisUtterance(t);u.lang='de-DE';u.rate=.85;speechSynthesis.cancel();speechSynthesis.speak(u);return true})();
  if(!ok)return msg('الصوت الألماني غير موجود على الجهاز. نزّله من الإعدادات: تحويل النص إلى كلام.');
  document.querySelectorAll('.s.on').forEach(x=>x.classList.remove('on'));s.classList.add('on');setTimeout(()=>s.classList.remove('on'),1800)});
 $$('wait').hidden=true;self.__ready=true;console.info('ready pages='+document.querySelectorAll('.pg').length)}
self.appBack=()=>{if(self.__mag&&__mag.state().idx>1){__mag.jump(1);return true}return false};
main();
