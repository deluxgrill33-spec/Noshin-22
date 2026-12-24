// Builds the issue of the day on the phone itself: reads public news feeds, sorts the
// headlines into pages and keeps the issue for the whole day. Nothing is uploaded.
const G=(q,d)=>`https://news.google.com/rss/search?q=${encodeURIComponent(q+` when:${d}d`)}&hl=ar&gl=EG&ceid=EG:ar`;
const FEEDS=[
 {id:'aj',n:'الجزيرة نت',u:'https://www.aljazeera.net/aljazeerarss/a7c186be-1baa-4bd4-9d80-a84db769f779/73d0e1b4-532f-45ef-b135-bfdff8b8cab9',days:3},
 {id:'f24',n:'فرانس 24',u:'https://www.france24.com/ar/rss',days:3},
 {id:'gt',n:'عرب جي تي',u:'https://arabgt.com/feed/',days:7,to:'car'},
 {id:'gc',u:G('سيارة (فيراري OR مرسيدس OR بورشه OR "بي إم دبليو" OR كهربائية)',3),days:4,to:'car',re:/سيار|فيراري|مرسيدس|بورش|دبليو|تويوتا|تسلا|لامبور/,no:/حادث|سرقة|مصرع|وفاة|إصابة|تفجير|مفخخة/},
 {id:'gw',u:G('"ساعة فاخرة" OR "ساعات فاخرة" OR رولكس OR "باتيك فيليب"',7),days:8,to:'watch',re:/ساعة|ساعات|رولكس|باتيك|كارتييه|أوميغا/,no:/خلال ساعات|قبل ساعات|بعد ساعات|منذ ساعات|مواعيد|ساعات العمل|القطار|24 ساعة|48 ساعة/},
 {id:'gr',u:G('ملياردير OR "أغنى رجل" OR "أثرياء العالم"',4),days:5,to:'rich',re:/ملياردير|أغنى|ثرو|أثرياء|مليار/},
 {id:'gd',u:G('ألمانيا',2),days:3,to:'germany',re:/ألمان|برلين|ميونخ|ميونيخ|هامبورغ|هانوفر/},
 {id:'ga',u:G('ألمانيا (حادث OR حريق OR إنقاذ OR الشرطة)',5),days:6,to:'accident',re:/حادث|حريق|إنقاذ|تصادم|اصطدام|إطفاء|الشرطة|سرقة/},
 {id:'gt2',u:G('"الذكاء الاصطناعي" OR روبوت OR "هاتف جديد"',2),days:3,to:'tech',re:/ذكاء|روبوت|هاتف|آيفون|سامسونغ|غوغل|جوجل|OpenAI|آبل|أبل|تطبيق/},
 {id:'gs',u:G('برشلونة OR "ريال مدريد" OR "بايرن ميونخ"',1),days:2,to:'sport',re:/برشلونة|ريال مدريد|بايرن|الدوري|مبارا|يامال/},
 {id:'gf',u:G('"عروض أزياء" OR "موضة" OR "إطلالة"',4),days:5,to:'fashion',re:/أزياء|موضة|إطلال|فستان|معطف|أناقة/}];
const CAT=[[/رياض/,'sport'],[/تكنولوج|علوم|تقن/,'tech'],[/صح/,'health'],[/اقتصاد|أعمال/,'money'],[/ثقاف|فن|سينما|كتب/,'culture'],[/منوع|أسلوب|سفر|مجتمع|بيئة/,'misc']];
const BAD=/اغتصاب|إباح|جنسي|انتحار|عارية|ذبح|نعي|بث مباشر|يلا شوت/;
const $$=i=>document.getElementById(i),esc=s=>String(s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));

