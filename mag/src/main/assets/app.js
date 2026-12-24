// Weekly magazine, put together on the phone itself from public sources. Every Thursday the
// long articles change; headlines and earthquakes are read again whenever the app is opened.
// Nothing is uploaded and no paid service is used.
const $$=i=>document.getElementById(i),esc=s=>String(s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const G=(q,d)=>`https://news.google.com/rss/search?q=${encodeURIComponent(q+` when:${d}d`)}&hl=ar&gl=EG&ceid=EG:ar`;
// n = name of the site (its feed carries summaries); without n the titles name their own source.
const FEEDS=[
 {id:'aj',n:'الجزيرة نت',u:'https://www.aljazeera.net/aljazeerarss/a7c186be-1baa-4bd4-9d80-a84db769f779/73d0e1b4-532f-45ef-b135-bfdff8b8cab9',days:7},
 {id:'ait',n:'البوابة التقنية',u:'https://aitnews.com/feed/',days:7,to:'tech'},
 {id:'gn',u:G('زلزال OR بركان OR إعصار OR فيضانات OR تسونامي',5),days:6,to:'nature',re:/زلزال|زلازل|هزة|بركان|براكين|إعصار|فيضان|سيول|تسونامي|انهيار|عاصفة/,no:/سياسي|انتخاب|ترامب|ترمب|سعر|أسعار|سوق|بورصة|مباراة|الدوري|مجازي/},
 {id:'gw',u:G('"ساعة فاخرة" OR "ساعات فاخرة" OR رولكس OR "باتيك فيليب"',14),days:15,to:'watch',re:/ساعة|ساعات|رولكس|باتيك|كارتييه|أوميغا/,no:/خلال ساعات|قبل ساعات|بعد ساعات|منذ ساعات|مواعيد|ساعات العمل|القطار|24 ساعة|48 ساعة|سرق|شرطة|مسروق/},
 {id:'gt',u:G('"الذكاء الاصطناعي" OR روبوت OR تلسكوب OR "ابتكار"',5),days:6,to:'tech',re:/ذكاء|روبوت|تلسكوب|علماء|ابتكار|رقاقة|شريحة|غوغل|جوجل|OpenAI|آبل/,no:/وزير|جامعة|محافظ|مؤتمر|ورشة|سهم|أسهم/},
 {id:'gh',u:G('"اكتشاف أثري" OR "علماء الآثار" OR "مخطوطة نادرة"',14),days:15,to:'history',re:/أثر|آثار|مخطوط|مومياء|حفريات|قبر|معبد|نقش|تاريخ|حضارة/,no:/آثار جانبية|يترك آثار|سياسي/},
 {id:'gc',u:G('"تغير المناخ" OR "ظاهرة النينيو" OR "ذوبان الجليد" OR "الاحتباس الحراري"',10),days:11,to:'climate',re:/مناخ|نينيو|جليد|احتباس|حرارة|مناخي/,no:/وزير|مؤتمر|يستقبل|اتفاقية تعاون|ورشة/},
 {id:'gg',u:G('كوكب OR "أعماق المحيط" OR صحراء OR "بحيرة" اكتشاف علماء',10),days:11,to:'geo',re:/كوكب|محيط|صحراء|بحيرة|جزيرة|جبل|كهف|غابة|نهر|أرض/,no:/وزير|غزة|أراضي|أرض الملعب|مباراة/},
 {id:'gs',u:G('"دراسة جديدة" OR "اكتشف العلماء" OR "علماء الفلك" OR ناسا',7),days:8,to:'science',re:/علماء|دراسة|باحثون|ناسا|فضاء|كون|نجم|كوكب|مجرة/,no:/وزير|جامعة|سرطان|الوزن|سعر|غزة|أمراض|مرضى/},
 {id:'gf',u:G('"عروض أزياء" OR "أسبوع الموضة" OR "صيحات الموضة"',10),days:11,to:'fashion',re:/أزياء|موضة|معطف|أناقة|صيحات|تصاميم/,no:/جريئة|مثيرة|عارية|الحمل|فنانات|النجمات/}];
const CAT=[[/تكنولوج|تقن|ذكاء|هندسة/,'tech'],[/جيولوج|زلاز|براكين|كوارث/,'nature'],[/مناخ|بيئة/,'climate'],[/فلك|فضاء|علوم|فيزياء|كيمياء|أحياء/,'science'],[/تاريخ|آثار/,'history'],[/جغرافيا|سفر/,'geo'],[/أزياء|موضة|أسلوب/,'fashion'],[/ثقاف/,'history']];
const BAD=/اغتصاب|إباح|جنس|انتحار|عارية|ذبح|نعي|بث مباشر|يلا شوت|مقتل|قتيل|قصف|غارة|حرب|إسرائيل|حزب|رئيس الوزراء|باتريوت|صواريخ|عسكري|الجيش|مسيّر|مسيرات|سلاح/;
// Long reads: title in the Arabic Wikipedia | picture of ours when the article has no usable one
const DEEP={
nature:['60 24 16','كراكاتوا|krakatoa','تسونامي|wave','بركان|lava','جبل تامبورا|tambora','إعصار مداري|storm','تكتونيات الصفائح|quake','حديقة يلوستون الوطنية|prism','بومبي|lava2','زلزال|quake','حلقة النار|krakatoa','فيزوف|lava2','إعصار قمعي|storm','زلزال فالديفيا 1960|quake','جبل سانت هيلين|tambora','إيافيالايوكل|lava2'],
watch:['16 38 48','رولكس|watch','بديع الزمان الجزري|elephant','بيغ بن|london','ساعة ذرية|gps','آلية أنتيكيثيرا|elephant','ساعة يد|w3','ساعة مائية|elephant','جون هاريسون|cables','ساعة شمسية|dunes','ساعة كوارتز|w2','بندول|w9'],
tech:['22 28 58','مرصد جيمس ويب الفضائي|cover','نظام التموضع العالمي|gps','ترانزستور|chip','إنجما|enigma','تعلم عميق|ai','كابل اتصالات بحري|cables','حوسبة كمومية|chip','محطة الفضاء الدولية|ship','ألياف بصرية|cables','بطارية ليثيوم أيون|laptop','رمز الاستجابة السريعة|t1','فوياجر 1|cover','ليزر|a1','شبكة عصبونية اصطناعية|ai','طباعة ثلاثية الأبعاد|a1'],
history:['58 34 18','تدمر|palmyra','مكتبة الإسكندرية|library','أوغاريت|palmyra','بيت الحكمة|algebra','طريق الحرير|velvet','يوهان غوتنبرغ|print','إبلا|palmyra','البتراء|palmyra','أبولو 11|moon','حجر رشيد|print','قرطاج|gib','سومر|palmyra','ابن بطوطة|dunes','محمد بن موسى الخوارزمي|algebra','فينيقيا|gib','زنوبيا|palmyra','بابل|palmyra'],
geo:['12 50 58','البحر الميت|salt','خندق ماريانا|deep','نهر النيل|nile','القارة القطبية الجنوبية|ice','جبل إفرست|mountain','بحيرة بايكال|kayak','مضيق جبل طارق|gib','الربع الخالي|dunes','الصحراء الكبرى|dunes','نهر الفرات|gib','آيسلندا|ice','جبال الألب|mountain','نهر الراين|kayak','بحيرة فيكتوريا|kayak','الأخدود العظيم|dunes'],
climate:['14 52 40','إل نينيو|storm','تيار الخليج|wave','طبقة الأوزون|earth','عصر جليدي|ice','احترار عالمي|earth','سحابة|clouds','برق|clouds','شفق قطبي|cover','رياح موسمية|storm','تصحر|dunes','دورة الماء|clouds','تأثير البيت الزجاجي|earth','طاقة الرياح|wind','نهر جليدي|ice','دورة الكربون|earth','مناخ|earth'],
science:['30 26 56','ثقب أسود|cover','حمض نووي ريبوزي منقوص الأكسجين|a1','القمر|moon','نظرية النسبية|cover','نحل العسل|clouds','مقراب هابل الفضائي|ship','حوت أزرق|deep','مادة مظلمة|cover','ديناصور|dunes','دماغ بشري|ai','المريخ|moon','سرعة الضوء|cover','ذاكرة|ai','أخطبوط|deep','ميكانيكا الكم|chip','مغناطيسية|earth'],
fashion:['70 24 44','كوكو شانيل|fashion','حرير|velvet','جينز|jeans','كريستيان ديور|fashion','قفطان|velvet','كيمونو|velvet','لويس فويتون|w3','كوفية|velvet','صوف|f1','ربطة عنق|w3','كعب عال|velvet']};
const LIB={nature:['lava','quake','krakatoa','storm','lava2','wave','tambora','prism'],watch:['w4','w3','w2','watch','elephant'],tech:['chip','ai','gps','enigma','laptop','ship','a1','t1','cables'],history:['library','algebra','palmyra','print','elephant'],geo:['mountain','kayak','gib','nile','dunes','earth'],climate:['clouds','ice','storm','earth','wind'],fashion:['fashion','jeans','velvet','w3','f1'],science:['cover','moon','earth','ship']};
const NAME={nature:'الأرض هذا الأسبوع',watch:'من عالم الساعات',tech:'ما وصل إليه العلم',history:'ما خرج من تحت التراب',geo:'كوكب لم نعرفه كله',climate:'أحوال السماء',science:'أسئلة العلم الكبيرة',fashion:'على منصات الأزياء'};

/* ---------- network: the app fetches, because a page may not read other sites ---------- */
const calls=new Map();let cn=0;
self.__net=(id,t)=>{const f=calls.get(id);calls.delete(id);f&&f(t)};
const ask=(m,u)=>new Promise(ok=>{const id=++cn;calls.set(id,ok);setTimeout(()=>self.__net(id,null),20000);
 if(self.App)App[m](id,u);else if(self.__mock)Promise.resolve(self.__mock(u,m)).then(ok);else ok(null)});
const get=u=>ask('get',u),json=async u=>{try{return JSON.parse(await get(u))}catch{return null}};

/* ---------- headlines ---------- */
const dom=h=>new DOMParser().parseFromString(h||'','text/html').body;
const tidy=s=>s.replace(/\[…\]|\[\.\.\.\]/g,'…').replace(/\s*(The post|ظهرت المقالة|هذا المحتوى من|نُشر المقال|نشر المقال).*$/s,'').replace(/\s+/g,' ').trim(),plain=h=>tidy(dom(h).textContent);
const ends=/[.؟!…]["»”)]?$/;
const cut=(s,n)=>{if(s.length<=n)return s;const e=s.slice(0,n),k=Math.max(e.lastIndexOf('. '),e.lastIndexOf('؟ '),e.lastIndexOf('! '));return k>n*.45?e.slice(0,k+1):e.slice(0,e.lastIndexOf(' ')).replace(/[،:؛.\s]+$/,'')+'…'};
function parse(xml,f,now){const x=new DOMParser().parseFromString(xml,'application/xml'),out=[];
 for(const e of x.getElementsByTagName('item')){const g=t=>[...e.children].find(c=>c.tagName===t)?.textContent?.trim()||'';
  let t=plain(g('title')),src=f.n;const ts=Date.parse(g('pubDate')),link=g('link');
  if(!f.n){src=plain(g('source'));if(/vietnam/i.test(src))continue;if(src&&t.endsWith(src))t=t.slice(0,-src.length).replace(/\s*-\s*$/,'')}
  t=t.replace(/\s*[|]\s*[^|]*$/,'').trim();
  if(!/^https:/.test(link)||/\/video|liveblog/.test(link)||!(now-ts<f.days*864e5)||t.length<18||t.length>110||!/[\u0600-\u06ff]/.test(t)||BAD.test(t))continue;
  if(f.re&&!f.re.test(t)||f.no&&f.no.test(t))continue;
  const c=[...e.children].filter(c=>c.tagName==='category').map(c=>c.textContent).join(' ');
  const k=f.to||CAT.find(a=>a[0].test(c))?.[1]||'';if(!k)continue;
  let d='';if(f.n){const b=dom(g('content:encoded'));d=[...b.querySelectorAll('p')].map(p=>tidy(p.textContent)).filter(s=>s.length>60&&!/اقرأ أيض|ترجمة:|تدقيق:|المصدر/.test(s)).join('\n').slice(0,2400);if(d.length<200)d=plain(g('description'));if(d.length<60)d=''}
  out.push({t,d,l:link,s:src,ts,k})}
 return out}
const words=t=>new Set(t.replace(/[^\u0600-\u06ffA-Za-z0-9 ]/g,' ').split(/\s+/).filter(w=>w.length>3).map(w=>w.replace(/^(وال|بال|لل|ال)/,'')));
const same=(a,b)=>{let n=0;for(const w of a)if(b.has(w))n++;return n>=4||n/Math.min(a.size||1,b.size||1)>.5};
async function news(now,tick){const got=await Promise.all(FEEDS.map(async f=>{let r=[];try{const x=await get(f.u);if(x)r=parse(x,f,now)}catch(e){console.warn(f.id,e)}tick();return r}));
 console.info('feeds '+JSON.stringify(Object.fromEntries(FEEDS.map((f,i)=>[f.id,got[i].length+'/'+got[i].filter(x=>x.d.length>500).length]))));
 const all=[],seen=[],per={};
 for(const r of got){r.sort((a,b)=>b.ts-a.ts);for(const x of r){const w=words(x.t);if(seen.some(s=>same(w,s))||(per[x.k]=(per[x.k]||0)+1)>9)continue;seen.push(w);all.push(x)}}
 return all}

/* ---------- earthquakes of the last seven days (US Geological Survey) ---------- */
const LAND={Japan:'اليابان',Indonesia:'إندونيسيا',Chile:'تشيلي',Peru:'بيرو',Mexico:'المكسيك',Turkey:'تركيا','Türkiye':'تركيا',Greece:'اليونان',Iran:'إيران',Iraq:'العراق',Syria:'سوريا',Lebanon:'لبنان',Afghanistan:'أفغانستان',Pakistan:'باكستان',India:'الهند',Nepal:'نيبال',China:'الصين',Taiwan:'تايوان',Philippines:'الفلبين','Papua New Guinea':'بابوا غينيا الجديدة',Fiji:'فيجي',Tonga:'تونغا',Vanuatu:'فانواتو','New Zealand':'نيوزيلندا','Solomon Islands':'جزر سليمان',Russia:'روسيا',Alaska:'ألاسكا',California:'كاليفورنيا',Italy:'إيطاليا',Iceland:'آيسلندا',Colombia:'كولومبيا',Ecuador:'الإكوادور',Argentina:'الأرجنتين',Bolivia:'بوليفيا',Guatemala:'غواتيمالا','El Salvador':'السلفادور',Nicaragua:'نيكاراغوا','Costa Rica':'كوستاريكا',Panama:'بنما',Venezuela:'فنزويلا',Haiti:'هايتي','Dominican Republic':'جمهورية الدومينيكان','Puerto Rico':'بورتوريكو',Myanmar:'ميانمار',Tajikistan:'طاجيكستان',Kyrgyzstan:'قيرغيزستان',Kazakhstan:'كازاخستان',Uzbekistan:'أوزبكستان',Algeria:'الجزائر',Morocco:'المغرب',Tunisia:'تونس',Libya:'ليبيا',Egypt:'مصر',Yemen:'اليمن',Oman:'عُمان',Ethiopia:'إثيوبيا',Eritrea:'إريتريا',Djibouti:'جيبوتي',Tanzania:'تنزانيا',Kenya:'كينيا',Mozambique:'موزمبيق','South Africa':'جنوب أفريقيا',Cyprus:'قبرص',Croatia:'كرواتيا',Romania:'رومانيا',Albania:'ألبانيا',Portugal:'البرتغال',Spain:'إسبانيا','Timor Leste':'تيمور الشرقية','East Timor':'تيمور الشرقية','New Caledonia':'كاليدونيا الجديدة',Samoa:'ساموا',Guam:'غوام',Hawaii:'هاواي',Nevada:'نيفادا',Oregon:'أوريغون',Canada:'كندا',Mongolia:'منغوليا',Bangladesh:'بنغلاديش',Azerbaijan:'أذربيجان',Georgia:'جورجيا',Armenia:'أرمينيا','South Sandwich Islands':'جزر ساندويتش الجنوبية','South Georgia':'جورجيا الجنوبية','Kermadec Islands':'جزر كيرماديك','Mid-Atlantic Ridge':'وسط المحيط الأطلسي','Loyalty Islands':'جزر لويالتي','Kuril Islands':'جزر الكوريل','Northern Mariana Islands':'جزر ماريانا الشمالية'};
const WIND={N:'شمال',S:'جنوب',E:'شرق',W:'غرب',NE:'شمال شرق',NW:'شمال غرب',SE:'جنوب شرق',SW:'جنوب غرب'};
function where(p){const m=/^(\d+) km ([NSEW]+) of (.+)$/.exec(p||''),k=Object.keys(LAND).sort((a,b)=>b.length-a.length).find(k=>(p||'').includes(k)),land=k?LAND[k]:'';
 if(!m)return{land:land||p||'',txt:land?'':''};const d=m[2].length>2?m[2].slice(1):m[2],city=m[3].split(',')[0];
 return{land:land||city,txt:`على بعد ${m[1]} كم ${WIND[d]||''} <bdi>${esc(city)}</bdi>`}}
async function quakes(now){const j=await json(`https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&starttime=${new Date(now-7*864e5).toISOString().slice(0,10)}&minmagnitude=5.3&orderby=magnitude&limit=12`);
 if(!j?.features)return null;const o=[];for(const f of j.features){const w=where(f.properties.place);if(o.some(x=>x.land===w.land))continue;o.push({m:f.properties.mag,...w,ts:f.properties.time,l:f.properties.url,dep:Math.round(f.geometry.coordinates[2])});if(o.length===4)break}return o}

/* ---------- long reads (Arabic Wikipedia, CC BY-SA) ---------- */
const SKIP=/مراجع|مصادر|انظر|أنظر|وصلات|روابط|معرض|هوامش|ملاحظات|طالع|كتب|قائمة|جوائز|أفلام|ثقافة شعبية|تسمية|أصل الاسم|التأثيل|الاسم/;
const clean=s=>{s=s.replace(/\[\[[^\]]*\]\]/g,'').replace(/\(\s*سماع\s*\)/g,'');for(let i=0;i<3;i++)s=s.replace(/\s*[(（][^()]*(?:[A-Za-z\u0370-\u03ff\u0590-\u05ff\u3040-\u9fff\uac00-\ud7af]|بالإنج|باللات|بالألم|بالفرن|باليون|نقحرة|تلفظ)[^()]*[)）]/g,'');
 return s.replace(/\{\\[^\n]*\}/g,'').replace(/\[[^\]]{0,40}\]/g,'').replace(/\(\s*[،;:]*\s*\)/g,'').replace(/\( +/g,'(').replace(/(\([^()\n]*?) +\)/g,'$1)').replace(/ +\)/g,'').replace(/ +([،.؛:])/g,'$1').replace(/[ \t]+/g,' ')};
