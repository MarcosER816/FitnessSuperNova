/* ---------- WebGL ---------- */
const cv=$('#gl'),gl=cv.getContext('webgl2',{antialias:true,premultipliedAlpha:true,alpha:true,powerPreference:'high-performance'});
if(!gl){$('#load').innerHTML='<div><b>WebGL 2 is not available</b>This figure needs a browser with WebGL 2.</div>';throw new Error('no webgl2')}
const GLH='#version 300 es\nprecision highp float;precision highp int;precision highp sampler2D;precision highp sampler2DArray;\n',SRC=[];const program=(vs,fs,tf)=>{const p=gl.createProgram();SRC.push({vs,fs,tf:tf||null});for(const[t,s]of[[gl.VERTEX_SHADER,vs],[gl.FRAGMENT_SHADER,fs]]){const sh=gl.createShader(t);gl.shaderSource(sh,GLH+s);gl.compileShader(sh);
    if(!gl.getShaderParameter(sh,gl.COMPILE_STATUS))throw new Error(gl.getShaderInfoLog(sh));gl.attachShader(p,sh)}
  if(tf)gl.transformFeedbackVaryings(p,tf,gl.INTERLEAVED_ATTRIBS);gl.linkProgram(p);if(!gl.getProgramParameter(p,gl.LINK_STATUS))throw new Error(gl.getProgramInfoLog(p));
  const u={},n=gl.getProgramParameter(p,gl.ACTIVE_UNIFORMS);for(let i=0;i<n;i++){const a=gl.getActiveUniform(p,i);u[a.name.replace('[0]','')]=gl.getUniformLocation(p,a.name)}return{p,u,src:SRC[SRC.length-1]}};
// data textures: 1 bones, 2 fiber grid, 3 fixed muscle parameters, 4 live muscle values
const dataTex=(unit,w,h)=>{const t=gl.createTexture();gl.activeTexture(gl.TEXTURE0+unit);gl.bindTexture(gl.TEXTURE_2D,t);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA32F,w,h,0,gl.RGBA,gl.FLOAT,null);for(const k of[gl.TEXTURE_MIN_FILTER,gl.TEXTURE_MAG_FILTER])gl.texParameteri(gl.TEXTURE_2D,k,gl.NEAREST);for(const k of[gl.TEXTURE_WRAP_S,gl.TEXTURE_WRAP_T])gl.texParameteri(gl.TEXTURE_2D,k,gl.CLAMP_TO_EDGE);return{t,unit,w,h}};
const fillTex=(T,a)=>{gl.activeTexture(gl.TEXTURE0+T.unit);gl.bindTexture(gl.TEXTURE_2D,T.t);gl.texSubImage2D(gl.TEXTURE_2D,0,0,0,T.w,T.h,gl.RGBA,gl.FLOAT,a)};
const tB=dataTex(1,3,NB),tG=dataTex(2,GW,NR),PW=8,tP=dataTex(3,PW,NR),tD=dataTex(4,2,NR);