/* ---------- network: the app fetches, because a page may not read other sites ---------- */
const calls=new Map();let cn=0;
self.__net=(id,t)=>{const f=calls.get(id);calls.delete(id);f&&f(t)};
const get=u=>new Promise(ok=>{const id=++cn;calls.set(id,ok);setTimeout(()=>self.__net(id,null),16000);
 if(self.App)App.get(id,u);else if(self.__mock)ok(self.__mock(u));else ok(null)});

/* ---------- reading ---------- */
const plain=h=>{const d=new DOMParser().parseFromString(h||'','text/html');return d.body.textContent.replace(/\[…\]|\[\.\.\.\]/g,'…').replace(/The post .*$/s,'').replace(/لسلامتكم \.\..*$/s,'').replace(/\s+/g,' ').trim()};
const cut=(s,n)=>{if(s.length<=n)return s;const e=s.slice(0,n),k=Math.max(e.lastIndexOf('. '),e.lastIndexOf('؟ '),e.lastIndexOf('! '));return k>n*.5?e.slice(0,k+1):e.slice(0,e.lastIndexOf(' ')).replace(/[،:؛.\s]+$/,'')+'…'};
function parse(xml,f,now){const x=new DOMParser().parseFromString(xml,'application/xml'),out=[];
 for(const e of x.getElementsByTagName('item')){const g=t=>[...e.children].find(c=>c.tagName===t)?.textContent?.trim()||'';
  let t=plain(g('title')),src=f.n;const ts=Date.parse(g('pubDate')),link=g('link');
  if(!f.n){src=plain(g('source'));if(/vietnam/i.test(src))continue;if(src&&t.endsWith(src))t=t.slice(0,-src.length).replace(/\s*-\s*$/,'')}
  t=t.replace(/\s*[|]\s*[^|]*$/,'').trim();
  if(!/^https:/.test(link)||!(now-ts<f.days*864e5)||t.length<18||t.length>110||!/[\u0600-\u06ff]/.test(t)||BAD.test(t))continue;
  if(f.re&&!f.re.test(t)||f.no&&f.no.test(t))continue;
  let d=f.n?plain(g('description')):'';if(d.length<50)d='';
  const c=[...e.children].filter(c=>c.tagName==='category').map(c=>c.textContent).join(' ');
  out.push({t,d:cut(d,330),l:link,s:src,ts,k:f.to||CAT.find(a=>a[0].test(c))?.[1]||(/\/video|liveblog|فيديو|%D9%81%D9%8A%D8%AF%D9%8A%D9%88/i.test(link)?'low':'world')})}
 return out}
const words=t=>new Set(t.replace(/[^\u0600-\u06ffA-Za-z0-9 ]/g,' ').split(/\s+/).filter(w=>w.length>3).map(w=>w.replace(/^(وال|بال|لل|ال)/,'')));
const same=(a,b)=>{let n=0;for(const w of a)if(b.has(w))n++;return n>=4||n/Math.min(a.size||1,b.size||1)>.5};
async function collect(now,tick){let done=0;const got=await Promise.all(FEEDS.map(async f=>{let r=[];try{const x=await get(f.u);if(x)r=parse(x,f,now)}catch(e){console.warn(f.id,e)}tick(++done,FEEDS.length);return r}));
 self.__counts=Object.fromEntries(FEEDS.map((f,i)=>[f.id,got[i].length]));
 console.info('feeds '+JSON.stringify(self.__counts));const all=[],seen=[],per={};
 for(const r of got){r.sort((a,b)=>b.ts-a.ts);for(const x of r){const w=words(x.t);if(seen.some(s=>same(w,s)))continue;if((per[x.k]=(per[x.k]||0)+1)>14)continue;seen.push(w);all.push(x)}}
 return all}

