// Paper-turning viewer. At rest the real HTML pages show; while a sheet turns, a WebGL
// canvas draws it bending round a cylinder. Going back plays the very same motion reversed.
// picture(i) returns a promise of a canvas showing page i.
self.startViewer=picture=>{
const $=i=>document.getElementById(i),stage=$('stage'),book=$('book'),cv=$('gl');
const pgs=[...document.querySelectorAll('.pg')],N=pgs.length;
const still=matchMedia('(prefers-reduced-motion:reduce)').matches;
let idx=0,wide=false,W=0,H=0,cx=0,cy=0,turn=null,want=0;

/* ---------- WebGL ---------- */
const VS=`attribute vec2 a;uniform vec2 S,C,P,M;uniform vec3 F;uniform vec2 n;uniform float mode,sp;
varying vec2 q,uv;varying float ph;
void main(){vec2 p=a;ph=0.;float z=0.;uv=vec2(a.x/F.x,a.y/F.y);vec2 o=p;
 if(mode>.5){float r=max(F.z,.01),d=dot(p-P,n);if(d>0.){ph=d/r;float f;
  if(ph<3.14159265){f=r*sin(ph);z=r*(1.-cos(ph));}else{f=3.14159265*r-d;z=2.*r;ph=3.14159265;}
  o=p+n*(f-d);}}
 q=o;vec2 s=vec2(sp-o.x,C.y-F.y*.5+o.y);float D=3.4*F.y,k=D/(D-z);s=C+(s-C)*k;
 gl_Position=vec4(s.x/S.x*2.-1.,1.-s.y/S.y*2.,-z/(4.*F.y)-mode*.001,1.);}`;
const FS=`precision highp float;varying vec2 q,uv;varying float ph;
uniform vec3 F;uniform vec2 P,n;uniform float mode,side,ghost,amt;uniform sampler2D A,B;
float shad(vec2 p){float r=max(F.z,.01),d=dot(p-P,n);
 if(d>0.)return .52*exp(-max(0.,d-r)/(r*.9+5.));
 vec2 m=p+n*(3.14159265*r-2.*d);vec2 e=max(m-F.xy,0.)+max(-m,0.);return .34*exp(-length(e)/(r*.35+5.));}
float flap(vec2 p){float r=max(F.z,.01),d=min(dot(p-P,n),0.);vec2 m=p+n*(3.14159265*r-2.*d);vec2 e=max(m-F.xy,0.)+max(-m,0.);return .34*exp(-length(e)/(r*.35+5.));}
vec3 gut(vec3 c,float x){return c*(1.-.26*exp(-x/(F.x*.03))-.07*exp(-x/(F.x*.12)));}
void main(){
 if(mode<-.5){vec2 e=max(abs(q-vec2(side*F.x*.5,F.y*.5+9.))-vec2(F.x*.5,F.y*.5)+6.,0.);gl_FragColor=vec4(0.,0.,0.,.42*exp(-length(e)/13.));return;}
 vec3 c;
 if(mode<.5){float x=abs(uv.x);c=texture2D(A,vec2(side>0.?1.-x:x,uv.y)).rgb;c=gut(c,x*F.x);c*=1.-amt*shad(q);}
 else{float x=uv.x,s=sin(ph);
  if(gl_FrontFacing){c=gut(texture2D(A,vec2(1.-x,uv.y)).rgb,x*F.x);
   c*=1.-.42*pow(max(s,0.),1.4);c+=.05*exp(-pow((ph-.4)/.22,2.));c*=1.-amt*flap(q)*(1.-smoothstep(0.,1.3,ph));}
  else{if(ghost>.5){c=mix(vec3(.972,.966,.952),texture2D(A,vec2(1.-x,uv.y)).rgb,.09);}
   else c=texture2D(B,vec2(x,uv.y)).rgb;
   c=gut(c,x*F.x);c*=1.-.34*pow(max(s,0.),1.5);c+=.13*exp(-pow((ph-2.3)/.3,2.));}}
 gl_FragColor=vec4(c,1.);}`;
let gl=null,U={},grid=null,quad=null,cnt=0;const tex=new Map();
function init(){try{gl=cv.getContext('webgl',{antialias:true,alpha:true,premultipliedAlpha:true})}catch{gl=null}
 if(!gl)return;
 const sh=(t,s)=>{const o=gl.createShader(t);gl.shaderSource(o,s);gl.compileShader(o);if(!gl.getShaderParameter(o,gl.COMPILE_STATUS))throw new Error(gl.getShaderInfoLog(o));return o};
 try{const p=gl.createProgram();gl.attachShader(p,sh(gl.VERTEX_SHADER,VS));gl.attachShader(p,sh(gl.FRAGMENT_SHADER,FS));gl.linkProgram(p);
  if(!gl.getProgramParameter(p,gl.LINK_STATUS))throw new Error(gl.getProgramInfoLog(p));gl.useProgram(p);
  for(const k of['S','C','P','F','n','mode','sp','side','ghost','amt','A','B'])U[k]=gl.getUniformLocation(p,k);
  gl.uniform1i(U.A,0);gl.uniform1i(U.B,1);U.a=gl.getAttribLocation(p,'a');gl.enableVertexAttribArray(U.a)}
 catch(e){console.warn(e);gl=null}}
function mesh(){if(!gl)return;const X=70,Y=60,v=[];
 for(let j=0;j<Y;j++)for(let i=0;i<X;i++){const a=i/X*W,b=(i+1)/X*W,c=j/Y*H,d=(j+1)/Y*H;
  // wound so that the printed front faces the reader
  v.push(a,c,b,c,a,d, b,c,b,d,a,d)}
 cnt=v.length/2;grid??=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,grid);gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(v),gl.STATIC_DRAW);
 quad??=gl.createBuffer();gl.frontFace(gl.CCW)}
