// The 3D part of the Living Sky, in plain WebGL 2: the sky, a textured moon in tonight's real shape, and a
// little garden along the bottom.
//  1 Displacement + triplanar: moon and ground are meshes pushed in and out by a height map. The same map is
//    projected from three sides, so craters and soil never stretch and there are no seams.
//  2 Instanced foliage + wind: one blade and one flower, drawn many times in one call. Gusts roll over the field.
//  3 Image-based lighting + tone mapping: the hour's sky is drawn into a small environment picture that lights
//    everything, blurred for soft light and sharper for sheen. Colours are linear and end in a filmic curve.
//  4 Soft shadows: a shadow map from the sun or moon. The edge gets softer the further the shadow falls.
//  5 Ambient occlusion (GTAO): how much sky each point can see, from the depth buffer.
//  6 Light shafts: air lit by the sun or moon, marched towards the light through a mask of the real page, so
//    bubbles, cards, stickers and drawings throw shadows through it.
const SIZE=256
/** Repeating noise: R moon height with craters, G the moon's dark seas, B hills, A fine grain. */
export function material(){
 let seed=7
 const rnd=()=>(seed=(seed*16807)%2147483647)/2147483647
 const lattice=Array.from({length:4096},rnd)
 const smooth=t=>t*t*(3-2*t)
 const noise=(x,y,period,salt)=>{
  const X=x*period/SIZE,Y=y*period/SIZE,i=Math.floor(X),j=Math.floor(Y),u=smooth(X-i),v=smooth(Y-j)
  const at=(a,b)=>lattice[((a%period)*71+(b%period)*157+salt*911)&4095]
  return (at(i,j)*(1-u)+at(i+1,j)*u)*(1-v)+(at(i,j+1)*(1-u)+at(i+1,j+1)*u)*v
 }
 const cloud=(x,y,first,salt,octaves)=>{let sum=0,part=.5,all=0;for(let o=0;o<octaves;o++){sum+=noise(x,y,first<<o,salt+o)*part;all+=part;part*=.5}return sum/all}
 const height=new Float32Array(SIZE*SIZE)
 for(let y=0,i=0;y<SIZE;y++)for(let x=0;x<SIZE;x++,i++)height[i]=.5+(cloud(x,y,8,3,4)-.5)*.35
 for(let c=0;c<70;c++){
  const cx=rnd()*SIZE,cy=rnd()*SIZE,r=3+22*rnd()**3,reach=Math.ceil(r*1.6),deep=.1+.16*Math.min(1,r/14)
  for(let dy=-reach;dy<=reach;dy++)for(let dx=-reach;dx<=reach;dx++){
   const d=Math.hypot(dx,dy)/r;if(d>1.6)continue
   // A bowl, a raised rim, and thrown-out dust fading away.
   const shape=d<1?-deep*(1-d*d)+deep*.45*d**6:deep*.45*(1-(d-1)/.6)**2
   height[((cy+dy+SIZE|0)%SIZE)*SIZE+((cx+dx+SIZE|0)%SIZE)]+=shape
  }
 }
 const data=new Uint8Array(SIZE*SIZE*4),byte=v=>Math.max(0,Math.min(255,v*255))
 for(let y=0,i=0;y<SIZE;y++)for(let x=0;x<SIZE;x++,i++){
  const sea=cloud(x,y,3,20,3)
  data.set([byte(height[i]),byte(smooth(Math.min(1,Math.max(0,(sea-.42)/.2)))),byte(cloud(x,y,4,40,4)),byte(noise(x,y,64,60)*.6+noise(x,y,128,61)*.4)],i*4)
 }
 return data
}
const head=`#version 300 es
precision highp float;precision highp sampler2D;
uniform sampler2D map;uniform float time;
vec4 triplanar(vec3 p,vec3 n){vec3 w=pow(abs(n),vec3(4.));w/=w.x+w.y+w.z;return textureLod(map,p.zy,0.)*w.x+textureLod(map,p.xz,0.)*w.y+textureLod(map,p.xy,0.)*w.z;}
vec3 linear(vec3 c){return pow(c,vec3(2.2));}
float dither(vec2 p){return fract(52.9829189*fract(dot(p,vec2(.06711056,.00583715))));}
`
const tone=`vec3 film(vec3 x){x*=.92;return pow(clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.),vec3(1./2.2));}
`
const field=head+`
uniform mat4 view;uniform vec3 eye;uniform vec2 lens;
float land(vec2 p){return textureLod(map,p*.045+.13,0.).b*1.25+textureLod(map,p*.16,0.).b*.22-.55+smoothstep(0.,7.,-p.y)*.32;}
// Gusts roll across the field; each blade also has its own small tremble.
float gust(vec2 p,float own){return sin(time*1.15+p.x*1.1+p.y*.6)*.32+(textureLod(map,vec2(p.x*.035-time*.028,p.y*.05),0.).b-.45)*2.1+sin(time*3.4+own*40.)*.07;}
float half_width(float z){return (5.6-z)*lens.x*1.06;}
vec3 blade(vec4 spot,float up){
 vec2 root=vec2(spot.x*half_width(spot.y),spot.y);float bend=gust(root,spot.w)*up*up*spot.z;
 return vec3(root.x+bend*.62,land(root)+up*spot.z-abs(bend)*.26*up,root.y+bend*.14);
}
`
const lit=field+`
uniform sampler2D around,shade;uniform mat4 toLight;uniform vec3 light,lamp;uniform float soft;
vec3 sky(vec3 d,float blur){vec3 c=textureLod(around,vec2(atan(d.x,-d.z)/6.28318+.5,acos(clamp(d.y,-1.,1.))/3.14159),blur).rgb;return c*c*8.;}
// Blockers near the point give a tight edge, far ones a wide one (PCSS), with a turned spiral of samples.
float shadow(vec3 p,vec2 at){
 vec3 q=(toLight*vec4(p,1.)).xyz*.5+.5;vec2 rim=smoothstep(vec2(0.),vec2(.06),q.xy)*smoothstep(vec2(0.),vec2(.06),1.-q.xy);float inside=rim.x*rim.y;
 if(inside<=0.||soft<.5)return 1.;
 float turn=dither(at)*6.28318,near=0.,found=0.;vec2 texel=1./vec2(textureSize(shade,0));q.z-=.0022;
 for(int i=0;i<6;i++){float a=turn+float(i)*2.4,r=sqrt(float(i)+.5)*3.2;float d=textureLod(shade,q.xy+vec2(cos(a),sin(a))*r*texel,0.).r;if(d<q.z){near+=d;found++;}}
 if(found<.5)return 1.;
 float wide=clamp((q.z-near/found)*150.,1.1,9.),sum=0.;int n=soft>1.5?14:7;
 for(int i=0;i<n;i++){float a=turn+float(i)*2.4,r=sqrt((float(i)+.5)/float(n))*wide;sum+=step(q.z,textureLod(shade,q.xy+vec2(cos(a),sin(a))*r*texel,0.).r);}
 return mix(1.,sum/float(n),inside);
}
vec3 lightUp(vec3 albedo,vec3 n,vec3 p,float shaded,float rough,float glow){
 vec3 v=normalize(eye-p);float face=max(dot(n,light),0.),through=glow*pow(max(dot(-v,light),0.),3.)*.9+glow*max(dot(-n,light),0.)*.55;
 float edge=.04+.96*pow(1.-max(dot(n,v),0.),5.);
 return albedo*sky(n,4.2)+albedo*lamp*(face+through)*shaded+sky(reflect(-v,n),rough*4.)*edge*.35*mix(.5,1.,shaded);
}
`
const flatQuad=`#version 300 es
in vec2 p;out vec2 at;void main(){at=p*.5+.5;gl_Position=vec4(p,0.,1.);}`
export const programs={
 sky:[flatQuad,head+tone+`in vec2 at;out vec4 o;
uniform sampler2D shafts;uniform vec3 top,middle,bottom,sunface,beam;uniform vec4 sunglow,sunat,moonat;uniform vec2 size;uniform float starry,unit,veil,deep,gone;
float hash(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
// One field of stars, a grid of cells apart; a share of them is empty.
vec3 stars(vec2 px,float grid,float rare,float big,float seed){
 vec2 cell=floor(px/grid),f=fract(px/grid);float h=hash(cell+seed);if(h<rare)return vec3(0.);
 float k=(h-rare)/(1.-rare),size=big*(.55+.75*k*k);vec2 s=.18+.64*vec2(hash(cell+seed+3.),hash(cell+seed+7.)),q=(f-s)*grid;
 float d=length(q),core=smoothstep(size,size*.25,d),halo=exp(-d/(size*1.7))*.35*k,cross=k>.8?(exp(-abs(q.x)*1.5-abs(q.y)*.22)+exp(-abs(q.y)*1.5-abs(q.x)*.22))*.4:0.;
 float twinkle=.62+.38*sin(time*(1.1+k*2.3)+h*90.),hue=hash(cell+seed+11.);
 return (hue<.22?vec3(1.,.84,.62):hue>.7?vec3(.72,.83,1.):vec3(1.))*(core+halo+cross)*twinkle;
}
void main(){
 vec2 px=vec2(at.x,1.-at.y)*size;float y=px.y/size.y;
 vec3 c=y<.5?mix(top,middle,y*2.):mix(middle,bottom,y*2.-1.);
 if(starry>.02){
  vec2 cell=floor(px/46.),f=fract(px/46.);float h=hash(cell);
  if(h>.52){vec2 s=.2+.6*vec2(hash(cell+3.),hash(cell+7.));float big=h>.93?2.1:1.15,d=length((f-s)*46.);
   float twinkle=.55+.45*sin(time*(1.2+h*1.6)+h*60.);
   c=mix(c,h>.8?vec3(1.,.89,.64):vec3(1.),(1.-deep)*smoothstep(big,big-.9,d)*starry*twinkle*smoothstep(.72,.35,y));}
 }
 if(deep>.01){
  // The Milky Way: a band across the sky, with its dark lanes. Around it the screen stays off.
  vec2 q=(px-size*vec2(.55,.33))/size.x;float across=dot(q,normalize(vec2(.62,.78))),along=dot(q,normalize(vec2(.78,-.62)));
  float cloudy=textureLod(map,vec2(along*.55,across*.8)+.1,0.).b,fine=textureLod(map,vec2(along*1.7,across*2.1)+.4,0.).a,band=exp(-across*across*13.),low=smoothstep(.8,.45,y);
  float milk=band*smoothstep(.32,.78,cloudy)*(.55+.6*fine),lane=smoothstep(.13,.0,abs(across+.03-.16*(cloudy-.5)))*.5;milk*=(1.-lane)*(1.-gone);
  c+=deep*low*smoothstep(.06,.7,milk)*mix(vec3(.15,.14,.33),vec3(.42,.30,.44),smoothstep(.45,.85,cloudy))*.6;
  vec3 field=stars(px,41.,.62,1.25,0.)+stars(px,23.,.66-.2*band,.8,31.)*.8+stars(px,12.,.76-.34*band,.52,77.)*.55;
  c+=deep*field*smoothstep(.83,.5,y)*(1.-.45*gone);
  // Now and then one falls.
  float turn=floor(time/9.),t=fract(time/9.)*9.;vec2 from=size*vec2(.15+.6*hash(vec2(turn,1.)),.06+.2*hash(vec2(turn,2.))),way=normalize(vec2(.86,.5));
  vec2 rel=px-from-way*t*size.x*.95;float back=-dot(rel,way),off=abs(dot(rel,vec2(-way.y,way.x)));
  if(t<1.1&&back>0.)c+=deep*vec3(.9,.95,1.)*smoothstep(1.4,0.,off)*exp(-back/(size.x*.11))*smoothstep(1.1,.7,t);
 }
 float d=length(px-sunat.xy);
 c=mix(c,sunglow.rgb,sunglow.a*sunat.w*max(0.,1.-d/(100.*unit)));float disc=d;
 d=length(px-moonat.xy)/moonat.z;c+=vec3(1.,.94,.79)*moonat.w*(.34*exp(-max(0.,d-.8)*1.9)+deep*.09*max(0.,exp(-max(0.,d-.9)*.62)-.03));
 vec2 ray=texture(shafts,at).rg;c=c*(1.-veil*ray.g)+beam*ray.r;
 c=mix(c,vec3(1.),.14*sunat.w*smoothstep(50.*unit+1.,50.*unit,disc));c=mix(c,sunface,sunat.w*smoothstep(sunat.z+1.,sunat.z,disc));
 // Below a whisper of light the pixels stay off. The horizon keeps a breath of blue.
 c=max(vec3(0.),c-.022*deep)+deep*(1.-gone)*vec3(.012,.02,.062)*smoothstep(.6,.76,y);
 o=vec4(c+(hash(px)-.5)/255.*(1.-deep),1.);
}`],
 moon:[head+`in vec3 p;uniform vec4 place;uniform vec2 size;uniform vec2 turn;out vec3 at;out vec3 facing;
void main(){
 mat3 r=mat3(turn.y,0.,-turn.x,0.,1.,0.,turn.x,0.,turn.y);at=r*p;facing=p;
 float h=triplanar(at*.42,at).r;vec3 q=p*(1.+(h-.5)*.075);
 vec2 px=place.xy+vec2(q.x,-q.y)*place.z;gl_Position=vec4(px/size*2.-1.,-q.z*.1,1.);gl_Position.y*=-1.;
}`,head+tone+`in vec3 at;in vec3 facing;uniform vec4 place;uniform vec3 light;uniform vec2 turn;uniform float deep;out vec4 o;
float high(vec3 p){return triplanar(p*.42,normalize(p)).r;}
void main(){
 vec3 n=normalize(at),m=vec3(high(n+vec3(.02,0.,0.)),high(n+vec3(0.,.02,0.)),high(n+vec3(0.,0.,.02)))-high(n);
 vec3 slope=m-n*dot(m,n);mat3 back=transpose(mat3(turn.y,0.,-turn.x,0.,1.,0.,turn.x,0.,turn.y));
 vec3 bumped=normalize(back*(n-slope*7.));vec4 rock=triplanar(n*.42,n);
 float sun=dot(normalize(facing),light),shown=smoothstep(-.05,.2,sun),lit=shown*clamp(dot(bumped,light)*1.05+.1,0.,1.1);
 vec3 dust=linear(mix(vec3(1.,.95,.83),vec3(.62,.59,.63),rock.g*.85))*(.5+.75*rock.r)*(.9+.2*rock.a);
 vec3 c=film(dust*lit*1.25+dust*vec3(.05,.05,.11));
 float body=mix(mix(.45,.94,deep),1.,clamp(lit*1.6,0.,1.))*smoothstep(0.,.16,normalize(facing).z)*place.w;
 o=vec4(c*body,body);
}`],
 ground:[lit+`in vec2 p;uniform float casting;out vec3 at;void main(){float z=4.3-p.y*11.8;vec2 q=vec2(p.x*half_width(z),z);at=vec3(q.x,land(q),q.y);gl_Position=casting>.5?toLight*vec4(at,1.):view*vec4(at,1.);}`,
 lit+`in vec3 at;uniform vec3 soil,tip,haze;uniform float casting;out vec4 o;
void main(){
 if(casting>.5){o=vec4(1.);return;}
 float e=.05;vec3 n=normalize(vec3(land(at.xz-vec2(e,0.))-land(at.xz+vec2(e,0.)),2.*e,land(at.xz-vec2(0.,e))-land(at.xz+vec2(0.,e))));
 vec4 t=triplanar(at*.55,n),fine=triplanar(at*2.3,n);
 vec3 c=mix(soil,tip,.08+.34*t.b)*(.6+.4*fine.a+.25*fine.b);
 c=lightUp(c,normalize(n+vec3(fine.a-.5,0.,fine.b-.5)*.5),at,shadow(at,gl_FragCoord.xy),.9,0.);
 o=vec4(mix(c,haze,smoothstep(3.,-7.5,at.z)*.5),1.);
}`],
 grass:[lit+`in vec2 p;in vec4 spot;uniform float wide,casting;out float up;out vec2 look;out vec3 at;out vec3 n;
void main(){up=p.y;vec3 q=blade(spot,p.y);float side=mix(.7,1.,fract(spot.w*7.)),lean=fract(spot.w*31.)-.5;q.x+=p.x*wide*side*(1.-p.y*p.y*.92)*(.7+spot.z);
 look=vec2(spot.w,smoothstep(3.,-7.5,spot.y));at=q;n=normalize(vec3(p.x*.75+lean*.8,.55+.3*p.y,.62));gl_Position=casting>.5?toLight*vec4(q,1.):view*vec4(q,1.);}`,
 lit+`in float up;in vec2 look;in vec3 at;in vec3 n;uniform vec3 root,tip,haze;uniform float casting;out vec4 o;
void main(){if(casting>.5){o=vec4(1.);return;}
 vec3 c=mix(root,mix(tip,tip*vec3(.75,1.03,.8),fract(look.x*13.)),smoothstep(0.,1.05,up))*(.8+.36*fract(look.x*29.));
 c=lightUp(c,normalize(n),at,shadow(at,gl_FragCoord.xy),.55,.35+.65*up);o=vec4(mix(c,haze,look.y*.45),1.);}`],
 flower:[lit+`in vec2 p;in vec4 spot;uniform float casting;out vec2 uv;out vec2 look;out vec3 at;
void main(){uv=p;vec3 q=blade(spot,1.);float s=.06+.04*fract(spot.w*17.),a=gust(q.xz,spot.w)*.5;q.xy+=mat2(cos(a),sin(a),-sin(a),cos(a))*p*s;q.z+=.02;at=q;look=vec2(spot.w,smoothstep(3.,-7.5,spot.y));gl_Position=casting>.5?toLight*vec4(q,1.):view*vec4(q,1.);}`,
 lit+`in vec2 uv;in vec2 look;in vec3 at;uniform vec3 haze;uniform float casting;out vec4 o;
void main(){
 float r=length(uv),a=atan(uv.y,uv.x),edge=.66+.27*cos(a*5.+look.x*6.);if(r>edge)discard;
 if(casting>.5){o=vec4(1.);return;}
 float k=fract(look.x*11.);vec3 petal=k<.3?vec3(1.,.62,.75):k<.5?vec3(1.,.88,.50):k<.72?vec3(1.,.98,.97):k<.87?vec3(.74,.66,.98):vec3(1.,.70,.56);
 vec3 c=mix(petal*.82,petal,smoothstep(.15,.7,r));c=mix(vec3(.98,.70,.22),c,smoothstep(.2,.27,r));
 vec3 n=normalize(vec3(uv*.55*(1.-2.*step(r,.24)),1.));n=normalize(n+vec3(0.,.35,0.));
 o=vec4(mix(lightUp(linear(c),n,at,shadow(at,gl_FragCoord.xy),.6,.8),haze,look.y*.3),1.);
}`],
 // Ground-truth ambient occlusion: the open angle between two horizons in a few slices, weighted by the normal.
 gtao:[flatQuad,head+`in vec2 at;out vec4 o;uniform sampler2D depth;uniform vec2 lens,texel,reach;uniform float slices;
vec3 spot(vec2 uv){float z=textureLod(depth,uv,0.).r*2.-1.,d=reach.y/(reach.x+z);return vec3((uv*2.-1.)*lens*d,-d);}
float arc(float h,float n){return .25*(-cos(2.*h-n)+cos(n)+2.*h*sin(n));}
void main(){
 float raw=textureLod(depth,at,0.).r;if(raw>=1.){o=vec4(1.);return;}
 vec3 p=spot(at),l=spot(at-vec2(texel.x,0.)),r=spot(at+vec2(texel.x,0.)),d=spot(at-vec2(0.,texel.y)),u=spot(at+vec2(0.,texel.y));
 vec3 dx=abs(l.z-p.z)<abs(r.z-p.z)?p-l:r-p,dy=abs(d.z-p.z)<abs(u.z-p.z)?p-d:u-p,n=normalize(cross(dx,dy)),v=normalize(-p);
 float size=clamp(.42/(-p.z*lens.y)*.5,texel.y*4.,.3),noise=dither(gl_FragCoord.xy),off=dither(gl_FragCoord.yx+17.),sum=0.;
 for(float s=0.;s<slices;s++){
  float phi=(s+noise)*3.14159/slices;vec2 way=vec2(cos(phi),sin(phi));vec3 dir=vec3(way,0.),flatDir=dir-v*dot(dir,v),axis=normalize(cross(flatDir,v)),pn=n-axis*dot(n,axis);
  float len=length(pn),gamma=sign(dot(flatDir,pn))*acos(clamp(dot(pn,v)/max(len,1e-4),-1.,1.));vec2 horizon=vec2(-1.);
  for(int side=0;side<2;side++)for(float k=0.;k<4.;k++){
   vec2 uv=at+way*vec2(lens.y/lens.x,1.)*size*pow((k+.4+off*.6)/4.,1.6)*(side==0?-1.:1.);vec3 q=spot(clamp(uv,0.,1.))-p;float far=length(q),c=dot(q/max(far,1e-4),v);
   c=mix(-1.,c,clamp(1.6-far/.42*1.6,0.,1.));if(side==0)horizon.x=max(horizon.x,c);else horizon.y=max(horizon.y,c);
  }
  float h0=gamma+max(-acos(horizon.x)-gamma,-1.5708),h1=gamma+min(acos(horizon.y)-gamma,1.5708);sum+=len*(arc(h0,gamma)+arc(h1,gamma));
 }
 o=vec4(vec3(clamp(sum/slices,0.,1.)),1.);
}`],
 // R: lit air. G: how much of the light's path is blocked by something on the page.
 rays:[flatQuad,head+`in vec2 at;out vec4 o;uniform sampler2D mask,plants;uniform vec2 size,source;uniform float strip,steps,power,deep,wide;
float blocked(vec2 uv){float m=textureLod(mask,uv,0.).a;float y=1.-uv.y;if(y<strip)m=max(m,textureLod(plants,vec2(uv.x,y/strip),0.).a);return m;}
void main(){
 vec2 uv=vec2(at.x,1.-at.y),to=source-uv;float far=length(to*size),jitter=dither(gl_FragCoord.xy),open=0.,all=0.,weight=1.;
 // The moon is a round lamp, not a point: each step looks at another spot of it, so shadows get softer the further they fall.
 for(float i=0.;i<steps;i++){float a=(i+jitter)*2.4;vec2 lamp=to+vec2(cos(a),sin(a))*sqrt(fract(i*.618+jitter))*wide/size,q=uv+lamp*.96*(i+jitter)/steps;open+=weight*(1.-blocked(q));all+=weight;weight*=.975;}
 float clear=open/all;vec2 way=normalize(to*size+1e-4);
 // Streaks are read around a circle, so they have no beginning and no end.
 float beams=.5+1.*textureLod(map,way*.31+time*.004,0.).b*textureLod(map,way*.83+vec2(.4,-time*.006),0.).b*2.2;
 // On the black of the night the moon's light comes down in long, soft shafts with dark air between them.
 float fall=0.,air=far/length(size);
 for(float k=-2.;k<3.;k++){vec2 side=normalize(way+vec2(-way.y,way.x)*k*(.028+.07*air));fall+=textureLod(map,side*.29+time*.003,0.).b*(.45+1.1*textureLod(map,side*.78+vec2(.4,-time*.004),0.).b);}
 fall=smoothstep(.34,.80,fall*.2*1.15);
 // A glow of lit haze close to the moon, and broad shafts that thin out on their way down.
 float haze=.17*exp(-air/.13),shafts=(.03+1.3*fall)*exp(-air/.80)*smoothstep(-.03,.20,air)*mix(.5,1.,smoothstep(-.5,.5,way.y));
 beams=mix(beams,1.,deep);
 float reach=mix(exp(-air/.42),haze+shafts,deep),dust=.85+.3*textureLod(map,uv*vec2(1.6,.9)+time*.004,0.).b;
 // B: how much stands between here and the light, for the ground.
 o=vec4(clear*beams*reach*dust*power,(1.-clear)*exp(-far/(length(size)*.8)),(1.-clear)*exp(-far/(length(size)*1.3)),1.);
}`],
 finish:[flatQuad,head+tone+`in vec2 at;out vec4 o;uniform sampler2D plants,closed,depth,shafts;uniform vec3 beam;uniform vec2 texel;uniform float strip,occluded,veil,deep,pool,gone;
void main(){
 vec4 c=texture(plants,at);if(c.a<.004)discard;
 float open=1.;
 if(occluded>.5){float here=textureLod(depth,at,0.).r,w=0.;open=0.;
  for(int y=-1;y<=2;y++)for(int x=-1;x<=2;x++){vec2 q=at+(vec2(x,y)-.5)*texel;float near=exp(-abs(textureLod(depth,q,0.).r-here)*900.)+1e-3;open+=textureLod(closed,q,0.).r*near;w+=near;}
  open=pow(open/w,1.35);}
 vec3 base=c.rgb/c.a,bounce=max(vec3(open),((open*2.04-.33)*base-(4.79*open-.64))*base*0.+vec3(open)*(1.+.35*base*(1.-open)));
 vec3 lit=film(base*bounce);vec3 ray=texture(shafts,vec2(at.x,at.y*strip)).rgb;
 // By night the moon is the only lamp: what stands between it and the grass throws its shadow there, and the open patches shine.
 float clear=1.-smoothstep(.05,.42,ray.b),near=exp(-pow((at.x-pool)*1.7,2.));
 lit*=mix(1.,(.035+.44*clear)*(.3+1.*near)*(.5+.6*(1.-at.y)),deep);
 lit=lit*(1.-veil*ray.g*(1.-deep))+beam*ray.r*mix(.7,.35,deep);
 o=vec4(lit*c.a*(1.-gone),c.a);
}`]
}
const rgb=h=>[1,3,5].map(i=>parseInt(h.slice(i,i+2),16)/255)
const mix=(a,b,k)=>a.map((v,i)=>v+(b[i]-v)*k)
const bright=c=>c.map(v=>v**2.2)
const unitise=v=>{const n=Math.hypot(...v);return v.map(x=>x/n)}
const cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]]
// Garden colours for each phase: roots, tips, soil, and the colour and strength of the sun or moon.
export const greens={dawn:['#3f7d5c','#d6d98c','#6f9f76','#ffd2b0',2.2],day:['#2f8a52','#b4e678','#5fae66','#fff1cf',2.7],gold:['#5f7f3a','#ffd873','#8c9549','#ffb873',2.9],dusk:['#3f4c86','#a596dc','#56609c','#d9a4e0',.9],night:['#2a4a5e','#93bdb8','#38556a','#d3deff',.95]}
function sphere(rows,cols){
 const at=[],index=[]
 for(let j=0;j<=rows;j++)for(let i=0;i<=cols;i++){const a=Math.PI*j/rows,b=2*Math.PI*i/cols;at.push(Math.sin(a)*Math.cos(b),Math.cos(a),Math.sin(a)*Math.sin(b))}
 for(let j=0;j<rows;j++)for(let i=0;i<cols;i++){const a=j*(cols+1)+i,b=a+cols+1;index.push(a,a+1,b,b,a+1,b+1)}
 return [new Float32Array(at),new Uint16Array(index)]
}
function grid(cols,rows){
 const at=[],index=[]
 for(let j=0;j<=rows;j++)for(let i=0;i<=cols;i++)at.push(i/cols*2-1,(j/rows)**1.4)
 for(let j=0;j<rows;j++)for(let i=0;i<cols;i++){const a=j*(cols+1)+i,b=a+cols+1;index.push(a,a+1,b,b,a+1,b+1)}
 return [new Float32Array(at),new Uint16Array(index)]
}
/** Column-major projection × view for an eye looking slightly down the field. */
function camera(aspect,eye,pitch,fov){
 const f=1/Math.tan(fov/2),near=.1,far=40,c=Math.cos(pitch),s=Math.sin(pitch)
 const V=[1,0,0,0, 0,c,s,0, 0,-s,c,0, -eye[0],-(c*eye[1]-s*eye[2]),-(s*eye[1]+c*eye[2]),1]
 const P=[f/aspect,0,0,0, 0,f,0,0, 0,0,(far+near)/(near-far),-1, 0,0,2*far*near/(near-far),0],M=new Float32Array(16)
 for(let i=0;i<4;i++)for(let j=0;j<4;j++)for(let k=0;k<4;k++)M[i*4+j]+=P[k*4+j]*V[i*4+k]
 return M
}
/** Null where WebGL 2 is missing or would run on the processor. sky.mjs then paints a flat version. */
export function createScene(canvas,force){
 const gl=canvas.getContext('webgl2',{alpha:false,antialias:false,powerPreference:'low-power',failIfMajorPerformanceCaveat:!force})
 if(!gl)return null
 const maker=gl.getExtension('WEBGL_debug_renderer_info')
 if(!force&&maker&&/swiftshader|llvmpipe|software|basic render/i.test(gl.getParameter(maker.UNMASKED_RENDERER_WEBGL)))return null
 const hdr=!!gl.getExtension('EXT_color_buffer_float')||!!gl.getExtension('EXT_color_buffer_half_float'),built={}
 for(const [name,sources] of Object.entries(programs)){
  const program=gl.createProgram()
  sources.forEach((text,i)=>{const s=gl.createShader(i?gl.FRAGMENT_SHADER:gl.VERTEX_SHADER);gl.shaderSource(s,text);gl.compileShader(s);if(!gl.getShaderParameter(s,gl.COMPILE_STATUS)&&!gl.isContextLost())console.warn(name,gl.getShaderInfoLog(s));gl.attachShader(program,s)})
  // One vertex layout for all, so a mesh works for drawing and for casting shadows.
  gl.bindAttribLocation(program,0,'p');gl.bindAttribLocation(program,1,'spot');gl.linkProgram(program)
  if(!gl.getProgramParameter(program,gl.LINK_STATUS)){console.warn(name,gl.getProgramInfoLog(program));return null}
  const where={}
  built[name]={program,set:(k,v)=>{
   where[k]??=gl.getUniformLocation(program,k)
   if(typeof v==='number')gl.uniform1f(where[k],v);else if(v.length===16)gl.uniformMatrix4fv(where[k],false,v);else gl['uniform'+v.length+'fv'](where[k],v)
  },unit:(k,i)=>{where[k]??=gl.getUniformLocation(program,k);gl.uniform1i(where[k],i)}}
 }
 const texture=(filter,wrap)=>{const t=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,t);for(const [k,v] of [[gl.TEXTURE_MIN_FILTER,filter],[gl.TEXTURE_MAG_FILTER,filter],[gl.TEXTURE_WRAP_S,wrap],[gl.TEXTURE_WRAP_T,wrap]])gl.texParameteri(gl.TEXTURE_2D,k,v);return t}
 const map=texture(gl.LINEAR,gl.REPEAT);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,SIZE,SIZE,0,gl.RGBA,gl.UNSIGNED_BYTE,material())
 const around=texture(gl.LINEAR,gl.CLAMP_TO_EDGE);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR_MIPMAP_LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.REPEAT)
 const mask=texture(gl.LINEAR,gl.CLAMP_TO_EDGE);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,1,1,0,gl.RGBA,gl.UNSIGNED_BYTE,new Uint8Array(4))
 const target=(attachments)=>{const f=gl.createFramebuffer();gl.bindFramebuffer(gl.FRAMEBUFFER,f);for(const [point,t] of attachments)gl.framebufferTexture2D(gl.FRAMEBUFFER,point,gl.TEXTURE_2D,t,0);return f}
 const SW=2048,SH=1024,shade=texture(gl.NEAREST,gl.CLAMP_TO_EDGE)
 gl.texImage2D(gl.TEXTURE_2D,0,gl.DEPTH_COMPONENT24,SW,SH,0,gl.DEPTH_COMPONENT,gl.UNSIGNED_INT,null)
 const casting=target([[gl.DEPTH_ATTACHMENT,shade]]);gl.drawBuffers([gl.NONE]);gl.readBuffer(gl.NONE)
 // Pictures that follow the window's size.
 let made='',plants,depth,closed,shafts,garden,smooth,many,colourBuffer,depthBuffer,shut,air,W=0,H=0,GW=0,GH=0,RW=0,RH=0
 function resize(w,h,tall){
  const key=[w,h,tall].join();if(key===made)return
  made=key;W=w;H=h;GW=w;GH=tall;RW=Math.max(2,w>>2);RH=Math.max(2,h>>2)
  for(const t of [plants,depth,closed,shafts])if(t)gl.deleteTexture(t)
  for(const f of [garden,smooth,shut,air])if(f)gl.deleteFramebuffer(f)
  for(const b of [colourBuffer,depthBuffer])if(b)gl.deleteRenderbuffer(b)
  const kind=hdr?gl.RGBA16F:gl.RGBA8,type=hdr?gl.HALF_FLOAT:gl.UNSIGNED_BYTE
  plants=texture(gl.LINEAR,gl.CLAMP_TO_EDGE);gl.texImage2D(gl.TEXTURE_2D,0,kind,GW,GH,0,gl.RGBA,type,null)
  depth=texture(gl.NEAREST,gl.CLAMP_TO_EDGE);gl.texImage2D(gl.TEXTURE_2D,0,gl.DEPTH_COMPONENT24,GW,GH,0,gl.DEPTH_COMPONENT,gl.UNSIGNED_INT,null)
  closed=texture(gl.LINEAR,gl.CLAMP_TO_EDGE);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA8,GW>>1,GH>>1,0,gl.RGBA,gl.UNSIGNED_BYTE,null)
  shafts=texture(gl.LINEAR,gl.CLAMP_TO_EDGE);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA8,RW,RH,0,gl.RGBA,gl.UNSIGNED_BYTE,null)
  smooth=target([[gl.COLOR_ATTACHMENT0,plants],[gl.DEPTH_ATTACHMENT,depth]]);shut=target([[gl.COLOR_ATTACHMENT0,closed]]);air=target([[gl.COLOR_ATTACHMENT0,shafts]])
  many=Math.min(4,gl.getParameter(gl.MAX_SAMPLES));garden=gl.createFramebuffer();gl.bindFramebuffer(gl.FRAMEBUFFER,garden)
  const store=(format,point)=>{const b=gl.createRenderbuffer();gl.bindRenderbuffer(gl.RENDERBUFFER,b);gl.renderbufferStorageMultisample(gl.RENDERBUFFER,many,format,GW,GH);gl.framebufferRenderbuffer(gl.FRAMEBUFFER,point,gl.RENDERBUFFER,b);return b}
  colourBuffer=store(kind,gl.COLOR_ATTACHMENT0);depthBuffer=store(gl.DEPTH_COMPONENT24,gl.DEPTH_ATTACHMENT)
 }
 const buffer=(data,kind=gl.ARRAY_BUFFER)=>{gl.bindBuffer(kind,gl.createBuffer());gl.bufferData(kind,data,gl.STATIC_DRAW)}
 const attribute=(i,n,every=0)=>{gl.enableVertexAttribArray(i);gl.vertexAttribPointer(i,n,gl.FLOAT,false,0,0);gl.vertexAttribDivisor(i,every)}
 function mesh(data,n,index,spots){
  const vao=gl.createVertexArray();gl.bindVertexArray(vao)
  buffer(data);attribute(0,n)
  if(spots){buffer(spots);attribute(1,4,1)}
  if(index)buffer(index,gl.ELEMENT_ARRAY_BUFFER)
  gl.bindVertexArray(null)
  return {vao,count:index?.length||data.length/n}
 }
 // Where everything grows. Shuffled, so drawing fewer of them thins the field evenly.
 let seed=11
 const rnd=()=>(seed=(seed*16807)%2147483647)/2147483647,BLADES=11000,FLOWERS=230
 const spots=(count,tall,vary)=>{const a=new Float32Array(count*4);for(let i=0;i<count;i++)a.set([rnd()*2-1,3.7-rnd()**.72*9.6,tall+vary*rnd(),rnd()],i*4);return a}
 const quad=new Float32Array([-1,-1,1,-1,-1,1,1,1]),leaf=new Float32Array([-1,0,1,0,-1,.33,1,.33,-1,.66,1,.66,-1,1,1,1]),stems=spots(FLOWERS,.34,.26)
 const ball=sphere(72,112),floor=grid(110,34),shapes={quad:mesh(quad,2),moon:mesh(ball[0],3,ball[1]),ground:mesh(floor[0],2,floor[1]),grass:mesh(leaf,2,null,spots(BLADES,.17,.24)),stems:mesh(leaf,2,null,stems),flowers:mesh(quad,2,null,stems)}
 // 3 everything · 2 no ambient occlusion, simpler shadows · 1 fewer plants · 0 fewer still, no shadows or shafts
 let level=3,skyKey=''
 /** The hour's sky as a small picture all around, brighter than white where the light is. */
 function environment(top,middle,bottom,soil,light,lamp){
  const w=64,h=32,data=new Uint8Array(w*h*4)
  for(let y=0,i=0;y<h;y++)for(let x=0;x<w;x++,i+=4){
   const a=Math.PI*(y+.5)/h,b=((x+.5)/w-.5)*2*Math.PI,d=[Math.sin(a)*Math.sin(b),Math.cos(a),-Math.sin(a)*Math.cos(b)],up=d[1]
   let c=up<0?mix(bottom,soil.map(v=>v*.5),Math.min(1,-up*4)):up<.35?mix(bottom,middle,up/.35):mix(middle,top,(up-.35)/.65)
   const near=Math.max(0,d[0]*light[0]+d[1]*light[1]+d[2]*light[2]);c=c.map((v,k)=>v+lamp[k]*(near**48*2.2+near**6*.12))
   data.set([...c.map(v=>Math.min(255,Math.sqrt(v/8)*255)),255],i)
  }
  gl.activeTexture(gl.TEXTURE0+1);gl.bindTexture(gl.TEXTURE_2D,around);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,w,h,0,gl.RGBA,gl.UNSIGNED_BYTE,data);gl.generateMipmap(gl.TEXTURE_2D)
 }
 const bind=(i,t)=>{gl.activeTexture(gl.TEXTURE0+i);gl.bindTexture(gl.TEXTURE_2D,t)}
 return {
  /** Draws less from now on. False once there is nothing left to save. */
  lighter(){if(!level)return false;level--;return true},
  get level(){return level},
  /** What is on the page right now, as a small see-through picture. */
  occluders(picture){bind(2,mask);gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,picture);gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,false)},
  draw({w,h,dpr,ms,on,phases,colours,phase,faces,sun,moon,shape,unit,day,deep=0,gone=0}){
   const time=ms/1000,pw=Math.round(w*dpr),ph=Math.round(h*dpr),tall=Math.min(h*.34,230),strip=tall/h
   if(canvas.width!==pw||canvas.height!==ph){canvas.width=pw;canvas.height=ph}
   resize(pw,ph,Math.max(8,Math.round(tall*dpr)))
   const blend=pick=>phases.reduce((c,p,i)=>on[i]>.003?mix(c,pick(p),on[i]):c,pick('night'))
   const sky=k=>blend(p=>rgb(colours[p][k])),dark=1-Math.max(on[0],on[1],on[2]),nightish=on[0]+on[1]+on[2]+on[3]===0?1:on[4]
   const use=(name,values,units={})=>{const b=built[name];gl.useProgram(b.program);b.unit('map',0);for(const [k,i] of Object.entries(units))b.unit(k,i);for(const [k,v] of Object.entries(values))b.set(k,v);return b.set}
   const fill=()=>{gl.bindVertexArray(shapes.quad.vao);gl.drawArrays(gl.TRIANGLE_STRIP,0,4)}
   // Towards ten the sky goes out: on an OLED screen those pixels are off.
   const black=(c,to)=>mix(c,rgb(to),deep),top=black(sky('top'),'#000000'),middle=black(sky('middle'),'#000000'),bottom=black(sky('bottom'),'#000000'),lunar=dark>.5&&moon.alpha>.01,from=lunar?moon:sun,high=Math.max(0,(240-from.y*390)/206)
   // The light stands ahead of us in the sky, so blades glow through and shadows fall towards the viewer.
   const light=unitise([(from.x-.5)*2.1,.42+.75*high,-.62]),strength=blend(p=>[greens[p][4]])[0]*(lunar?.35+.9*shape.lit:1)*(from.alpha<.01?.35:1),lamp=bright(blend(p=>rgb(greens[p][3]))).map(v=>v*strength)
   const green=i=>bright(blend(p=>rgb(greens[p][i]))),soil=green(2),key=[phase,deep.toFixed(2),Math.round(from.x*60),shape.lit.toFixed(2),Math.round(on.reduce((a,v,i)=>a+v*(i+1)*9,0))].join()
   bind(0,map)
   if(key!==skyKey){skyKey=key;environment(bright(top),bright(middle),bright(bottom),soil,light,lamp)}
   bind(1,around)
   const aspect=w/tall,fov=.62,eye=[0,1.05,5.6],lens=[Math.tan(fov/2)*aspect,Math.tan(fov/2)]
   // The light's own view of the near field.
   const right=unitise(cross([0,0,1],light)),up=cross(light,right),centre=[0,.1,.4],reach=[Math.min(12,lens[0]*6.6),5.4,7],axes=[right,up,light.map(v=>-v)],cast=new Float32Array(16)
   axes.forEach((axis,r)=>{for(let c=0;c<3;c++)cast[c*4+r]=axis[c]/reach[r];cast[12+r]=-(axis[0]*centre[0]+axis[1]*centre[1]+axis[2]*centre[2])/reach[r]});cast[15]=1
   const soft=level>2?2:level>0?1:0,share=Math.min(1,w/1300)*[.35,.6,1,1][level],blades=Math.round(BLADES*Math.max(.1,share)),blooms=Math.round(FLOWERS*Math.max(.2,share))
   const common={view:camera(aspect,eye,.115,fov),eye,lens,time,toLight:cast,light,lamp,soft,haze:bright(bottom)},lights={around:1,shade:3}
   const plantsPass=casts=>{
    use('ground',{...common,soil,tip:green(1),casting:casts},casts?{around:1,shade:4}:lights);gl.bindVertexArray(shapes.ground.vao);if(!casts)gl.drawElements(gl.TRIANGLES,shapes.ground.count,gl.UNSIGNED_SHORT,0)
    const set=use('grass',{...common,root:green(0),tip:green(1),wide:.017,casting:casts},casts?{around:1,shade:4}:lights);gl.bindVertexArray(shapes.grass.vao);gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,8,blades)
    set('wide',.011);gl.bindVertexArray(shapes.stems.vao);gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,8,blooms)
    use('flower',{...common,casting:casts},casts?{around:1,shade:4}:lights);gl.bindVertexArray(shapes.flowers.vao);gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,4,blooms)
   }
   gl.disable(gl.BLEND);gl.disable(gl.CULL_FACE);gl.enable(gl.DEPTH_TEST);gl.depthMask(true);gl.clearDepth(1)
   bind(3,null);bind(4,mask)
   if(soft){gl.bindFramebuffer(gl.FRAMEBUFFER,casting);gl.viewport(0,0,SW,SH);gl.clear(gl.DEPTH_BUFFER_BIT);plantsPass(1)}
   bind(3,shade)
   gl.bindFramebuffer(gl.FRAMEBUFFER,garden);gl.viewport(0,0,GW,GH);gl.clearColor(0,0,0,0);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);plantsPass(0)
   gl.bindFramebuffer(gl.READ_FRAMEBUFFER,garden);gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER,smooth);gl.blitFramebuffer(0,0,GW,GH,0,0,GW,GH,gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT,gl.NEAREST)
   gl.disable(gl.DEPTH_TEST)
   if(level>2){
    const near=.1,far=40;bind(5,depth);gl.bindFramebuffer(gl.FRAMEBUFFER,shut);gl.viewport(0,0,GW>>1,GH>>1)
    use('gtao',{lens,texel:[1/GW,1/GH],reach:[(far+near)/(near-far),2*far*near/(near-far)],slices:3},{depth:5});fill()
   }
   const origin=[from.x,from.y*390*unit/h],beam=blend(p=>rgb(({dawn:'#fff0dc',day:'#ffffff',gold:'#fff0c4',dusk:'#ffd9ec',night:'#cfd8ff'})[p])),power=from.alpha*(1-gone)*(lunar?(.05+.2*shape.lit)*(1-deep)+(.22+.38*Math.sqrt(shape.lit))*deep:({dawn:.2,day:.17,gold:.24,dusk:.18,night:.1})[phase]),veil=from.alpha*(lunar?.1+.34*shape.lit:.2)
   bind(6,plants);gl.bindFramebuffer(gl.FRAMEBUFFER,air);gl.viewport(0,0,RW,RH)
   if(level){use('rays',{size:[w,h],source:origin,strip,steps:level>2?40:22,power,time,deep,wide:58*unit*deep},{mask:2,plants:6});bind(2,mask);fill()}else{gl.clearColor(0,0,0,1);gl.clear(gl.COLOR_BUFFER_BIT)}
   gl.bindFramebuffer(gl.FRAMEBUFFER,null);gl.viewport(0,0,W,H);bind(7,shafts)
   const glow=faces[phase][1]
   use('sky',{top,middle,bottom,beam,veil,sunface:rgb(faces[phase][0]),sunglow:[...rgb(glow),parseInt(glow.slice(7),16)/255],size:[w,h],time,unit,deep,gone,starry:dark*(.3+.45*nightish),
    sunat:[sun.x*w,sun.y*390*unit,36*unit,sun.alpha],moonat:[moon.x*w,moon.y*390*unit,34*unit,moon.alpha*(1-gone)*(.25+.75*shape.lit)]},{shafts:7});fill()
   gl.enable(gl.BLEND);gl.blendFunc(gl.ONE,gl.ONE_MINUS_SRC_ALPHA)
   if(moon.alpha*(1-gone)>.01){
    // Tonight's phase: the light circles the moon once a month. New moon: from behind. Full: from the front.
    const angle=2*Math.PI*shape.age/29.530588853,rock=.35+.12*Math.sin(day/4.35)
    gl.enable(gl.CULL_FACE);gl.cullFace(gl.BACK)
    use('moon',{place:[moon.x*w,moon.y*390*unit,34*unit,moon.alpha*(1-gone)],size:[w,h],light:unitise([Math.sin(angle),.12,-Math.cos(angle)]),turn:[Math.sin(rock),Math.cos(rock)],time,deep})
    gl.bindVertexArray(shapes.moon.vao);gl.drawElements(gl.TRIANGLES,shapes.moon.count,gl.UNSIGNED_SHORT,0);gl.disable(gl.CULL_FACE)
   }
   bind(4,closed);bind(5,depth);gl.viewport(0,0,GW,GH)
   use('finish',{beam,strip,veil,deep,gone,pool:from.x,occluded:level>2?1:0,texel:[2/GW,2/GH]},{plants:6,closed:4,depth:5,shafts:7});fill();gl.bindVertexArray(null)
  }
 }
}
