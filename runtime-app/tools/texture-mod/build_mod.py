import sys,os,mmap,collections,json
sys.path.insert(0,'/workspace/work/recomp/mod')
import UnityPy,tex
UnityPy.config.FALLBACK_UNITY_VERSION="2022.3.62f2"
SRC='/workspace/work/recomp/src/game/Schedule I_Data'
OUT='/workspace/work/recomp/mod/out/Schedule I_Data'
os.makedirs(OUT,exist_ok=True)
def levels(t):
    m=min(t['w'],t['h'])
    if t['readable'] or t['mips']<2 or t['images']!=1 or t['dim']!=2: return 0
    if tex.mip_size(t['fmt'],4,4) is None: return 0
    if m>=2048: return min(2,t['mips']-1)
    if m>=512: return 1
    return 0
stats=collections.Counter()
for name in sys.argv[1:]:
    env=UnityPy.load(os.path.join(SRC,name))
    sf=list(env.files.values())[0]
    resname=name+'.resS'
    src_res=open(os.path.join(SRC,resname),'rb'); mm=mmap.mmap(src_res.fileno(),0,access=mmap.ACCESS_READ)
    out_res=open(os.path.join(OUT,resname),'wb'); pos=0
    for o in env.objects:
        if o.type.name!='Texture2D': continue
        raw=bytes(o.get_raw_data()); t=tex.parse(raw)
        if t['ssize']==0 or not t['path'].endswith(resname.encode()):
            stats['inline_kept']+=1; continue
        data=mm[t['off']:t['off']+t['ssize']]
        n=levels(t); stats['bytes_in']+=len(data)
        if n:
            cut=0; w,h=t['w'],t['h']
            for i in range(n): cut+=tex.mip_size(t['fmt'],w,h); w//=2; h//=2
            per=t['size']
            if per!=len(data): stats['size_mismatch']+=1; n=0
        if n:
            data=data[cut:]; t['w']=max(1,t['w']>>n); t['h']=max(1,t['h']>>n); t['mips']-=n; t['size']=len(data); stats['reduced']+=1
        else: stats['kept']+=1
        pad=(-pos)%16; out_res.write(b'\0'*pad); pos+=pad
        t['off']=pos; t['ssize']=len(data); out_res.write(data); pos+=len(data); stats['bytes_out']+=len(data)
        o.set_raw_data(tex.build(t))
    out_res.close()
    open(os.path.join(OUT,name),'wb').write(sf.save())
    print(name,dict(stats),flush=True)
print(json.dumps({k:(round(v/1e6,1) if 'bytes' in k else v) for k,v in stats.items()}))
