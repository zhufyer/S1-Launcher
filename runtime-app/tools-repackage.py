import zstandard,tarfile,io,os,sys
OLD=b'/data/data/com.winlator'; NEW=b'/data/data/ir.zhufan.s1'
OLD2=b'/data/user/0/com.winlator'; NEW2=b'/data/user/0/ir.zhufan.s1'
assert len(OLD)==len(NEW) and len(OLD2)==len(NEW2)
base=sys.argv[1]
d=zstandard.ZstdDecompressor(); c=zstandard.ZstdCompressor(level=12, threads=2)
for root,_,fs in os.walk(os.path.join(base,'assets')):
  for f in fs:
    if not f.endswith('.tzst'): continue
    p=os.path.join(root,f)
    with open(p,'rb') as fh: data=d.stream_reader(fh).read()
    if OLD not in data and OLD.decode() not in data.decode('latin1'): continue
    src=tarfile.open(fileobj=io.BytesIO(data)); out=io.BytesIO()
    dst=tarfile.open(fileobj=out,mode='w',format=src.format)
    n=0
    for m in src.getmembers():
      if m.issym() or m.islnk():
        if 'com.winlator' in m.linkname: m.linkname=m.linkname.replace(OLD.decode(),NEW.decode()); n+=1
        dst.addfile(m)
      elif m.isfile():
        b=src.extractfile(m).read()
        if OLD in b or OLD2 in b: b=b.replace(OLD,NEW).replace(OLD2,NEW2); n+=1
        m.size=len(b); dst.addfile(m,io.BytesIO(b))
      else: dst.addfile(m)
    dst.close()
    with open(p,'wb') as fh: fh.write(c.compress(out.getvalue()))
    print('patched',p,n,flush=True)
for f in os.listdir(os.path.join(base,'jniLibs/arm64-v8a')):
  p=os.path.join(base,'jniLibs/arm64-v8a',f); b=open(p,'rb').read()
  if OLD in b or OLD2 in b:
    open(p,'wb').write(b.replace(OLD,NEW).replace(OLD2,NEW2)); print('patched',f,flush=True)
