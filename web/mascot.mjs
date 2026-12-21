// A single indexed sphere mesh makes Whity out of little pieces of clay.
export function mascot(canvas,backup){
 const gl=canvas.getContext('webgl',{alpha:true,antialias:true})
 if(!gl)return
 const program=gl.createProgram()
 function shader(type,src){
  const s=gl.createShader(type);gl.shaderSource(s,src);gl.compileShader(s)
  if(!gl.getShaderParameter(s,gl.COMPILE_STATUS))throw Error('WebGL unavailable')
  gl.attachShader(program,s)
 }
 shader(gl.VERTEX_SHADER,`
 attribute vec3 p; uniform vec3 size, pos; uniform float roll, taper; varying vec3 local;
 uniform mat3 rotation; varying vec3 normal; varying float height;
 void main(){
  float a=cos(roll),b=sin(roll);
  mat3 z=mat3(a,b,0.,-b,a,0.,0.,0.,1.);
  local=p;
  vec3 q=p;
  q.xz*=1.-taper*p.y;
  vec3 point=rotation*(z*(size*q)+pos);
  normal=normalize(rotation*z*((p+vec3(0.,taper*(1.-p.y*p.y),0.))/size));
  height=point.y;
  gl_Position=vec4(point*vec3(0.76,0.95,-0.45),1.);
 }`)
 shader(gl.FRAGMENT_SHADER,`
 precision mediump float; varying vec3 normal; varying float height;
 uniform vec3 color; uniform float shine, coat; varying vec3 local;
 void main(){
  vec3 n=normalize(normal);
  vec3 light=normalize(vec3(-.55,.85,.75));
  float diffuse=clamp(.42+.58*dot(n,light),0.,1.);
  vec3 shade=mix(vec3(.74,.61,.65),vec3(1.06,1.04,1.01),sqrt(diffuse));
  float sheen=pow(max(0.,dot(n,normalize(light+vec3(0.,0.,1.)))),36.);
  float edge=pow(1.-max(0.,n.z),3.);
  vec3 tone=color;
  if(coat>.5){
   vec2 cheek=vec2(abs(local.x),local.y);
   float brow=length((cheek-vec2(.51,.20))*vec2(1.6,1.32));
   float mask=1.-smoothstep(.26,.64,brow);
   float blaze=smoothstep(.04,.24,cheek.x+local.y*.05);
   tone=mix(tone,vec3(.90,.66,.40),blaze*(.66*mask+.18));
   tone=mix(tone,vec3(.53,.30,.18),.7*(1.-smoothstep(.12,.29,brow)));
  }
  vec3 rgb=tone*shade+vec3(.12,.1,.09)*edge+shine*sheen;
  gl_FragColor=vec4(rgb,1.);
 }`)
 gl.linkProgram(program);if(!gl.getProgramParameter(program,gl.LINK_STATUS))return
 gl.useProgram(program)
 const points=[],indices=[],steps=32
 for(let i=0;i<=steps/2;i++){
  const a=Math.PI*2*i/steps
  for(let j=0;j<=steps;j++){
   const b=Math.PI*2*j/steps
   points.push(Math.sin(a)*Math.cos(b),Math.cos(a),Math.sin(a)*Math.sin(b))
   if(i&&j){const k=i*(steps+1)+j;indices.push(k,k-1,k-steps-1,k-1,k-steps-2,k-steps-1)}
  }
 }
 const buffer=(type,data)=>{gl.bindBuffer(type,gl.createBuffer());gl.bufferData(type,data,gl.STATIC_DRAW)}
 buffer(gl.ARRAY_BUFFER,new Float32Array(points));buffer(gl.ELEMENT_ARRAY_BUFFER,new Uint16Array(indices))
 const attr=gl.getAttribLocation(program,'p')
 gl.vertexAttribPointer(attr,3,gl.FLOAT,false,0,0);gl.enableVertexAttribArray(attr)
 gl.enable(gl.DEPTH_TEST)
 const [pos,size,color,roll,shine,rotation,taper,coat]=['pos','size','color','roll','shine','rotation','taper','coat'].map(s=>gl.getUniformLocation(program,s))
 const milk=[1,.982,.94],cream=[1,.90,.80],pink=[.94,.54,.46],ink=[.20,.137,.15],red=[.91,.28,.30],gold=[1,.77,.24]
 const honey=[.86,.54,.29],tan=[.99,.82,.58],brown=[.36,.20,.17],nose=[.59,.33,.32]
 function ball(c,x,y,z,w,h,d,r=0,s=.03,shape=0,fur=0){
  gl.uniform1f(taper,shape);gl.uniform1f(coat,fur)
  gl.uniform3fv(color,c);gl.uniform3f(pos,x,y,z);gl.uniform3f(size,w,h,d)
  gl.uniform1f(roll,r);gl.uniform1f(shine,s);gl.drawElements(gl.TRIANGLES,indices.length,gl.UNSIGNED_SHORT,0)
 }
 function turn(x,y){
  const c=Math.cos(x),s=Math.sin(x),a=Math.cos(y),b=Math.sin(y)
  gl.uniformMatrix3fv(rotation,false,[c,0,-s,s*b,a,c*b,s*a,-b,c*a])
 }
 let x=-.18,y=.04,tx=.065,ty=.03,frame=0,active=true
 const reduce=matchMedia('(prefers-reduced-motion: reduce)')
 function render(){
  frame=0
  if(!active||gl.isContextLost())return
  x+=(tx-x)*.12;y+=(ty-y)*.12
  gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT)
  turn(x*.3,0)
  ball(cream,0,-.53,0,.455,.445,.38)
  ball(milk,0,-.55,.16,.392,.375,.29)
  ball(red,0,-.336,.04,.454,.108,.41)
  ball(gold,0,-.455,.449,.095,.095,.045,0,.26)
  for(const i of [-1,1]){
   ball(tan,i*.415,-.762,.13,.196,.19,.225)
   ball(cream,i*.25,-.657,.30,.142,.286,.14,i*.08)
   ball(milk,i*.25,-.838,.40,.169,.127,.175)
   for(let j=-1;j<2;j++)ball(milk,i*.25+j*.083,-.876,.505,.058,.067,.083)
  }
  turn(x,y)
  // Broad ear bases, pointed tips and a warm inner fold.
  for(const i of [-1,1]){
   ball(honey,i*.704,.572,-.075,.265,.562,.162,-i*.86,.02,.59)
   ball(tan,i*.699,.568,-.034,.246,.547,.155,-i*.86,.02,.63)
   ball(pink,i*.758,.614,.04,.181,.436,.12,-i*.86,.01,.65)
   ball(honey,i*.735,.36,.079,.064,.238,.064,-i*.87)
  }
  ball(milk,0,.245,0,.644,.624,.554,0,.02,0,1)
  for(const i of [-1,1]){
   ball(brown,i*.274,.346,.494,.103,.112,.047,i*.08)
   ball(ink,i*.274,.348,.52,.083,.093,.052,i*.08,.24)
   ball(milk,i*.274-.025,.383,.569,.023,.023,.009)
   ball(cream,i*.274+.027,.328,.572,.009,.009,.006)
   ball(cream,i*.19,.045,.44,.22,.213,.143)
  }
  ball(ink,0,-.06,.541,.214,.132,.068)
  ball([.94,.38,.41],0,-.144,.616,.116,.105,.05)
  ball([.76,.27,.32],0,-.112,.663,.006,.061,.004)
  for(const i of [-1,1]){
   ball(milk,i*.095,.052,.562,.181,.144,.132)
   for(let j=0;j<3;j++)ball([.62,.43,.34],i*(.154+j*.031),.015+(j%2)*.045,.686-j*.013,.009,.009,.008)
  }
  ball(cream,0,.188,.51,.166,.194,.155)
  ball(brown,0,.136,.685,.16,.117,.074,0,.03,-.21)
  ball(nose,0,.143,.703,.149,.102,.081,0,.16,-.22)
  for(const i of [-1,1])ball(ink,i*.078,.128,.772,.038,.033,.018,i*.58)
  ball(brown,0,.074,.753,.008,.052,.013)
  backup.hidden=true
  if(Math.abs(tx-x)+Math.abs(ty-y)>.001&&!reduce.matches)frame=requestAnimationFrame(render)
 }
 const animate=()=>{if(!frame&&active)frame=requestAnimationFrame(render)}
 new IntersectionObserver(entries=>{active=entries[0].isIntersecting;if(active)animate()}).observe(canvas)
 canvas.addEventListener('webglcontextlost',()=>{backup.hidden=false;canvas.hidden=true})
 document.addEventListener('pointermove',e=>{
  if(!active||reduce.matches)return
  tx=(e.clientX/innerWidth-.4)*.82;ty=(e.clientY/innerHeight-.55)*.40;animate()
 },{passive:true})
 if(reduce.matches){x=tx;y=ty}
 animate()
}
