import json, struct, sys, math
import numpy as np

# A small raised garden bed: wooden frame, soil, and a few low-poly plants. Original, made from boxes and cones.
meshes = []  # (name, color, positions, normals, indices)

def box(cx, cy, cz, sx, sy, sz):
    P=[];N=[];I=[]
    faces=[((1,0,0),(0,1,0),(0,0,1)),((-1,0,0),(0,0,1),(0,1,0)),((0,1,0),(0,0,1),(1,0,0)),((0,-1,0),(1,0,0),(0,0,1)),((0,0,1),(1,0,0),(0,1,0)),((0,0,-1),(0,1,0),(1,0,0))]
    for n,u,v in faces:
        n=np.array(n,float);u=np.array(u,float);v=np.array(v,float)
        b=len(P)
        for a,c in((-1,-1),(1,-1),(1,1),(-1,1)):
            p=(n+a*u+c*v)*np.array([sx,sy,sz])/2+np.array([cx,cy,cz])
            P.append(p);N.append(n)
        I+= [b,b+1,b+2,b,b+2,b+3]
    return np.array(P,np.float32),np.array(N,np.float32),np.array(I,np.uint16)

def cone(cx, cy, cz, r, h, seg=7):
    P=[];N=[];I=[]
    for i in range(seg):
        a0=2*math.pi*i/seg;a1=2*math.pi*(i+1)/seg
        p0=np.array([cx+r*math.cos(a0),cy,cz+r*math.sin(a0)]);p1=np.array([cx+r*math.cos(a1),cy,cz+r*math.sin(a1)]);top=np.array([cx,cy+h,cz])
        n=np.cross(top-p0,p1-p0);n/=np.linalg.norm(n)
        b=len(P);P+=[p0,top,p1];N+=[n,n,n];I+=[b,b+1,b+2]
        b=len(P);dn=np.array([0,-1,0.]);P+=[p0,p1,np.array([cx,cy,cz])];N+=[dn,dn,dn];I+=[b,b+1,b+2]
    return np.array(P,np.float32),np.array(N,np.float32),np.array(I,np.uint16)

def merge(parts):
    P=[];N=[];I=[];o=0
    for p,n,i in parts:
        P.append(p);N.append(n);I.append(i+o);o+=len(p)
    return np.concatenate(P),np.concatenate(N),np.concatenate(I).astype(np.uint16)

W,D,H,T=1.2,0.6,0.25,0.04
wood=merge([box(0,H/2,D/2-T/2,W,H,T),box(0,H/2,-D/2+T/2,W,H,T),box(W/2-T/2,H/2,0,T,H,D-2*T),box(-W/2+T/2,H/2,0,T,H,D-2*T),
            box(W/2-T/2,H/2+0.02,D/2-T/2,T*1.4,H+0.04,T*1.4),box(-W/2+T/2,H/2+0.02,D/2-T/2,T*1.4,H+0.04,T*1.4),
            box(W/2-T/2,H/2+0.02,-D/2+T/2,T*1.4,H+0.04,T*1.4),box(-W/2+T/2,H/2+0.02,-D/2+T/2,T*1.4,H+0.04,T*1.4)])
soil=merge([box(0,H-0.05,0,W-2*T,0.04,D-2*T)])
rng=np.random.default_rng(7)
leaf=[];bloom=[]
for ix in range(5):
    for iz in range(2):
        x=-0.44+ix*0.22; z=-0.13+iz*0.26; h=0.12+0.10*rng.random(); r=0.05+0.02*rng.random()
        leaf.append(cone(x,H-0.03,z,r,h)); leaf.append(cone(x,H-0.03+h*0.45,z,r*0.75,h*0.75))
        if (ix+iz)%2==0: bloom.append(box(x,H-0.03+h*1.2+0.015,z,0.035,0.035,0.035))
leaf=merge(leaf);bloom=merge(bloom)
meshes=[("frame",[0.45,0.30,0.18,1],*wood),("soil",[0.16,0.11,0.08,1],*soil),("plants",[0.25,0.55,0.28,1],*leaf),("blooms",[0.95,0.75,0.25,1],*bloom)]

buf=b"";views=[];acc=[];gm=[];mats=[];nodes=[]
def add(data,target,ctype,type_,minmax=False):
    global buf
    raw=data.tobytes(); off=len(buf); buf+=raw; buf+=b"\0"*((4-len(buf)%4)%4)
    views.append({"buffer":0,"byteOffset":off,"byteLength":len(raw),"target":target})
    a={"bufferView":len(views)-1,"componentType":ctype,"count":len(data) if type_!="SCALAR" else data.size,"type":type_}
    if minmax: a["min"]=data.min(0).tolist();a["max"]=data.max(0).tolist()
    acc.append(a); return len(acc)-1
for i,(name,color,P,N,I) in enumerate(meshes):
    p=add(P,34962,5126,"VEC3",True);n=add(N,34962,5126,"VEC3");ix=add(I,34963,5123,"SCALAR")
    mats.append({"name":name,"pbrMetallicRoughness":{"baseColorFactor":color,"metallicFactor":0,"roughnessFactor":0.9}})
    gm.append({"name":name,"primitives":[{"attributes":{"POSITION":p,"NORMAL":n},"indices":ix,"material":i}]})
    nodes.append({"mesh":i,"name":name})
g={"asset":{"version":"2.0","generator":"NeuffXR Code demo asset script","copyright":"(c) 2026 Matthew Neuffer, MIT"},"scene":0,"scenes":[{"name":"garden-bed","nodes":list(range(len(nodes)))}],
   "nodes":nodes,"meshes":gm,"materials":mats,"accessors":acc,"bufferViews":views,"buffers":[{"byteLength":len(buf)}]}
j=json.dumps(g,separators=(",",":")).encode(); j+=b" "*((4-len(j)%4)%4)
out=struct.pack("<4sII",b"glTF",2,12+8+len(j)+8+len(buf))+struct.pack("<I4s",len(j),b"JSON")+j+struct.pack("<I4s",len(buf),b"BIN\0")+buf
open(sys.argv[1],"wb").write(out); print(len(out),"bytes", sum(len(m[4]) for m in meshes)//3,"triangles")