/* ---------- pages ---------- */
const MON=['كانون الثاني','شباط','آذار','نيسان','أيار','حزيران','تموز','آب','أيلول','تشرين الأول','تشرين الثاني','كانون الأول'],DAY=['الأحد','الاثنين','الثلاثاء','الأربعاء','الخميس','الجمعة','السبت'];
function build(items,day){ // day = whole days since 1970
 const P=[],pick=(a,o=0)=>a[(day+o)%a.length],pool=items.map(x=>({...x})),D=new Date(day*864e5),T=TEXTS;
 const take=(ks,n,need)=>{const o=[];for(const k of ks)for(const x of pool){if(o.length>=n)return o;if(x.u||x.k!==k||need&&!x.d)continue;x.u=1;o.push(x)}return o};
 const add=(h,c)=>P.push(`<section class="pg"><div class="in"><div class="c ${c}">${h}</div></div></section>`);
 const used=new Set,pic=(a,o=0)=>{const c=a.filter(x=>!used.has(x)),x=pick(c.length?c:a,o);used.add(x);return x};
 const len=t=>t.length>74?' xl':t.length>46?' l':'',im=(i,c='')=>`<img src="img/${i}.jpg" alt="" class="${c}">`;
 const A=(x,t)=>`<a href="${esc(x.l)}">${t??esc(x.t)}</a>`,go=x=>`<p class="sm">${A(x,'اقرأ الخبر كاملًا في '+esc(x.s))}</p>`;
 const photo=(i,t,p,foot='',x)=>add(`${im(i,'ph')}<div class="lead"><h2 class="${len(t)}">${x?A(x):esc(t)}</h2>${p?`<p data-cut>${esc(p)}</p>`:''}${foot}</div>`,'dk');
 const text=(b,s='نافذة',c='')=>add(`<div class="fill">${b}</div><footer><span>${s}</span><span>${P.length+1}</span></footer>`,'t '+c);
 const story=(x,k='')=>`<div><h2 class="${k}${len(x.t)?' l':''}">${A(x)}</h2><p data-cut>${esc(x.d)}</p><span class="by">${esc(x.s)}</span></div>`;
 const list=a=>`<ul class="hl fill">${a.map(x=>`<li>${A(x)}<small>${esc(x.s)}</small></li>`).join('')}</ul>`;
 const row=(i,h)=>`<div class="row">${im(i)}<div>${h}</div></div>`,HR='<hr>';
 const tip=(x,k='')=>`<h2 class="${k}">${esc(x.t)}</h2>`,G='عناوين من أخبار Google، اضغط العنوان لتقرأ الخبر';
 const word=o=>{const w=pick(T.de,o);return`<div><h2 class="k"><span dir="ltr">${w[0]}</span></h2><p>${w[1]}</p><blockquote><b dir="ltr">${w[2]}</b><br>${w[3]}</blockquote></div>`};
 const poem=o=>{const p=pick(T.poems,o),l=p.slice(1);let h='';for(let i=0;i<l.length;i+=2)h+=`<p>${l[i]}<br>${l[i+1]}</p>`;return`<div><div class="poem">${h}</div><p class="sub" style="text-align:center">${p[0]}</p></div>`};
 const joke=o=>`<div><h2 class="k">ابتسامة</h2><p>${pick(T.jokes,o)}</p></div>`;

 const lead=take(['world'],1,1)[0],car=take(['car'],1,1)[0]||take(['car'],1)[0],tech=take(['tech'],1,1)[0],w1=take(['watch'],1)[0];
 const heads=[lead,car,w1||tech].filter(Boolean);
 add(`${im(pic(['cover','bridge','mountain','kayak','lambo','yacht','city','watch','ship','steps','london']),'ph')}<div class="cov"><h1>نافذة</h1><p class="dt">${DAY[D.getUTCDay()]} ${D.getUTCDate()} ${MON[D.getUTCMonth()]} ${D.getUTCFullYear()}</p><ul>${heads.map(x=>`<li><b class="s">${esc(x.t)}</b>${esc(x.s)}</li>`).join('')||`<li><b class="s">${pick(T.juha).t}</b>من نوادر جحا</li>`}</ul></div>`,'');
 const NEWS=['city','london','bridge'],NAT=['mountain','kayak','ship','cover'];
 if(lead)photo(pic(NEWS),lead.t,lead.d,go(lead),lead);
 let a=take(['world'],3,1);if(a.length>1)text(`<h2>العالم في دقيقتين</h2><dl class="fill">${a.map(x=>`<div><dt>${A(x)}</dt><dd data-cut>${esc(cut(x.d,170))}</dd></div>`).join('')}</dl>`,[...new Set(a.map(x=>x.s))].join('، '),'dark');
 a=take(['world','money'],2,1);if(a.length>1)text(story(a[0])+HR+story(a[1],'k'));
 if(car)photo(pic(['lambo','aston']),car.t,car.d||pick(T.car),go(car),car);else photo(pic(['lambo','aston']),'هل تعلم؟',pick(T.car));
 a=take(['car'],2,1);if(a.length>1)text(story(a[0])+im(pic(['car1','koenig','aston2']),'wide')+story(a[1],'k'));else if((a=a.concat(take(['car'],4))).length>1)text('<h2>من عالم السيارات</h2>'+im(pic(['car1','koenig','aston2']),'wide')+list(a),G);else text(`<h2>من عالم السيارات</h2><p>${pick(T.car,2)}</p>`+im(pic(['car1','koenig','aston2']),'wide')+`<p>${pick(T.car,4)}</p>`);
 photo(pic(['watch','w2','w3','w4']),w1?w1.t:'هل تعلم؟',pick(T.watch),w1?go(w1):'',w1);
 a=take(['watch'],2).concat(take(['rich'],3));if(a.length>2)text('<h2>أثرياء وساعات</h2>'+list(a),G,'dark');else text(`<h2>أسرار الساعات</h2><p>${pick(T.watch,3)}</p>`+row('w9',`<p>${pick(T.watch,9)}</p>`)+`<p>${pick(T.watch,6)}</p>`,undefined,'dark');
 if(tech)photo(pic(['ai','cover','ship']),tech.t,tech.d,go(tech),tech);
 a=take(['tech'],4);if(a.length>1)text('<h2>الآلات تتعلّم بسرعة</h2>'+im(pic(['laptop','t1','a1']),'wide')+list(a),G);
 a=take(['germany'],5);if(a.length>1)text('<h2>ألمانيا اليوم</h2>'+list(a),G,'blue');
 a=take(['accident'],3);text((a.length?row('n1','<h2>صفارات في الشوارع</h2>')+list(a):row('p2','<h2>كلمتان لليوم</h2>')+word(5))+HR+word(0),a.length?G:undefined);
 const sp=take(['sport'],1,1)[0]||take(['sport'],1)[0];if(sp)photo(pic(['pitch','fans']),sp.t,sp.d,go(sp),sp);
 a=take(['sport'],5);if(a.length>1)text('<h2>من الملاعب</h2>'+list(a),G);
 const h1=pick(T.health),h2=pick(T.health,4),h3=take(['health'],1,1)[0];
 photo(pic(['steps','kayak','mountain'],1),h1.t,h1.p,`<p class="sm">المصدر: ${h1.s}</p>`);
 text(tip(h2)+row(h2.i,`<p>${h2.p}</p>`)+HR+(h3?story(h3,'k'):tip(pick(T.health,8),'k')+`<p>${pick(T.health,8).p}</p>`)+'<p class="sub">معلومات عامة لا تغني عن الطبيب.</p>',h2.s);
 const cu=take(['culture','misc'],1,1)[0];if(cu)photo(pic(NAT),cu.t,cu.d,go(cu),cu);
 a=take(['misc','culture','money','world'],2,1);if(a.length>1)text(story(a[0])+HR+story(a[1],'k'));
 const f1=pick(T.fashion),f2=pick(T.fashion,3);photo(pic(['w3','fashion']),f1.t,f1.p);
 a=take(['fashion'],3);text(tip(f2)+row(pic(['f1','w9']),`<p>${f2.p}</p>`)+HR+(a.length?list(a):`<div>${tip(pick(T.fashion,5),'k')}<p>${pick(T.fashion,5).p}</p></div>`),a.length?G:undefined);
 const j=pick(T.juha),j2=pick(T.juha,5);photo('juha',j.t,j.p);
 text(tip(j2)+row('j1',`<p>${j2.p}</p>`)+HR+poem(0));
 const q=pick(T.riddles);
 text(`<div><h2>أحجية اليوم</h2><p>${q[0]} فما هو؟</p><p><button type="button" data-show="s1">أظهر الجواب</button></p><p id="s1" hidden><b>${q[1]}</b>، وبالألمانية <b dir="ltr">${q[2]}</b></p></div>`+HR+joke(0)+HR+word(7));
 if(P.length%2===0)text(`<h2>قبل أن تغلق المجلة</h2>`+poem(7)+HR+joke(6));
 add(`<h2 style="font-size:13cqw;color:#fff">نافذة</h2><p>انتهى عدد اليوم. غدًا عدد جديد.</p><p><button type="button" id="again">حدّث الأخبار الآن</button></p><div style="margin-top:auto;font-size:3.3cqw;color:#cfe6ee"><p>مجلة خاصة للقراءة الشخصية. العناوين والملخصات من المواقع المذكورة تحت كل خبر، والصور تعبيرية ولا تُظهر الحدث نفسه.</p><p style="margin-top:2cqw"><b>الصور من Wikimedia Commons</b>، برخصة CC0 أو ملكية عامة:</p><p dir="ltr" style="text-align:right">NASA/ESA/CSA/STScI · NASA/Don Pettit · Unsplash (2015–2017) · OSX · Artem Pochepetsky · Alexander Mils · Jonna Fransa · JustAnotherCarDesigner · Christo · Alessio Lin · Alex Knight · APHGAWGPF · Oskar Schmerling · Alf van Beem · freestocks.org</p></div>`,'back');
 return P}