// one muscle surface point from its fiber grid. u runs along the fibers, ang goes round the cross-section
const SURF=`
uniform sampler2D uG,uPar,uDyn;
vec4 gp(int r,int i,int j){return texelFetch(uG,ivec2(clamp(j,0,${NV-1})*${NU}+clamp(i,0,${NU-1}),r),0);}
vec4 cw(float t){float a=t*t,b=a*t;return vec4(-.5*b+a-.5*t,1.5*b-2.5*a+1.,-1.5*b+2.*a+.5*t,.5*b-.5*a);}
vec4 dw(float t){float a=t*t;return vec4(-1.5*a+2.*t-.5,4.5*a-5.*t,-4.5*a+4.*t+.5,1.5*a-t);}
float sp(float x,float p){return sign(x)*pow(abs(x)+1e-6,p);}
// large relief: bundles, tendinous bands, the groove between two heads
float relief(vec4 p0,vec4 p1,vec4 bands,float u,float v){float m=1.;
  if(p0.w>.5){float g=pow(1.-abs(sin(3.14159*p0.w*v)),2.5),e=p1.y>0.?1.-smoothstep(p1.y*.35,p1.y,u):p1.y<0.?smoothstep(-.1,.85,u):smoothstep(.0,.15,u)*smoothstep(1.,.8,u);m*=1.-p1.x*g*e;}
  if(p0.z>0.)m*=1.-p0.z*exp(-pow((v-.5)*9.,2.))*smoothstep(.02,.2,u)*smoothstep(.8,.4,u);
  for(int i=0;i<4;i++)if(bands[i]>0.){float d=(u-bands[i]-.012*sin(v*9.+float(i)*2.))/.017;m*=1.-.5*exp(-d*d);}
  return m;}
void muscle(int r,float u,float ang,out vec3 P,out vec3 N,out vec3 T,out float td,out float xm,out float ym){
  vec4 p0=texelFetch(uPar,ivec2(0,r),0),p1=texelFetch(uPar,ivec2(1,r),0),p2=texelFetch(uPar,ivec2(2,r),0),bands=texelFetch(uPar,ivec2(3,r),0),ta=texelFetch(uPar,ivec2(4,r),0),tb=texelFetch(uPar,ivec2(5,r),0),p6=texelFetch(uPar,ivec2(6,r),0);
  float c=cos(ang),s=sin(ang),e=2./p0.x,X=sp(c,e),Y=sp(s,e),v=.5+.5*X;
  float fu=clamp(u,0.,1.)*${(NU-1).toFixed(1)},fv=clamp(v,0.,1.)*${(NV-1).toFixed(1)};int i=min(int(fu),${NU-2}),j=min(int(fv),${NV-2});vec4 wu=cw(fu-float(i)),wv=cw(fv-float(j)),du=dw(fu-float(i)),dv=dw(fv-float(j));
  vec4 A=vec4(0.),U=vec4(0.),V=vec4(0.);for(int b=0;b<4;b++){vec4 R=vec4(0.),D=vec4(0.);for(int a=0;a<4;a++){vec4 g=gp(r,i+a-1,j+b-1);R+=g*wu[a];D+=g*du[a];}A+=R*wv[b];U+=D*wv[b];V+=R*dv[b];}
  U*=${(NU-1).toFixed(1)};V*=${(NV-1).toFixed(1)};
  T=normalize(U.xyz);vec3 S=V.xyz-T*dot(V.xyz,T);float W=max(length(S)*.5,1e-4);S=normalize(S);vec3 F=cross(T,S)*p2.x;
  float cu=min(u,1.-u)/.035,cap=cu>=1.?1.:sqrt(max(0.,1.-(1.-cu)*(1.-cu))),m=relief(p0,p1,bands,u,v),mu=(relief(p0,p1,bands,u+.004,v)-m)/.004,mv=(relief(p0,p1,bands,u,v+.004)-m)/.004;
  float h=max(A.w,2e-4)*m*cap,k=Y<0.?p0.y:1.;
  P=A.xyz+F*h*k*Y;if(cap<1.)P=mix(A.xyz-V.xyz*(v-.5)*.6,P,mix(.35,1.,cap));
  vec3 Tu=normalize(U.xyz+F*(U.w*m+A.w*mu)*k*Y);
  vec3 n=S*sp(X,p0.x-1.)/W+F*sp(Y,p0.x-1.)/(h*k+2e-4);n=normalize(n);n-=S*(A.w*mv*.5/W)*max(Y,0.)*max(dot(n,F),0.);n-=Tu*dot(n,Tu);
  n+=T*(u<.5?-1.:1.)*(1.-cap)*.8;N=normalize(n);T=normalize(Tu-N*dot(Tu,N));
  float q=v*4.;int qi=min(int(q),3);float qf=q-float(qi);float a0=qi==0?mix(ta.x,ta.y,qf):qi==1?mix(ta.y,ta.z,qf):qi==2?mix(ta.z,ta.w,qf):mix(ta.w,p6.x,qf),b0=qi==0?mix(tb.x,tb.y,qf):qi==1?mix(tb.y,tb.z,qf):qi==2?mix(tb.z,tb.w,qf):mix(tb.w,p6.y,qf);
  float mid=1.-X*X;b0+=p1.z>=0.?p1.z*mid*mid:-p1.z*(1.-mid);a0+=p1.w*mid*mid;float bd=-1.;for(int b=0;b<4;b++)if(bands[b]>0.)bd=max(bd,-.003-abs(u-bands[b]-.012*sin(v*9.+float(b)*2.))*p2.y);
  td=p2.w>.5?.1:max(max(a0-u,u-1.+b0)*p2.y,bd);xm=v*p2.z*2.;ym=u*p2.y;}`;
const TFV=['o0','o1','o2'];
const pMus=program(`in vec2 aUA;in float aRow;${SURF}out vec4 o0,o1,o2;void main(){vec3 P,N,T;float a,b,c;muscle(int(aRow+.5),aUA.x,aUA.y,P,N,T,a,b,c);o0=vec4(P,a);o1=vec4(N,b);o2=vec4(T,c);gl_Position=vec4(0.);}`,`void main(){}`,TFV);
const pCore=program(`in vec3 aP,aN;in vec4 aJ,aW;uniform sampler2D uB;out vec4 o0,o1,o2;
  void main(){vec4 a=vec4(0.),b=vec4(0.),c=vec4(0.);for(int k=0;k<4;k++){int j=int(aJ[k]+.5);float w=aW[k];a+=w*texelFetch(uB,ivec2(0,j),0);b+=w*texelFetch(uB,ivec2(1,j),0);c+=w*texelFetch(uB,ivec2(2,j),0);}
  vec4 p=vec4(aP,1.);o0=vec4(dot(a,p),dot(b,p),dot(c,p),-1.);vec3 n=normalize(vec3(dot(a.xyz,aN),dot(b.xyz,aN),dot(c.xyz,aN)));o1=vec4(n,0.);vec3 q=cross(aN,vec3(.31,.2,.93));o2=vec4(normalize(vec3(dot(a.xyz,q),dot(b.xyz,q),dot(c.xyz,q))),0.);gl_Position=vec4(0.);}`,`void main(){}`,TFV);