const sentences=s=>s.match(/[^.؟!\n]+(?:\.(?=\d)[^.؟!\n]+)*[.؟!]*["»”]?/g)?.map(x=>x.trim()).filter(x=>x.length>15&&ends.test(x))||[];
function chop(ext){const parts=clean(ext).split(/\n(={2,4})\s*([^=\n]+?)\s*\1\n?/),blocks=[];
 blocks.push({h:'',s:sentences(parts[0])});for(let i=1;i<parts.length;i+=3){const h=parts[i+1],b=parts[i+2]||'';if(!SKIP.test(h)&&h.length<34)blocks.push({h,s:sentences(b)})}
 const it=blocks[0].s;let lead='';while(it.length&&(lead.length<150||lead.length+it[0].length<300))lead+=(lead?' ':'')+it.shift();
 const pages=[];let q=blocks.filter(b=>b.s.join(' ').length>170);
 while(pages.length<3&&q.length){const b=q[0];let t='';while(b.s.length&&(!t||t.length+b.s[0].length<560))t+=(t?' ':'')+b.s.shift();
  if(t.length>130)pages.push({h:b.used?'':b.h,p:cut(t,640)});b.used=1;if(b.s.join(' ').length<170||b.n)q.shift();b.n=1}
 return{lead:cut(lead,420),pages}}
const W='https://ar.wikipedia.org/w/api.php?format=json&formatversion=2&action=query&redirects=1';
async function deep(k,week){const a=DEEP[k].slice(1);
 for(let i=0;i<4;i++){const[title,img]=a[(((week-FIRST+i*5)%a.length)+a.length)%a.length].split('|');
  const j=await json(`${W}&prop=extracts%7Cpageimages%7Cpageprops%7Cinfo&ppprop=disambiguation&inprop=url&explaintext=1&exsectionformat=wiki&piprop=thumbnail%7Cname&pithumbsize=960&pilicense=free&titles=${encodeURIComponent(title)}`),p=j?.query?.pages?.[0];
  if(j&&(!p||p.missing||!p.extract||p.pageprops)){console.info('no article '+title);continue}if(!j)return null;
  const c=chop(p.extract);if(c.lead.length<110||!c.pages.length){console.info('too short '+title);continue}
  const r={k,t:title.replace(/ \(.*\)$/,''),l:p.fullurl,img,...c};
  const m=p.thumbnail;if(m&&/\.jpe?g/i.test(p.pageimage||'')&&m.width>=480&&m.width/m.height<1.9&&m.width/m.height>.45){const b=await ask('img',m.source);if(b&&b.length<700000){r.pic=b;r.file=p.pageimage}}
  return r}
 return null}
async function credits(list){const f=list.filter(x=>x.pic);if(!f.length)return;
 const j=await json(`${W}&prop=imageinfo&iiprop=extmetadata&iiextmetadatafilter=Artist%7CLicenseShortName&titles=${f.map(x=>encodeURIComponent('File:'+x.file)).join('%7C')}`),n=s=>s.replace(/^[^:]*:/,'').replace(/_/g,' ');
 for(const x of f){const e=j?.query?.pages?.find(p=>n(p.title)===n('File:'+x.file))?.imageinfo?.[0]?.extmetadata,lic=e?.LicenseShortName?.value;
  const by=plain(e?.Artist?.value||'');if(!lic||!by&&!/public|CC0/i.test(lic)){delete x.pic;continue}x.by=[by&&cut(by,48),lic].filter(Boolean).join('، ')}}

/* ---------- pages ---------- */
const MON=['كانون الثاني','شباط','آذار','نيسان','أيار','حزيران','تموز','آب','أيلول','تشرين الأول','تشرين الثاني','كانون الأول'];
const FIRST=Date.UTC(2026,11,24)/864e5/7;
function build(S){const P=[],used=new Set,w=S.week,pic=k=>{const a=LIB[k],f=a.filter(x=>!used.has(x)),s=f.length?f:a,x=s[w%s.length];used.add(x);return x};
 S.deep.forEach(d=>used.add(d.img));
 const len=t=>t.length>62?' xl':t.length>26?' l':'',src=i=>i.startsWith('data:')?i:`img/${i}.jpg`,pool=S.news.map(x=>({...x}));
 const page=(k,i,h,foot='',c='',z='')=>P.push(`<section class="pg"><div class="in" style="--s:${DEEP[k]?.[0]||'18 32 44'}"><img class="ph ${z}" src="${src(i)}" alt=""><div class="c ${c}"><div class="top">${h}</div><footer><span>${foot}</span><span>${P.length?P.length+1:''}</span></footer></div></div></section>`);
 const A=(x,t,c='')=>`<a class="${c}" href="${esc(x.l)}">${t??esc(x.t)}</a>`,take=(k,n)=>{const o=pool.filter(x=>!x.u&&x.k===k).slice(0,n);o.forEach(x=>x.u=1);return o};
 const paras=(s,n)=>s.split('\n').reduce((o,p)=>{if(o.n<n){const t=cut(p,Math.max(120,n-o.n));o.n+=t.length;o.a.push(t)}return o},{n:0,a:[]});
 const list=(k,n=4)=>{const a=take(k,n);if(a.length>1)page(k,pic(k),`<h2 class="l">${NAME[k]}</h2><ul class="hl">${a.map(x=>`<li>${A(x)}<small>${esc(x.s)}</small></li>`).join('')}</ul>`,'اضغط العنوان لتقرأ الخبر','rd')};
 const long=d=>{if(!d)return;const pics=d.pic||d.img,by=d.pic?`الصورة: ${esc(d.by)}`:/watch|fashion/.test(d.k)?'الصورة تعبيرية':'';
  page(d.k,pics,`<h2 class="${len(d.t)}">${esc(d.t)}</h2><p data-cut>${esc(d.lead)}</p>`,by);
  d.pages.forEach((p,i)=>{const last=i===d.pages.length-1;page(d.k,i%2?pics:d.pic?d.img:pic(d.k),(p.h?`<h3>${esc(p.h)}</h3>`:'')+`<p data-cut>${esc(p.p)}</p>`+(last?`<p class="sm">${A(d,'النص مختصر من ويكيبيديا العربية (CC BY-SA 4.0). اقرأ المقالة كاملة','u')}</p>`:''),'','rd',i%2?'z':'')})};
 // An article of a science or technology site: its opening here, the rest on the site itself.
 const piece=k=>{const x=pool.filter(x=>!x.u&&k.includes(x.k)&&x.d.length>90).sort((a,b)=>(b.d.length>600)-(a.d.length>600))[0];if(!x)return;x.u=1;const i=pic(LIB[x.k]?x.k:'science');
  page(x.k,i,`<h2 class="${len(x.t)}">${A(x)}</h2>${paras(x.d,x.d.length>600?620:320).a.map(p=>`<p data-cut>${esc(p)}</p>`).join('')}<p class="sm">${A(x,'أكمل القراءة في '+esc(x.s),'u')}</p>`,'','rd')};
 const D=k=>S.deep.find(d=>d.k===k),mon=new Date(S.week*7*864e5),q=S.quakes||[],big=q[0]&&q[0].m>=6.5?q[0]:null,n1=pool.find(x=>x.k==='nature'),sc=pool.find(x=>x.k==='science');
 const te=[big?['زلزال بقوة '+big.m.toFixed(1)+' في '+big.land,'هذا الأسبوع','hot']:n1?[n1.t,n1.s,'hot']:null,...S.deep.slice(w%3,w%3+2).map(d=>[d.t,NAME[d.k],'']),sc?[sc.t,sc.s,'']:null].filter(Boolean).slice(0,4);
 const covers=['cover','krakatoa','earth','mountain','lava2','nile','clouds','moon','dunes','storm','kayak','bridge'];
 page('',covers[w%covers.length],`<div class="mast"><h1>نافذة</h1><p><span>العدد ${S.week-FIRST+1}</span><span>الخميس ${mon.getUTCDate()} ${MON[mon.getUTCMonth()]} ${mon.getUTCFullYear()}</span></p></div><ul class="te">${te.map(t=>`<li class="${t[2]}">${esc(cut(t[0],80))}<small>${esc(t[1])}</small></li>`).join('')}</ul>`);
 if(q.length){page('nature',pic('nature'),`<h2 class="l">${big?'زلزال كبير يهز '+esc(big.land):'الأرض تتحرك'}</h2><div class="q">${q.map(x=>`<b>${x.m.toFixed(1)}</b><span>${A(x,esc(x.land))}<small>${x.txt}${x.txt?'، ':''}العمق ${x.dep} كم، ${new Date(x.ts).getDate()} ${MON[new Date(x.ts).getMonth()]}</small></span>`).join('')}</div><p class="sm">أقوى زلازل الأيام السبعة الأخيرة. كل درجة كاملة تعني طاقة أكبر بنحو 32 مرة.</p>`,'المصدر: هيئة المسح الجيولوجي الأمريكية','rd')}
 list('nature');long(D('nature'));piece(['science','nature']);
 long(D('watch'));list('watch');long(D('tech'));piece(['tech']);list('tech');
 long(D('science'));list('science');long(D('history'));list('history');long(D('geo'));piece(['science','geo','climate']);list('geo');
 long(D('climate'));list('climate');long(D('fashion'));list('fashion');piece(['science','tech','history']);
 if(P.length%2===0)piece(['tech','science','climate','history','fashion']);if(P.length%2===0)P.pop();
 page('','bridge',`<h2>نافذة</h2><p>العدد القادم يوم الخميس. وإن وقع حدث كبير قبل ذلك، تجده هنا حين تفتح المجلة.</p><button type="button" id="again">حدّث الآن</button><p class="sm">مجلة خاصة للقراءة الشخصية. مصدر كل نص مكتوب تحته. الصور التي بلا اسم تعبيرية، وهي من Wikimedia Commons برخصة CC0 أو ملكية عامة:</p><p class="sm" dir="ltr" style="text-align:right">NASA · USGS · NOAA/CIRA · U.S. Navy · Library of Congress · The Met · Bodleian Library · Katsushika Hokusai · J. D. Griggs · James St. John · Jim Peaco (NPS) · Herbert Ponting · Unsplash · Artem Pochepetsky</p>`);
 return P}
// Shortens long texts until every page leaves room for its picture.
function fit(){const bad=[];document.querySelectorAll('.pg').forEach((p,i)=>{p.style.cssText='width:400px;height:600px;visibility:hidden';p.classList.add('on');
 const t=p.querySelector('.top'),max=p.querySelector('.rd')?500:455,over=()=>t.offsetHeight>max;
 for(let g=0;g<70&&over();g++){const l=[...p.querySelectorAll('[data-cut]')].filter(e=>e.textContent.length>70).sort((a,b)=>b.textContent.length-a.textContent.length)[0];
  if(l)l.textContent=cut(l.textContent,l.textContent.length-14);else{const li=p.querySelectorAll('.hl li,.te li');if(li.length>1)li[li.length-1].remove();else break}}
 if(over())bad.push(i);p.style.cssText='';p.classList.remove('on')});self.__bad=bad}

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

/* ---------- the week ---------- */
const today=()=>{const d=new Date(Date.now()-5*36e5);return Math.floor(Date.UTC(d.getFullYear(),d.getMonth(),d.getDate())/864e5)},weekNow=()=>Math.floor(today()/7); // 1 Jan 1970 was a Thursday
const KEY='nafidha.week',read=()=>{try{return JSON.parse(localStorage.getItem(KEY))}catch{return null}};
const say=t=>{$$('msg').textContent=t;$$('msg').hidden=false;setTimeout(()=>$$('msg').hidden=true,6000)};
async function main(){try{localStorage.removeItem('nafidha.issue')}catch{}
 let S=read();const w=weekNow(),now=Date.now(),force=sessionStorage.getItem('force');sessionStorage.removeItem('force');
 const fresh=!S||S.week!==w||S.deep.length<8,stale=force||fresh||now-S.at>4*36e5;
 if(stale){let n=0;const all=FEEDS.length+1+(fresh?8:0),tick=()=>$$('wtext').textContent=`${fresh?'نُحضّر عدد هذا الأسبوع':'نبحث عن الجديد'}… ${++n} من ${all}`;
  const keep=S&&S.week===w?S.deep:[],kinds=Object.keys(LIB).filter(k=>DEEP[k]);
  const[nw,q,dp]=await Promise.all([news(now,tick),quakes(now).then(r=>{tick();return r}),fresh?Promise.all(kinds.map(k=>{const o=keep.find(d=>d.k===k);return o?(tick(),o):deep(k,w).catch(e=>(console.warn(k,e),null)).then(r=>{tick();return r})})):S.deep]);
  const dd=dp.filter(Boolean);if(fresh)await credits(dd.filter(d=>d.pic&&!d.by));
  console.info('deep '+dd.map(d=>d.k+':'+d.t+':'+d.pages.length+(d.pic?':pic':'')).join(' | ')+' quakes '+(q?q.length:'none'));
  if(dd.length>=3||nw.length>=10){S={week:w,at:nw.length?now:0,news:nw.length>=6?nw:S?.news||[],quakes:q||S?.quakes||[],deep:dd.length?dd:S?.deep||[]};
   try{localStorage.setItem(KEY,JSON.stringify(S))}catch{try{localStorage.setItem(KEY,JSON.stringify({...S,deep:S.deep.map(({pic,by,...d})=>d)}))}catch{}}}
  else if(S)say('لا يوجد اتصال. هذا آخر عدد محفوظ.');
  else{S={week:w,at:0,news:[],quakes:[],deep:[]};say('المجلة تحتاج إلى الإنترنت في المرة الأولى. افتحها ثانيةً حين يعود الاتصال.')}}
 $$('book').innerHTML=build(S).join('');await document.fonts.ready;fit();
 startViewer(picture);$$('again').onclick=()=>{sessionStorage.setItem('force','1');location.reload()};$$('wait').hidden=true;self.__ready=true;
 console.info('ready pages='+document.querySelectorAll('.pg').length+' tight='+self.__bad+' stored='+(localStorage.getItem(KEY)||'').length);
 document.addEventListener('visibilitychange',()=>{if(!document.hidden&&__mag.state().idx===0&&(weekNow()!==w||Date.now()-now>4*36e5))location.reload()})}
self.appBack=()=>{if(self.__mag&&__mag.state().idx>0){__mag.home();return true}return false};
main();