// Shortens long texts until every page fits.
function fit(){const c=[...document.querySelectorAll('.pg')];c.forEach(p=>{p.style.cssText='width:400px;height:600px;visibility:hidden';p.classList.add('on')});
 const bad=[];c.forEach((p,i)=>{const b=p.querySelector('.t');const over=()=>b?b.scrollHeight>b.clientHeight+1||[...b.querySelectorAll('.fill')].some(f=>f.scrollHeight>f.clientHeight+2):p.querySelector('.lead')?.offsetHeight>430;
  for(let g=0;g<60&&over();g++){const l=[...p.querySelectorAll('[data-cut]')].filter(e=>e.textContent.length>60).sort((a,b)=>b.textContent.length-a.textContent.length)[0];
   if(l)l.textContent=cut(l.textContent,l.textContent.length-14);else{const li=p.querySelectorAll('.hl li');if(li.length>2)li[li.length-1].remove();else break}}
  if(over())bad.push(i)});
 c.forEach(p=>{p.style.cssText='';p.classList.remove('on')});self.__bad=bad}

/* ---------- a picture of a page, for the turning sheet ---------- */
const asData=u=>asData[u]??=fetch(u).then(r=>r.blob()).then(b=>new Promise(k=>{const f=new FileReader;f.onload=()=>k(f.result);f.readAsDataURL(b)}));
let sheet=null;const styles=()=>sheet??=(async()=>{let s=await(await fetch('style.css')).text();s=s.slice(0,s.indexOf('#wait{'));let am='';
 const parts=await Promise.all(s.split('\n').map(async l=>{const m=l.match(/url\(([^)]+)\)/);if(!m)return l;const r=l.replace(m[1],await asData(m[1]));if(l.includes('Amiri')){am=r;return''}return r}));return{s:parts.join('\n'),am}})();