const VSD=`in vec4 a0,a1,a2;in float aRow;in vec4 aC;uniform mat4 uVP,uLVP;uniform sampler2D uDyn,uPar;`;
const DEAD=`float st=0.;vec4 dy=vec4(0.);if(aRow>-.5){dy=texelFetch(uDyn,ivec2(0,int(aRow+.5)),0);st=dy.z;}if(st>8.5){gl_Position=vec4(2.,2.,2.,1.);return;}`;
const pDepth=program(VSD+`out vec2 vH;void main(){vH=vec2(0.);${DEAD}vH=vec2(aRow,a0.x);gl_Position=uVP*vec4(a0.xyz,1.);}`,`in vec2 vH;uniform float uHf;void main(){if(uHf>.5&&vH.x<-.5&&vH.y<-.11)discard;}`); // uHf: half and half, no deep tissue under the skin half
const pPick=program(VSD+`flat out float vR;void main(){${DEAD}vR=aRow;gl_Position=uVP*vec4(a0.xyz,1.);}`,`flat in float vR;out vec4 o;void main(){int i=vR<-.5?0:int(vR+.5)+1;o=vec4(float(i%256)/255.,float(i/256)/255.,0.,1.);}`);
const NOISE=`float h2(vec2 p){p=fract(p*vec2(.1031,.1030));p+=dot(p,p.yx+33.33);return fract((p.x+p.y)*p.x);}
float vn(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h2(i),h2(i+vec2(1,0)),f.x),mix(h2(i+vec2(0,1)),h2(i+vec2(1,1)),f.x),f.y);}`;
const pMain=program(VSD+`out vec3 vP,vN,vT;out vec3 vQ;out vec4 vC,vL;flat out vec4 vD,vTn;flat out float vR,vPen;
 void main(){${DEAD}vD=dy;vTn=aRow>-.5?texelFetch(uDyn,ivec2(1,int(aRow+.5)),0):vec4(0.);vR=aRow;vPen=aRow>-.5?texelFetch(uPar,ivec2(6,int(aRow+.5)),0).z:0.;vP=a0.xyz;vN=a1.xyz;vT=a2.xyz;vQ=vec3(a1.w,a2.w,a0.w);vC=aC;vL=uLVP*vec4(a0.xyz+a1.xyz*.004,1.);gl_Position=uVP*vec4(a0.xyz,1.);}`,
`in vec3 vP,vN,vT,vQ;in vec4 vC,vL;flat in vec4 vD,vTn;flat in float vR,vPen;uniform vec3 uCam,uL,uSel;uniform sampler2D uSh,uAO;uniform vec2 uRes;uniform int uK;uniform float uFib,uShOn,uEff,uDim;out vec4 o;${NOISE}
float shad(){vec3 q=vL.xyz/vL.w*.5+.5;if(q.z>1.||q.x<0.||q.x>1.||q.y<0.||q.y>1.)return 1.;float s=0.,a=h2(gl_FragCoord.xy)*6.283;vec2 ts=vec2(1./2048.);
 for(int i=0;i<16;i++){float r=sqrt((float(i)+.5)/16.)*3.4,t=float(i)*2.39996+a;s+=q.z-.0011>texture(uSh,q.xy+vec2(cos(t),sin(t))*r*ts).r?0.:1.;}return s/16.;}
vec3 aces(vec3 x){return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);}
float ggx(float nh,float r){float a=r*r,a2=a*a,d=nh*nh*(a2-1.)+1.;return a2/(3.14159*d*d);}
vec3 ramp(float a){vec3 c=mix(vec3(.030,.040,.066),vec3(.115,.045,.105),smoothstep(0.,.22,a));c=mix(c,vec3(.42,.026,.030),smoothstep(.15,.5,a));c=mix(c,vec3(.80,.20,.020),smoothstep(.45,.75,a));return mix(c,vec3(1.,.62,.16),smoothstep(.72,1.,a));}
uniform float uHf;void main(){if(uHf>.5&&vR<-.5&&vP.x<-.11)discard;
 vec3 V=normalize(uCam-vP),L=normalize(uL),N=normalize(vN);
 float sh=uShOn>.5?shad():1.,ao=uAO_();
 if(uK==2){float r=length(vP.xz);o=vec4(0.,0.,0.,(1.-sh*mix(.6,1.,ao))*.6*smoothstep(1.4,.15,r));return;}
 vec3 base,F=normalize(vT-N*dot(vT,N)),S=cross(N,F);float ten=0.,rough=.62,spec=.35,sss=0.,coat=0.;
 if(vR>-.5){
  float x=vQ.x,y=vQ.y;float px=x+vPen*(vPen<0.?1.:abs(1.))*y;
  float w=max(fwidth(px),1e-6),k1=1.-smoothstep(.25,.75,w*420.),k2=1.-smoothstep(.25,.75,w*1500.);
  float ed=mix(.5,vn(vec2(px*1300.,y*14.+vR)),1.-smoothstep(.15,.6,w*1300.))*.45+mix(.5,vn(vec2(px*560.,y*9.+vR)),1.-smoothstep(.2,.7,w*560.))*.33+vn(vec2(px*170.,y*5.))*.22;ten=smoothstep(-.016,.015,vQ.z+(ed-.5)*.030);
  float wob=vn(vec2(px*130.,y*11.+vR*7.))*1.6;float a1=px*420.*3.14159+wob*2.2,a2_=px*1500.*3.14159+wob*5.+vn(vec2(px*500.,y*30.))*3.;
  float g1=pow(abs(sin(a1)),.55),g2=abs(sin(a2_)),amp=uFib*(1.-ten*.7);
  float s1=cos(a1)*sign(sin(a1))*k1*(1.-g1*.6),s2=cos(a2_)*sign(sin(a2_))*k2;
  N=normalize(N-S*(s1*.22+s2*.15)*amp*(1.+.8*vD.x)*max(dot(N,V),.15));
  float big=vn(vec2(px*45.,y*5.+vR*3.)),fine=vn(vec2(px*700.,y*16.));
  vec3 red=mix(vec3(.105,.012,.012),vec3(.235,.030,.025),big*.55+.45*mix(.5,g1,k1*uFib));red=mix(red,vec3(.40,.16,.13),(1.-g1)*.15*k1*uFib+.035*fine);red*=.90+.2*fract(sin(vD.w*91.7)*437.5);
  if(vTn.a>0.){float l=clamp(dot(red,vec3(.7,.2,.1))/.15,.6,1.45);red=mix(red,vTn.rgb*l,vTn.a);} // a colour from the app: same fibers and light, another hue
  vec3 tc=mix(vec3(.36,.28,.20),vec3(.58,.51,.40),.35+.65*mix(.5,g2,k2))*(.88+.16*big);
  base=mix(red,tc,ten);rough=mix(.44,.36,ten);spec=mix(.55,.75,ten);sss=1.-ten;coat=mix(.55,.35,ten);
  if(uEff>0.){vec3 h=ramp(clamp(vD.x,0.,1.))*(.75+.4*g1);base=mix(base,mix(h,vec3(.15,.155,.17),ten),uEff);}
 }else{base=vC.rgb;float n=vn(vP.xy*140.+vP.z*90.);base*=.92+.14*n;rough=mix(.55,.4,step(.45,vC.r)*.5);spec=.4;sss=vC.a;coat=.2;if(uEff>0.)base=mix(base,vec3(dot(base,vec3(.33)))*.8,uEff*.8);}
 float nl=dot(N,L),nv=max(dot(N,V),1e-3),wr=mix(.12,.42,sss),df=max((nl+wr)/(1.+wr),0.);vec3 H=normalize(L+V);float nh=max(dot(N,H),0.),vh=max(dot(V,H),0.),fr=.045+.955*pow(1.-vh,5.);
 // wet surface: a broad highlight stretched across the fibers and a tight clear one on top
 float th=dot(F,H),aniso=sqrt(max(0.,1.-th*th)),s1=ggx(nh,rough)*fr*spec,s2=pow(aniso,90.)*.10*spec*float(vR>-.5),s3=ggx(max(dot(normalize(vN),H),0.),.24)*fr*coat;
 vec3 key=vec3(2.35,2.15,1.95)*sh;
 vec3 amb=mix(vec3(.10,.075,.07),vec3(.36,.38,.44),N.y*.5+.5)*ao;vec3 K2=normalize(vec3(-L.x,.25,-L.z)),Fl=normalize(cross(vec3(0,1,0),V)*.8*-sign(dot(cross(vec3(0,1,0),V),L))+V*.5+vec3(0,.2,0));
 float rim=pow(clamp(dot(N,K2)*.5+.5,0.,1.),3.)*pow(1.-nv,2.2),fill=max(dot(N,Fl),0.);
 vec3 bleed=vec3(.55,.09,.05)*pow(clamp(1.-abs(nl-.05),0.,1.),4.)*.22*sss*mix(.4,1.,sh);
 vec3 col=base*(df*key*mix(.6,1.,ao)+amb*.95+fill*vec3(.24,.27,.34)*ao)+bleed*base*2.4+(s1+s2+s3)*max(nl,0.)*key*.8+rim*vec3(.62,.74,1.)*ao*(.16+base)*.8;
 col+=pow(1.-nv,4.)*vec3(.30,.27,.27)*.22*ao*sss; // thin fascia catches light at the edges
 float stt=vD.z;if(vR>-.5){if(stt>1.5&&stt<2.5)col=mix(col,uSel*(.10+df*sh*.8+.2*fill)*ao+(s1+s3)*sh*.8,.78);else if(stt>.5&&stt<1.5)col=col*1.4+uSel*.05;}
 if(uDim>.5&&!(vR>-.5&&stt>1.5&&stt<2.5)){float g=dot(col,vec3(.3,.59,.11));col=vec3(g)*.42+.012;}
 o=vec4(pow(aces(col*.92),vec3(1./2.2)),1.);}`.replace('uAO_()','texture(uAO,gl_FragCoord.xy/uRes).r'));
