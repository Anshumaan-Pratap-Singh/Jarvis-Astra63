# Three things in the sky that nobody can scan: a black hole, a galaxy and a comet, made from what is known of them.
import numpy as np
def ball(r,n,rng):
    v=rng.normal(size=(n,3)); v/=np.linalg.norm(v,axis=1,keepdims=True); return v*r,v
def black_hole(rng):
    p,n=ball(.3,22000,rng); c=np.tile([10,8,14],(len(p),1)); m=70000
    # hot gas in a flat disc, hottest and quickest inside, and the bent light of its far side above and below
    r=.42+.58*rng.random(m)**1.5; a=rng.random(m)*2*np.pi; h=rng.normal(size=m)*.012*(1+r)
    d=np.stack([r*np.cos(a),h,r*np.sin(a)],1); t=((1-r)/.58).clip(0,1); band=.72+.28*np.sin(r*70+2*np.sin(3*a)); side=.75+.35*np.cos(a)
    q=np.stack([255*np.ones(m),70+175*t**.8,25+190*t**2.2],1)*(band*side)[:,None]
    k=26000; a2=rng.random(k)*2*np.pi; r2=.36+.09*rng.random(k)**2; e=np.stack([r2*np.cos(a2),r2*np.sin(a2),rng.normal(size=k)*.01],1); q2=np.stack([255*np.ones(k),190-300*(r2-.36),110-600*(r2-.36)],1)
    return np.concatenate([p,d,e]),np.concatenate([n,np.tile([0,1,0],(m,1)),np.tile([0,0,1],(k,1))]),np.concatenate([c,q,q2]).clip(0,255)
def galaxy(rng):
    m=95000; arm=rng.integers(0,2,m); r=(rng.random(m)**.75)*.97+.03; a=arm*np.pi+np.log(r/.08)/np.tan(np.radians(16))*1.0+rng.normal(size=m)*(.42-.18*r)
    some=rng.random(m)<.22; a=np.where(some,rng.random(m)*2*np.pi,a); p=np.stack([r*np.cos(a),rng.normal(size=m)*.012,r*np.sin(a)],1); w=rng.random(m)
    q=np.where((w<.07)[:,None],[255,120,160],np.where((w<.55)[:,None],[130,165,255],[225,225,250]))*(.55+.45*rng.random(m))[:,None]*np.where(some,.45,1)[:,None]
    b,n=ball(1,26000,rng); b=b*(rng.random(26000)**.5*.2)[:,None]*[1,.6,1]; f=np.linalg.norm(b,axis=1); q2=np.stack([255*np.ones(len(b)),225-250*f,165-450*f],1)
    return np.concatenate([p,b]),np.concatenate([np.tile([0,1,0],(m,1)),n]),np.concatenate([q,q2]).clip(0,255)
def comet(rng):
    p,n=ball(1,16000,rng); u=n; bump=.1+.022*np.sin(7*u[:,0]+2*u[:,1])*np.cos(5*u[:,2]+1)+.012*np.sin(17*u[:,1]+3*u[:,0]); p=u*bump[:,None]*[1.25,.9,1]+[-.82,0,0]; c=np.tile([150,150,158],(len(p),1))*(.7+.5*rng.random(len(p)))[:,None]
    m=26000; g,gn=ball(1,m,rng); g=g*(.13+.09*rng.random(m)**2)[:,None]+[-.82,0,0]; q=np.tile([170,235,255],(m,1))*(.5+.5*rng.random(m))[:,None]
    k=56000; t=rng.random(k)**1.25; dust=rng.random(k)<.6; o=rng.normal(size=(k,2))*(.035+.17*t*dust+.05*t)[:,None]*.75; x=-.8+1.75*t; y=o[:,0]+np.where(dust,.30*t**2,0); z=o[:,1]; e=np.stack([x,y,z],1)
    q2=np.where(dust[:,None],[255,232,190],[95,165,255])*(1-.72*t*(.6+.4*rng.random(k)))[:,None]; en=np.stack([np.zeros(k),o[:,0],o[:,1]],1); en/=np.maximum(np.linalg.norm(en,axis=1,keepdims=True),1e-6)
    return np.concatenate([p,g,e]),np.concatenate([n,gn,en]),np.concatenate([c,q,q2]).clip(0,255)
def solar_system(rng):
    P=[];N=[];C=[]
    def add(x,r,col,n):
        p,v=ball(r,n,rng); P.append(p+[x*np.cos(ang),0,x*np.sin(ang)]); N.append(v); C.append(np.tile(col,(n,1))*(.85+.2*np.sin(p[:,1:2]/r*7)))
    ang=0; add(0,.16,[255,175,45],16000)
    for i,(x,r,col,g) in enumerate([(.23,.016,[170,160,150],2.2),(.30,.026,[232,196,120],.6),(.38,.028,[75,140,235],3.9),(.46,.021,[215,95,55],5.2),(.60,.072,[215,170,125],1.2),(.75,.058,[230,205,150],3.0),(.87,.040,[150,225,230],4.7),(.97,.038,[70,105,235],.1)]):
        ang=g; add(x,r,col,int(3000+r*90000)); m=int(5200*x)+900; a=rng.random(m)*2*np.pi; P.append(np.stack([x*np.cos(a),0*a,x*np.sin(a)],1)); N.append(np.tile([0,1,0],(m,1))); C.append(np.tile([95,120,165],(m,1)))
        if i==5:
            m=5200; a=rng.random(m)*2*np.pi; q=.075+.045*rng.random(m); P.append(np.stack([x*np.cos(ang)+q*np.cos(a),q*np.sin(a)*.4,x*np.sin(ang)+q*np.sin(a)],1)); N.append(np.tile([0,1,0],(m,1))); C.append(np.tile([205,185,140],(m,1)))
    return np.concatenate(P),np.concatenate(N),np.concatenate(C).clip(0,255)
OWN={'black hole':(black_hole,24),'galaxy':(galaxy,48),'comet':(comet,14),'solar system':(solar_system,38)}
def shape(t):
    f,tilt=OWN[t]; p,n,c=f(np.random.default_rng(4)); a=np.radians(tilt-12); R=np.array([[1,0,0],[0,np.cos(a),-np.sin(a)],[0,np.sin(a),np.cos(a)]])
    if t=='comet': a=np.radians(24); R=np.array([[np.cos(a),-np.sin(a),0],[np.sin(a),np.cos(a),0],[0,0,1]])
    p,n=p@R.T,n@R.T; p=p-(p.max(0)+p.min(0))/2; return p/np.linalg.norm(p,axis=1).max()*.999,n,c
if __name__=='__main__':
    import glb; from PIL import Image
    W=Image.new('RGB',(2000,500))
    for i,t in enumerate(OWN):
        p,n,c=shape(t); W.paste(Image.fromarray(glb.draw(p[::2],n[::2],c[::2],0,500)),(i*500,0))
    W.save('/tmp/own.png')
