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
 attribute vec3 p; uniform vec3 size, pos; uniform float roll;
 uniform mat3 rotation; varying vec3 normal; varying float height;
 void main(){
  float a=cos(roll),b=sin(roll);
  mat3 z=mat3(a,b,0.,-b,a,0.,0.,0.,1.);
  vec3 point=rotation*(z*(size*p)+pos);
  normal=normalize(rotation*z*(p/size));
  height=point.y;
  gl_Position=vec4(point*vec3(0.76,0.95,-0.45),1.);
 }`)
 shader(gl.FRAGMENT_SHADER,`
 precision mediump float; varying vec3 normal; varying float height;
 uniform vec3 color; uniform float shine;
 void main(){
  vec3 n=normalize(normal);
  vec3 light=normalize(vec3(-.55,.85,.75));
  float diffuse=clamp(.42+.58*dot(n,light),0.,1.);
  vec3 shade=mix(vec3(.74,.61,.65),vec3(1.06,1.04,1.01),sqrt(diffuse));
  float sheen=pow(max(0.,dot(n,normalize(light+vec3(0.,0.,1.)))),36.);
  float edge=pow(1.-max(0.,n.z),3.);
  vec3 rgb=color*shade+vec3(.12,.1,.09)*edge+shine*sheen;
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
 const [pos,size,color,roll,shine,rotation]=['pos','size','color','roll','shine','rotation'].map(s=>gl.getUniformLocation(program,s))
 const milk=[1,.982,.94],cream=[1,.90,.80],pink=[1,.62,.59],ink=[.20,.137,.15],red=[.91,.28,.30],gold=[1,.77,.24]
 function ball(c,x,y,z,w,h,d,r=0,s=.03){
  gl.uniform3fv(color,c);gl.uniform3f(pos,x,y,z);gl.uniform3f(size,w,h,d)
  gl.uniform1f(roll,r);gl.uniform1f(shine,s);gl.drawElements(gl.TRIANGLES,indices.length,gl.UNSIGNED_SHORT,0)
 }
 function turn(x,y){
  const c=Math.cos(x),s=Math.sin(x),a=Math.cos(y),b=Math.sin(y)
  gl.uniformMatrix3fv(rotation,false,[c,0,-s,s*b,a,c*b,s*a,-b,c*a])
 }
 let x=-.24,y=.04,tx=.08,ty=-.04,frame=0,active=true
 const reduce=matchMedia('(prefers-reduced-motion: reduce)')
 function render(){
  frame=0
  if(!active||gl.isContextLost())return
  x+=(tx-x)*.12;y+=(ty-y)*.12
  gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT)
  turn(x*.3,0)
  ball(milk,0,-.53,0,.46,.47,.38)
  ball(red,0,-.29,.04,.46,.125,.4)
  ball(gold,0,-.415,.419,.115,.115,.045,0,.32)
  for(const i of [-1,1]){
   ball(cream,i*.41,-.77,.19,.217,.206,.215)
   ball(milk,i*.254,-.58,.35,.155,.245,.17,i*.21)
  }
  turn(x,y)
  for(const i of [-1,1]){
   ball(cream,i*.726,.275,-.032,.221,.431,.19,i*.42)
   ball(pink,i*.76,.228,.042,.157,.326,.145,i*.42)
  }
  ball(milk,0,.27,0,.78,.632,.55)
  for(const i of [-1,1]){
   ball(pink,i*.459,.128,.428,.118,.058,.036,0)
   ball(ink,i*.29,.333,.513,.067,.093,.051,0,.26)
   ball(milk,i*.29-.017,.369,.555,.018,.019,.012)
  }
  ball(ink,0,.079,.54,.116,.109,.032)
  ball(red,0,.023,.565,.075,.07,.022)
  for(const i of [-1,1])ball(milk,i*.082,.165,.534,.136,.098,.085)
  ball(ink,0,.232,.629,.089,.061,.046,0,.2)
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
 if(reduce.matches)x=tx
 animate()
}