const FSQ=`out vec2 q;void main(){q=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);gl_Position=vec4(q,0.,1.);q=q*.5+.5;}`;
const pAO=program(FSQ,`in vec2 q;uniform sampler2D uZ;uniform vec2 uPx;uniform vec4 uPj;out vec4 o;
 float lz(vec2 p){float d=texture(uZ,p).r*2.-1.;return uPj.w/(d+uPj.z);}vec3 vp(vec2 p){float z=lz(p);return vec3((p*2.-1.)*uPj.xy*z,-z);}
 float hs(vec2 p){return fract(52.9829189*fract(dot(p,vec2(.06711056,.00583715))));}
 void main(){float d=texture(uZ,q).r;if(d>.99999){o=vec4(1.);return;}vec3 P=vp(q);vec3 a=vp(q+vec2(uPx.x,0.))-P,b=P-vp(q-vec2(uPx.x,0.)),c=vp(q+vec2(0.,uPx.y))-P,e=P-vp(q-vec2(0.,uPx.y));
 vec3 N=normalize(cross(abs(a.z)<abs(b.z)?a:b,abs(c.z)<abs(e.z)?c:e));float an=hs(gl_FragCoord.xy)*6.283,oc=0.,wt=0.;
 for(int s=0;s<2;s++){float R=s==0?.055:.016;for(int i=0;i<10;i++){float t=(float(i)+.5)/10.,r=R*mix(.12,1.,t*t),f=an+float(i)*2.39996+float(s)*1.1;vec2 u=q+vec2(cos(f),sin(f))*r/(uPj.xy*-P.z)*.5;vec3 D=vp(u)-P;float l=length(D),k=max(dot(D/max(l,1e-5),N)-.12,0.)*smoothstep(R*2.4,R*.6,l);oc+=k;wt+=.42;}}
 float v=1.-clamp(oc/wt,0.,1.);o=vec4(pow(v,1.5));}`);
