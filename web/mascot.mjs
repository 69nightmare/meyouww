// Build the clay model once. Only two rotation matrices change with the pointer.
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
 attribute vec3 point, norm, tint;
 attribute float gloss;
 uniform mat3 rotation;
 varying vec3 rgb;
 void main(){
  vec3 n=rotation*norm;
  vec3 light=normalize(vec3(-.55,.85,.75));
  float diffuse=clamp(.42+.58*dot(n,light),0.,1.);
  vec3 shade=mix(vec3(.74,.61,.65),vec3(1.06,1.04,1.01),sqrt(diffuse));
  float sheen=pow(max(0.,dot(n,normalize(light+vec3(0.,0.,1.)))),36.);
  float edge=pow(max(0.,1.-max(0.,n.z)),3.);
  rgb=tint*shade+vec3(.12,.1,.09)*edge+gloss*sheen;
  gl_Position=vec4((rotation*point)*vec3(0.76,0.95,-0.45),1.);
 }`)
 shader(gl.FRAGMENT_SHADER,`
 precision mediump float;
 varying vec3 rgb;
 void main(){gl_FragColor=vec4(rgb,1.);}
 `)
 gl.linkProgram(program);if(!gl.getProgramParameter(program,gl.LINK_STATUS))return
 gl.useProgram(program)
 const points=[],indices=[]
 const rotation=gl.getUniformLocation(program,'rotation')
 const milk=[1,.982,.94],cream=[1,.90,.80],pink=[.94,.54,.46],ink=[.20,.137,.15],red=[.91,.28,.30],gold=[1,.77,.24]
 const honey=[.86,.54,.29],tan=[.99,.82,.58],brown=[.36,.20,.17],nose=[.59,.33,.32]
 function smooth(a,b,n){
  const t=Math.max(0,Math.min(1,(n-a)/(b-a)))
  return t*t*(3-2*t)
 }
 function coat(c,x,y){
  const brow=Math.hypot((Math.abs(x)-.51)*1.6,(y-.2)*1.32)
  const tan=smooth(.04,.24,Math.abs(x)+y*.05)*(.66*(1-smooth(.26,.64,brow))+.18)
  const patch=.7*(1-smooth(.12,.29,brow))
  return c.map((value,i)=>(value*(1-tan)+[.90,.66,.40][i]*tan)*(1-patch)+[.53,.30,.18][i]*patch)
 }
 function ball(c,x,y,z,w,h,d,r=0,s=.03,shape=0,fur=0){
  const radius=Math.max(w,h,d)
  const steps=fur?40:radius>.25?24:radius>.095?16:12
  const ca=Math.cos(r),sa=Math.sin(r)
  for(let i=0;i<=steps/2;i++){
   const a=Math.PI*2*i/steps,v=Math.cos(a)
   for(let j=0;j<=steps;j++){
    const b=Math.PI*2*j/steps,u=Math.sin(a)*Math.cos(b),t=Math.sin(a)*Math.sin(b)
    const px=u*w*(1-shape*v),py=v*h
    const nx=u/w,ny=(v+shape*(1-v*v))/h,nz=t/d,n=Math.hypot(nx,ny,nz)
    const k=points.length/10
    points.push(x+px*ca-py*sa,y+py*ca+px*sa,z+t*d*(1-shape*v),
     (nx*ca-ny*sa)/n,(ny*ca+nx*sa)/n,nz/n,...(fur?coat(c,u,v):c),s)
    if(i&&j)indices.push(k,k-1,k-steps-1,k-1,k-steps-2,k-steps-1)
   }
  }
 }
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
 const body=indices.length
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
 const buffer=(type,data)=>{gl.bindBuffer(type,gl.createBuffer());gl.bufferData(type,data,gl.STATIC_DRAW)}
 buffer(gl.ARRAY_BUFFER,new Float32Array(points));buffer(gl.ELEMENT_ARRAY_BUFFER,new Uint16Array(indices))
 for(const [name,offset] of [['point',0],['norm',12],['tint',24],['gloss',36]]){
  const attr=gl.getAttribLocation(program,name)
  gl.vertexAttribPointer(attr,name==='gloss'?1:3,gl.FLOAT,false,40,offset);gl.enableVertexAttribArray(attr)
 }
 gl.enable(gl.DEPTH_TEST);gl.enable(gl.CULL_FACE)
 function turn(x,y){
  const c=Math.cos(x),s=Math.sin(x),a=Math.cos(y),b=Math.sin(y)
  gl.uniformMatrix3fv(rotation,false,[c,0,-s,s*b,a,c*b,s*a,-b,c*a])
 }
 let x=-.18,y=.04,tx=.065,ty=.03,frame=0,active=true
 const reduce=matchMedia('(prefers-reduced-motion: reduce)')
 let previous=0,lag=0,light=false
 function render(time){
  frame=0
  if(!active||gl.isContextLost())return
  const elapsed=previous?Math.min(time-previous,64):16.67
  const alpha=reduce.matches?1:1-Math.exp(-elapsed/114)
  x+=(tx-x)*alpha;y+=(ty-y)*alpha
  const moving=Math.abs(tx-x)+Math.abs(ty-y)>.001&&!reduce.matches
  if(moving&&previous&&!light)lag=Math.max(0,lag+(elapsed>23?1:-1))
  if(lag>=5)light=true
  const width=light&&moving?280:560
  if(canvas.width!==width){
   canvas.width=width;canvas.height=width*45/56
   gl.viewport(0,0,canvas.width,canvas.height)
  }
  gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT)
  turn(x*.3,0)
  gl.drawElements(gl.TRIANGLES,body,gl.UNSIGNED_SHORT,0)
  turn(x,y)
  gl.drawElements(gl.TRIANGLES,indices.length-body,gl.UNSIGNED_SHORT,body*2)
  backup.hidden=true
  previous=moving?time:0
  if(moving)frame=requestAnimationFrame(render)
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