function load(i){if(!gl||i<0||i>=N)return Promise.resolve();let t=tex.get(i);if(t)return t.p;
 t={t:null};tex.set(i,t);
 t.p=picture(i,()=>Math.abs(i-idx)).then(im=>{if(tex.get(i)!==t)return;const x=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,x);
  gl.texImage2D(gl.TEXTURE_2D,0,gl.RGB,gl.RGB,gl.UNSIGNED_BYTE,im);
  for(const[a,b]of[[gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE],[gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE],[gl.TEXTURE_MIN_FILTER,gl.LINEAR],[gl.TEXTURE_MAG_FILTER,gl.LINEAR]])gl.texParameteri(gl.TEXTURE_2D,a,b);t.t=x}).catch(()=>{tex.delete(i)});
 return t.p}
function warm(){load(0);for(let d=0;d<=4;d++){load(idx+d);load(idx-d)}
 for(const[i,t]of tex)if(i&&Math.abs(i-idx)>7){if(t.t)gl.deleteTexture(t.t);tex.delete(i)}}
const ready=a=>a.every(i=>i<0||i>=N||tex.get(i)?.t);
const bind=(u,i)=>{gl.activeTexture(u?gl.TEXTURE1:gl.TEXTURE0);gl.bindTexture(gl.TEXTURE_2D,tex.get(i)?.t||null)};

/* ---------- one frame of a turn: s=0 sheet lies as before, s=1 sheet fully turned ---------- */
const smooth=x=>x*x*(3-2*x);
function off(i){return!wide?W/2:i===0?W/2:i>=N-1?-W/2:0} // where the spine sits, from the middle
function draw(t){const s=Math.max(0,Math.min(1,t.s)),dpr=Math.min(devicePixelRatio||1,2),sw=stage.clientWidth,sh=stage.clientHeight;
 if(cv.width!==Math.round(sw*dpr)||cv.height!==Math.round(sh*dpr)){cv.width=Math.round(sw*dpr);cv.height=Math.round(sh*dpr)}
 gl.viewport(0,0,cv.width,cv.height);gl.clearColor(0,0,0,0);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
 const r=Math.min(.19*W*Math.pow(Math.sin(Math.PI*s),.55),(1-s)*W*.6)+.01,c=Math.max(0,W*(1-s)-Math.PI*r/2),
  th=(t.top?-1:1)*.52*Math.pow(1-s,1.15),sp=cx+t.o0+(t.o1-t.o0)*smooth(s);
 gl.uniform2f(U.S,sw,sh);gl.uniform2f(U.C,cx,cy);gl.uniform3f(U.F,W,H,r);gl.uniform2f(U.P,c,t.top?0:H);gl.uniform2f(U.n,Math.cos(th),Math.sin(th));
 gl.uniform1f(U.sp,sp);gl.uniform1f(U.amt,smooth(Math.min(1,Math.min(s,1-s)*9)));gl.uniform1f(U.ghost,wide?0:1);
 const flat=(mode,side,i,pad)=>{const x0=side>0?-pad:-W-pad,x1=side>0?W+pad:pad;gl.bindBuffer(gl.ARRAY_BUFFER,quad);
  gl.bufferData(gl.ARRAY_BUFFER,new Float32Array([x0,-pad,x1,-pad,x0,H+pad,x1,-pad,x1,H+pad,x0,H+pad]),gl.DYNAMIC_DRAW);gl.vertexAttribPointer(U.a,2,gl.FLOAT,false,0,0);
  gl.uniform1f(U.mode,mode);gl.uniform1f(U.side,side);if(i!=null)bind(0,i);gl.drawArrays(gl.TRIANGLES,0,6)};
 gl.disable(gl.DEPTH_TEST);gl.enable(gl.BLEND);gl.blendFunc(gl.ONE,gl.ONE_MINUS_SRC_ALPHA);
 const L=t.under<N&&t.under>=0,R=wide&&t.right>=0;
 if(L||s<.5)flat(-1,1,null,50);if(R)flat(-1,-1,null,50);
 if(L)flat(0,1,t.under,0);if(R)flat(0,-1,t.right,0);
 gl.disable(gl.BLEND);gl.enable(gl.DEPTH_TEST);gl.depthFunc(gl.LEQUAL);
 gl.bindBuffer(gl.ARRAY_BUFFER,grid);gl.vertexAttribPointer(U.a,2,gl.FLOAT,false,0,0);gl.uniform1f(U.mode,1);gl.uniform1f(U.side,1);
 bind(0,t.front);if(wide)bind(1,t.front+1);gl.drawArrays(gl.TRIANGLES,0,cnt)}