const pBlur=program(FSQ,`in vec2 q;uniform sampler2D uA,uZ;uniform vec2 uD;uniform vec4 uPj;out vec4 o;float lz(vec2 p){float d=texture(uZ,p).r*2.-1.;return uPj.w/(d+uPj.z);}
 void main(){float z=lz(q),s=0.,w=0.;for(int i=-3;i<=3;i++){vec2 p=q+uD*float(i);float k=exp(-float(i*i)*.12)*exp(-abs(lz(p)-z)*180.);s+=texture(uA,p).r*k;w+=k;}o=vec4(s/w);}`);

/* ---------- meshes ---------- */
const vbo=(a,u)=>{const b=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.bufferData(gl.ARRAY_BUFFER,a,u||gl.STATIC_DRAW);return b};
const attr=(p,n,b,s,st,of)=>{const l=gl.getAttribLocation(p.p,n);if(l<0)return;gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.enableVertexAttribArray(l);gl.vertexAttribPointer(l,s,gl.FLOAT,false,st||0,of||0)};
// a body part: source attributes -> computed once per pose into `out` -> drawn by every pass
function part(prog,src,row,col,idx,low){const nv=row.length,o={nv,n:idx.length,nLow:(low||idx).length,prog};o.out=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,o.out);gl.bufferData(gl.ARRAY_BUFFER,nv*48,gl.DYNAMIC_COPY);
  o.vs=gl.createVertexArray();gl.bindVertexArray(o.vs);for(const[n,a,s]of src)attr(prog,n,vbo(a),s);
  const br=vbo(row),bc=vbo(col),ib=gl.createBuffer(),il=low?gl.createBuffer():ib;o.va=new Map();
  for(const p of[pMain,pDepth,pPick]){const v=gl.createVertexArray();gl.bindVertexArray(v);for(let k=0;k<3;k++)attr(p,'a'+k,o.out,4,48,k*16);attr(p,'aRow',br,1);attr(p,'aC',bc,4);gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,p==pDepth?il:ib);if(p==pMain)gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,idx,gl.STATIC_DRAW);if(p==pDepth&&low)gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,low,gl.STATIC_DRAW);o.va.set(p,v)}
  gl.bindVertexArray(null);o.tf=gl.createTransformFeedback();return o}
function runTF(o){gl.useProgram(o.prog.p);const u=o.prog.u;if(u.uB)gl.uniform1i(u.uB,1);if(u.uG)gl.uniform1i(u.uG,2);if(u.uPar)gl.uniform1i(u.uPar,3);gl.bindVertexArray(o.vs);gl.bindBuffer(gl.ARRAY_BUFFER,null);gl.enable(gl.RASTERIZER_DISCARD);gl.bindTransformFeedback(gl.TRANSFORM_FEEDBACK,o.tf);gl.bindBufferBase(gl.TRANSFORM_FEEDBACK_BUFFER,0,o.out);
  gl.beginTransformFeedback(gl.POINTS);gl.drawArrays(gl.POINTS,0,o.nv);gl.endTransformFeedback();gl.bindBufferBase(gl.TRANSFORM_FEEDBACK_BUFFER,0,null);gl.bindTransformFeedback(gl.TRANSFORM_FEEDBACK,null);gl.disable(gl.RASTERIZER_DISCARD);gl.bindVertexArray(null)}