let busy=Promise.resolve();
async function render(i){const c=await styles(),p=document.querySelectorAll('.pg')[i],W=__mag.width(),H=Math.round(W*1.5),n=p.querySelector('.in').cloneNode(true);
 await Promise.all([...n.querySelectorAll('img')].map(async m=>m.setAttribute('src',await asData(m.getAttribute('src')))));
 const css=c.s+(n.querySelector('.poem')?c.am:''),x=new XMLSerializer().serializeToString(n),w=Math.min(1100,Math.max(720,Math.round(W*Math.min(devicePixelRatio||1,2.25))));
 const svg=`<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${w*1.5}" viewBox="0 0 ${W} ${H}"><foreignObject width="${W}" height="${H}"><div xmlns="http://www.w3.org/1999/xhtml" dir="rtl" lang="ar" class="raster" style="position:relative;width:${W}px;height:${H}px;background:#fff;color:#23282d;font:400 16px/1.6 Plex,Tahoma,sans-serif;overflow:hidden"><style>${css.replace(/&/g,'&amp;').replace(/</g,'&lt;')}</style>${x}</div></foreignObject></svg>`;
 const im=new Image;im.src='data:image/svg+xml;charset=utf-8,'+encodeURIComponent(svg);await im.decode();
 const k=document.createElement('canvas');k.width=w;k.height=w*1.5;const z=k.getContext('2d');z.fillStyle='#fff';z.fillRect(0,0,w,w*1.5);z.drawImage(im,0,0,w,w*1.5);return k}