/* ---------- pages at rest ---------- */
// In a spread the right page carries the lower number, as in an Arabic book.
const leftOf=i=>i===0?0:i%2?i+1:i;
function place(){const sw=stage.clientWidth,sh=stage.clientHeight,aw=sw-20,ah=sh-22,d=Math.min(aw/2,ah/1.5);wide=d>=300;
 W=Math.round(wide?d:Math.min(aw,ah/1.5,590));H=Math.round(W*1.5);cx=sw/2;cy=sh/2-3;mesh();show()}
function show(){if(wide)idx=idx===0||idx>=N-1?Math.min(idx,N-1):idx%2?idx:idx-1;
 const sp=cx+off(idx),top=cy-H/2;
 pgs.forEach((p,i)=>{const l=wide?(idx<N-1&&i===(idx===0?0:idx+1)):i===idx,r=wide&&idx>0&&i===idx;
  p.classList.toggle('on',l||r);p.classList.toggle('rt',r);p.inert=!(l||r);
  if(l||r)p.style.cssText=`width:${W}px;height:${H}px;top:${top}px;left:${r?sp:sp-W}px`});
 $('num').textContent=(wide&&idx>0&&idx<N-1?`${idx+1}–${idx+2}`:idx+1)+` من ${N}`;
 $('prev').disabled=idx===0;$('home').disabled=idx===1;self.onPage?.(idx);$('next').disabled=idx>=N-1;warm()}
function plan(dir){ // which sheet moves, and what lies under it
 if(!wide){const f=dir>0?idx:idx-1;if(f<0||f+1>=N)return null;return{dir,front:f,under:f+1,right:-1,from:f,to:f+1,o0:W/2,o1:W/2}}
 const a=idx===0?0:idx+1,f=dir>0?a:a-2;if(f<0||f>=N-1)return null;
 const to=f+1,from=f===0?0:f-1;return{dir,front:f,under:f+2,right:f-1,from,to,o0:off(from),o1:off(to)}}
function open(dir,top){const t=plan(dir);if(!t)return null;const need=[t.front,t.under,t.right].concat(wide?[t.front+1]:[]);
 t.s=dir>0?0:1;t.top=top;t.need=need;if(!gl||still||!ready(need)){need.forEach(load);t.plain=true;return t}
 draw(t);cv.style.visibility='visible';book.style.visibility='hidden';return t}
function finish(t,done){idx=(t.dir>0)===done?t.to:t.from;turn=null;show();book.style.visibility='';
 requestAnimationFrame(()=>requestAnimationFrame(()=>{if(!turn)cv.style.visibility='hidden'}));
 if(want){const d=want;want=0;go(d)}}
function run(t,done,soft){const a=t.s,b=(t.dir>0)===done?1:0,dist=Math.abs(b-a),T=Math.max(260,(soft?900:1150)*Math.pow(dist,.7));let t0=null;t.auto=true;
 const step=now=>{t0??=now;const k=Math.min(1,(now-t0)/T),e=soft?1-Math.pow(1-k,2.6):k<.5?2.4*Math.pow(k,2.2)*.957:1-Math.pow(2*(1-k),2.4)/2;
  t.s=a+(b-a)*Math.min(1,e);draw(t);k<1?requestAnimationFrame(step):finish(t,done)};requestAnimationFrame(step)}