const PARTS=[];
/* ---------- fat ----------
   The layer between muscle and skin. Three patterns over the resting body, each from 0 to 1: a thin sheet that everyone has,
   what gathers on the belly, flanks and chest, and what gathers on the hips, seat and thighs. The build decides how much of each. */
const along=(L,x)=>{let i=0;while(i<L.length-2&&x>L[i+1][0])i++;return mix(L[i][1],L[i+1][1],sst(L[i][0],L[i+1][0],x))};
const FT={leg:[[.05,.02],[.12,.03],[.30,.12],[.38,.15],[.47,.07],[.52,.09],[.64,.22],[.80,.28],[.9,.26]],trunk:[[.86,.26],[.98,.24],[1.1,.24],[1.24,.22],[1.38,.20],[1.45,.10],[1.50,.17],[1.555,.17],[1.60,.035],[1.66,.012]],arm:[[0,.15],[.4,.20],[.9,.10],[1.2,.12],[1.8,.04],[2.0,.018]]};
const blob=(p,c,r)=>Math.exp(-(((p[0]-c[0])/r[0])**2+((p[1]-c[1])/r[1])**2+((p[2]-c[2])/r[2])**2));
// how much a point belongs to the arm rather than the trunk; s runs down the arm, d is the distance from its middle
const armW=(p,s,d)=>Math.max(s>0?sst(.02,-.03,d-(s<1?.075:.06))*sst(.165,.205,p[0]):0,sst(-.056,-.040,p[0]-.19-(1.415-p[1])*.228)*sst(1.38,1.28,p[1]));
function fatAt(P){const p=[Math.abs(P[0]),P[1],P[2]],y=p[1],z=p[2];if(y>1.5){const h=along(FT.trunk,z<-.01?y-.035:y);return[h+(z>0?.10*blob(p,[0,1.553,.045],[.05,.022,.05]):0),0,0,y>1.545?mix(2,.16,Math.max(sst(1.545,1.61,y)*sst(-.02,.035,z),sst(1.62,1.67,y))):2]}
  const s=clamp(segS(S0,E0,p),0,1)+clamp(segS(E0,W0,p),0,1),c=s<1?mix3(S0,E0,s):mix3(E0,W0,s-1),d=len(sub(p,c)),hand=dot(sub(p,HW),HU)>.004&&p[0]>.24&&y<.92,arm=hand?1:armW(p,s,d);
  const leg=1-sst(.84,.92,y),tr=mix(along(FT.leg,y),along(FT.trunk,y),1-leg),foot=y<.085&&p[0]<.24;
  const belly=(1.05*blob(p,[.0,1.045,.10],[.125,.120,.085])+.60*blob(p,[.150,1.025,-.005],[.062,.130,.090])+.34*blob(p,[.085,1.275,.10],[.075,.05,.06])+.30*blob(p,[.07,1.07,-.10],[.09,.10,.05])+.22*blob(p,[.09,1.36,-.10],[.09,.09,.06]))*(1-arm);
  const hip=(.72*blob(p,[.085,.895,-.10],[.095,.085,.075])+.55*blob(p,[.172,.835,-.015],[.05,.11,.08])+.28*blob(p,[.045,.76,-.005],[.05,.11,.07])+.22*blob(p,[.105,.70,.06],[.09,.17,.07])+.28*blob(p,[.105,.70,-.07],[.09,.15,.06])+.42*blob(p,[0,.945,.08],[.11,.07,.08]))*(1-arm);
  const back=s<1?.16*sst(.0,-.05,z-c[2])*Math.sin(Math.PI*clamp(s,0,1)):0; // back of the upper arm
  return[hand?.018:mix(tr,along(FT.arm,s)+back,arm),belly,hip,hand?.2:foot?.25:1+sst(1.43,1.5,y)*sst(.12,.07,p[0])]}
const fatF=()=>clamp((build.fat-4)/41,0,1),fatMax=()=>.074*Math.pow(fatF(),1.55); // metres at the thickest place
const fatPl=()=>{const p=build.place/100;return p>0?[1-.68*p,1+.55*p]:[1-.28*p,1+.68*p]};
/* Hers follows measurements instead. At a normal weight women carry about 15.5 mm on the thigh against 6 in men, 14.5 on the back of
   the upper arm and 17.5 on the belly against 12; with more weight the belly thickens far faster than the limbs.
   Millimetres at 28% body fat, front, back, inner and outer side, from the ankle up; L is what the limbs, hips and seat hold, A the belly and back. */
const LFAT=[[.04,2,2,2,2],[.12,3,3,3,3],[.30,4,9,8,6],[.42,4,7,7,5],[.48,4,5,10,5],[.55,9,10,12.5,8],[.68,15.5,16,17.5,12],[.80,16,20,22,20],[.86,13,27,18,24],[.925,11.5,29,13,17],[.97,7.5,21,8,10],[1.03,4,10,5,5],[1.08,3,4,3,3.5],[1.25,4,3,4,4],[1.36,6,4,6,5],[1.43,4,4,4,4],[1.48,3,3.5,3,3]],
  AFAT=[[.86,0,0,0,0],[.94,6,.5,0,1.5],[1.0,11.5,3.5,0,5],[1.05,14.5,6,0,6.5],[1.10,13,8,0,7],[1.16,9,7.5,0,6.5],[1.24,4.5,6.5,0,6],[1.36,1,5,0,3],[1.48,0,3,0,0]],UFAT=[[0,5,7,6,5],[.25,7.5,13.5,10,6],[.6,8,14.5,10,6],[.9,5,7,6,5],[1.15,5,5,5.5,5],[1.6,3,3,3,3],[2,2,2,2,2]];