const queue=[];let running=false;
const picture=(i,dist)=>new Promise((ok,no)=>{queue.push({i,dist,ok,no});pump()});
async function pump(){if(running)return;running=true;while(queue.length){queue.sort((a,b)=>a.dist()-b.dist());const q=queue.shift();try{q.ok(await render(q.i))}catch(e){console.warn('page picture',q.i,e);q.no(e)}await new Promise(r=>setTimeout(r,15))}running=false}

/* ---------- the day ---------- */
const today=()=>{const d=new Date(Date.now()-5*36e5);return Math.floor(Date.UTC(d.getFullYear(),d.getMonth(),d.getDate())/864e5)}; // a new issue from 5 in the morning
const KEY='nafidha.issue',read=()=>{try{return JSON.parse(localStorage.getItem(KEY))}catch{return null}};
const say=t=>{$$('msg').textContent=t;$$('msg').hidden=false;setTimeout(()=>$$('msg').hidden=true,6000)};
async function main(){let s=read();const d=today();
 const force=sessionStorage.getItem('force');sessionStorage.removeItem('force');
 if(!s||s.day!==d||force){const items=await collect(Date.now(),(a,b)=>$$('wtext').textContent=`نُحضّر عدد اليوم… ${a} من ${b}`);
  if(items.length>=8){s={day:d,items};try{localStorage.setItem(KEY,JSON.stringify(s))}catch{}}
  else if(s&&s.items.length)say(s.day===d?'تعذّر التحديث. هذا العدد السابق.':'لا يوجد اتصال. هذا آخر عدد محفوظ.');
  else{s={day:d,items};say('لا يوجد اتصال. الأخبار تظهر عند عودة الإنترنت.')}}
 document.getElementById('book').innerHTML=build(s.items,s.day).join('');await document.fonts.ready;fit();
 startViewer(picture);$$('again').onclick=()=>{sessionStorage.setItem('force','1');location.reload()};$$('wait').hidden=true;self.__ready=true;console.info('ready pages='+document.querySelectorAll('.pg').length+' tight='+self.__bad);
 document.addEventListener('visibilitychange',()=>{if(!document.hidden&&today()!==s.day&&today()!==d)location.reload()})}
self.appBack=()=>{if(self.__mag&&__mag.state().idx>0){__mag.home();return true}return false};
main();