function go(dir){if(turn){want=dir;return}const t=open(dir,false);if(!t)return;
 if(t.plain){if(gl&&!still){turn=t;Promise.all(t.need.map(load)).then(()=>{turn=null;const u=open(dir,false);if(!u)return;if(u.plain)return finish(u,true);turn=u;run(u,true,false)});return}
  finish(t,true);return}
 turn=t;run(t,true,false)}

// Straight back to the cover: its sheet folds back over whatever page is open.
function home(){if(turn||idx===0)return;const t={dir:-1,front:0,under:idx,right:-1,from:0,to:idx,o0:W/2,o1:W/2,s:1,top:false};
 if(wide||!gl||still||!ready([0,idx])){idx=0;show();return}
 draw(t);cv.style.visibility='visible';book.style.visibility='hidden';turn=t;run(t,true,false)}

/* ---------- finger and mouse ---------- */
let g=null,moved=false;
// A drag may start on a headline; only a real tap opens it.
stage.addEventListener('dragstart',e=>e.preventDefault());
stage.addEventListener('click',e=>{if(moved||turn){e.preventDefault();e.stopPropagation()}},true);
stage.addEventListener('pointerdown',e=>{if(!e.isPrimary||turn)return;moved=false;g={link:e.target.closest('a,button'),id:e.pointerId,x:e.clientX,y:e.clientY,t:e.timeStamp,vx:0,lx:e.clientX,lt:e.timeStamp}});
addEventListener('pointermove',e=>{if(!g||e.pointerId!==g.id)return;const dx=e.clientX-g.x;
 if(e.timeStamp>g.lt){g.vx=.6*g.vx+.4*(e.clientX-g.lx)/(e.timeStamp-g.lt);g.lx=e.clientX;g.lt=e.timeStamp}
 if(!g.turn){if(Math.abs(dx)<8)return;moved=true;const b=stage.getBoundingClientRect(),t=open(dx>0?1:-1,g.y-b.top<cy-H*.12);
  if(!t){g=null;return}if(t.plain){const d=t.dir;g=null;go(d);return}g.turn=turn=t}
 const t=g.turn,p=Math.max(0,dx*t.dir)*.72/W;t.s=t.dir>0?Math.min(.985,p):Math.max(.015,1-p);
 if(!g.raf)g.raf=requestAnimationFrame(()=>{if(g){g.raf=0;if(!t.auto)draw(t)}})});
const up=e=>{if(!g||e.pointerId!==g.id)return;const h=g;g=null;if(h.raf)cancelAnimationFrame(h.raf);
 if(!h.turn){if(!h.link&&e.type==='pointerup'&&e.timeStamp-h.t<300){const x=(e.clientX-stage.getBoundingClientRect().left-cx)/(wide?W:W/2);if(x<-.62)go(1);else if(x>.62)go(-1)}return}
 const t=h.turn,p=t.dir>0?t.s:1-t.s,v=h.vx*t.dir;run(t,e.type==='pointerup'&&(p>.2||v>.35)&&v>-.3,true)};
addEventListener('pointerup',up);addEventListener('pointercancel',up);
$('next').onclick=()=>go(1);$('prev').onclick=()=>go(-1);$('home').onclick=()=>{if(!turn){idx=1;show()}};
addEventListener('keydown',e=>{if(e.key==='ArrowLeft')go(1);if(e.key==='ArrowRight')go(-1)});
document.querySelectorAll('[data-show]').forEach(b=>b.onclick=()=>{$(b.dataset.show).hidden=false;b.hidden=true;const t=tex.get(idx);tex.clear();warm()});
cv.addEventListener('webglcontextlost',e=>{e.preventDefault();gl=null;tex.clear();cv.style.visibility='hidden';book.style.visibility='';turn=null});
init();place();addEventListener('resize',()=>{if(turn){const t=turn;turn=null;idx=t.from;cv.style.visibility='hidden';book.style.visibility=''}place()});
self.__mag={home,jump(i){if(turn)return;idx=Math.max(0,Math.min(N-1,i));show()},width:()=>W,state:()=>({idx,wide,s:turn?.s,gl:!!gl,tex:[...tex].filter(x=>x[1].t).length}),peek(dir,s,top){const t=open(dir,top);if(!t||t.plain)return false;turn=t;t.s=s;draw(t);return true},drop(){const t=turn;if(t)finish(t,true)}};
}