// a curve through the table without flat spots at its rows, which would show as steps on the skin
const tab4=(T,v)=>{let i=0;while(i<T.length-2&&v>T[i+1][0])i++;const a=T[i],b=T[i+1],p=T[i-1]||a,n=T[i+2]||b,h=b[0]-a[0],t=clamp((v-a[0])/h,0,1),u=1-t;return[1,2,3,4].map(k=>{const m=p==a?(b[k]-a[k])/h:(b[k]-p[k])/(b[0]-p[0]),q=n==b?(b[k]-a[k])/h:(n[k]-a[k])/(n[0]-a[0]);return Math.max(0,(1+2*t)*u*u*a[k]+t*u*u*h*m+t*t*(3-2*t)*b[k]-t*t*u*h*q)})};
function fatFem(P){const p=[Math.abs(P[0]),P[1],P[2]],y=p[1],around=(T,v,dx,dz)=>{const l=Math.hypot(dx,dz)||1,q=tab4(T,v),u=dx/l,w=dz/l;return(q[w>0?0:1]*w*w+q[u<0?2:3]*u*u)/1000};
  if(y>1.5){const n=sst(1.60,1.54,y+(p[2]<0?p[2]*.6:0));return[.0035*n+.0026*blob(p,[.034,1.618,.052],[.014,.018,.024])+.0045*blob(p,[0,1.560,.042],[.040,.012,.034])+.0022*blob(p,[.026,1.585,.050],[.020,.012,.026]),0]}
  const s=clamp(segS(S0,E0,p),0,1)+clamp(segS(E0,W0,p),0,1),c=s<1?mix3(S0,E0,s):mix3(E0,W0,s-1),d=len(sub(p,c)),hand=dot(sub(p,HW),HU)>.004&&p[0]>.24&&y<.92,arm=hand?1:armW(p,s,d);if(hand)return[.0012,0];
  const leg=1-sst(.86,.97,y),cx=mix(0,y>.49?mix(K0[0],.098,sst(.49,.85,y)):mix(A0[0],K0[0],sst(.075,.49,y)),leg),L=around(LFAT,y,p[0]-cx,p[2]+.008),A=around(AFAT,y,p[0],p[2]+.008);
  return[mix(L,around(UFAT,s,p[0]-c[0],p[2]-c[2]),arm),A*(1-arm)]}
// how both parts grow with body fat, relative to 28%; the belly's share includes the deep fat behind the muscle wall
const femC=()=>{const T=(L,x)=>{let i=0;while(i<L.length-2&&x>L[i+1][0])i++;return mix(L[i][1],L[i+1][1],(x-L[i][0])/(L[i+1][0]-L[i][0]))},p=build.place/100;return[T([[4,.03],[12,.24],[18,.52],[28,1],[36,1.46],[45,2.0]],build.fat)*(1+(p>0?.28:.22)*p),T([[4,.02],[12,.18],[18,.42],[28,1],[36,2.2],[45,3.9]],build.fat)*(1-(p>0?.42:.45)*p)]};
// the bust: how far the ball stands out in metres (her own size from the slider, times what body fat adds or takes away, 1 at 21%), and how far it hangs
const bustC=()=>{const T=[[4,.42],[12,.68],[21,1],[28,1.22],[36,1.46],[45,1.72]],f=build.fat;let i=0;while(i<4&&f>T[i+1][0])i++;const x=.083*(.12+.88*build.bust/100)*mix(T[i][1],T[i+1][1],clamp((f-T[i][0])/(T[i+1][0]-T[i][0]),0,1));return[x>.075?.075+.045*(1-Math.exp((.075-x)/.045)):x,.02+.10*sst(18,45,f)]};
// her hips, outer thighs, flanks and calves: 1 at 21% body fat, next to nothing on a very lean body; up says how strongly they go on growing above that
const femG=up=>{const f=build.fat;return f<21?.06+.94*Math.pow(clamp((f-4)/17,0,1),1.15):1+up*(f-21)/12};
const sagO=[0,0,0]; // fat swinging behind the movement
let MUS_PA=null;
function musclePart(){const UA=[],RW=[],I=[],LO=[],PA=new Float32Array(NR*PW*4);
  for(const r of ROWS){const d=r.d,q=.0055,nu=2*Math.round(clamp(r.L0/q,10,72)/2),na=2*Math.round(clamp((r.wm*2+.012)*2/(r.sheet?.0052:.0048),12,56)/2),b0=RW.length;r.nu=nu;r.na=na;
    for(let i=0;i<=nu;i++){const t=i/nu,u=t<.5?.5*Math.pow(2*t,1.12):1-.5*Math.pow(2-2*t,1.12);for(let a=0;a<na;a++){UA.push(u,(a+.5)/na*2*Math.PI);RW.push(r.i)}}
    // sign of the outward side
    const F=r.F,j=NU>>1;let sg;if(r.sheet){const m=2,T=sub(F[m][j+1],F[m][j-1]),S=sub(F[4][j],F[0][j]),n=[0,1,2].map(k=>RN[(FIB[r.f0+m].n0+j)*3+k]);sg=dot(cross(T,S),n)>0?1:-1}else sg=-1;
    r.sg=sg;for(let i=0;i<nu;i++)for(let a=0;a<na;a++){const p=b0+i*na+a,n=b0+i*na+(a+1)%na;sg>0?I.push(p,n,p+na,n,n+na,p+na):I.push(p,p+na,n,n,p+na,n+na)}
    for(let i=0;i<nu;i+=2)for(let a=0;a<na;a+=2){const p=b0+i*na+a,n=b0+i*na+(a+2)%na;LO.push(p,p+2*na,n,n,p+2*na,n+2*na)} // coarser copy for shadows and shading
    const o=r.i*PW*4,V=[0,.25,.5,.75,1],L=r.L0;
    PA.set([d.sq||(r.sheet?3:2.15),d.bot||(r.sheet?.16:.8),d.gr||0,d.bn||0, d.bg||(d.bn?.05:0),d.bf||0,d.tg||0,d.ga||0, sg,L,r.wm,r.ten?1:0, ...[0,1,2,3].map(k=>d.bands&&d.bands[k]||0), ...V.slice(0,4).map(v=>taOf(d,v)), ...V.slice(0,4).map(v=>tbOf(d,v)), taOf(d,1),tbOf(d,1),d.pn||0,0, ],o)}
  fillTex(tP,PA);MUS_PA=PA;const n=RW.length;return part(pMus,[['aUA',new Float32Array(UA),2],['aRow',new Float32Array(RW),1]],new Float32Array(RW),new Float32Array(n*4),new Uint32Array(I),new Uint32Array(LO))}

/* ---------- matrices ---------- */
function mul4(a,b){const o=new Float32Array(16);for(let i=0;i<4;i++)for(let j=0;j<4;j++){let s=0;for(let k=0;k<4;k++)s+=a[k*4+j]*b[i*4+k];o[i*4+j]=s}return o}
function persp(f,a,n,fa){const t=1/Math.tan(f/2);return new Float32Array([t/a,0,0,0,0,t,0,0,0,0,(fa+n)/(n-fa),-1,0,0,2*fa*n/(n-fa),0])}
function ortho(l,r,b,t,n,f){return new Float32Array([2/(r-l),0,0,0,0,2/(t-b),0,0,0,0,-2/(f-n),0,-(r+l)/(r-l),-(t+b)/(t-b),-(f+n)/(f-n),1])}
function look(e,c,up){const z=nrm(sub(e,c)),x=nrm(cross(up,z)),y=cross(z,x);return new Float32Array([x[0],y[0],z[0],0,x[1],y[1],z[1],0,x[2],y[2],z[2],0,-dot(x,e),-dot(y,e),-dot(z,e),1])}

/* ---------- the dumbbells ---------- */
function gripPart(){const A=[],N=[],J=[],W=[],C=[],I=[],n=40;const pr=[[-.098,.0],[-.098,.030],[-.094,.035],[-.090,.036],[-.066,.050],[-.063,.0505],[-.060,.050],[-.0585,.047],[-.058,.016],[-.055,.0125],[0,.0145],[.055,.0125],[.058,.016],[.0585,.047],[.060,.050],[.063,.0505],[.066,.050],[.090,.036],[.094,.035],[.098,.030],[.098,.0]];
  for(const[s,S]of[[1,'L'],[-1,'R']]){const m=v=>[v[0]*s,v[1],v[2]],b=BI['grip'+S];for(let k=0;k<pr.length-1;k++){const[a0,r0]=pr[k],[a1,r1]=pr[k+1],o=A.length/3,dn=nrm([-(r1-r0),a1-a0,0]),st=Math.abs(a0+a1)<.111;
      for(const[a,r]of[[a0,r0],[a1,r1]])for(let i=0;i<n;i++){const t=i/n*2*Math.PI,d=add(sc(HU,Math.cos(t)),sc(HN,Math.sin(t)));A.push(...m(add(GRIP,add(sc(HL,a),sc(d,r)))));N.push(...m(add(sc(HL,dn[0]),sc(d,dn[1]))));J.push(b,0,0,0);W.push(1,0,0,0);C.push(...(st?[.16,.16,.17]:[.030,.030,.034]),0)}
      for(let i=0;i<n;i++){const p=o+i,q=o+(i+1)%n;I.push(p,q,p+n,q,q+n,p+n)}}}
  return part(pCore,[['aP',new Float32Array(A),3],['aN',new Float32Array(N),3],['aJ',new Float32Array(J),4],['aW',new Float32Array(W),4]],new Float32Array(A.length/3).fill(-1),new Float32Array(C),new Uint32Array(I))}
