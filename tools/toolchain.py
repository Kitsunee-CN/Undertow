"""Prepare the two name spaces without shipping Minecraft files in the project."""
from pathlib import Path as P
from zipfile import ZipFile, ZIP_DEFLATED
from io import BytesIO
import hashlib, json, os, re, subprocess, urllib.request, shutil

ROOT = P(__file__).resolve().parents[1]
MAVEN = "https://maven.fabricmc.net/net/fabricmc/"
CLIENT = "https://piston-data.mojang.com/v1/objects/"
OLDER = "1.20.1"
NEWER = "1.21.1"
LIBS = json.loads((ROOT/"tools/libraries.json").read_bytes())
# All network fallbacks have fixed versions and a pinned digest.
DATA = {
    OLDER: ("0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838", "56b71336d2b4fdffd197f56595b0da93e32a946f78f382a299b8f4b92758bb0f",
        "0.92.3+1.20.1", "6afc625670946c1ef6c77618bf686d893aea6d39ba190d4cdc4b2cd878421b4e",
        "caa3fd87dd353fc826a109a2d16f886d6519b47422e3a77cfa0ba8be5829a21e"),
    NEWER: ("30c73b1c5da787909b2f73340419fdf13b9def88", "499f6897d1837516680f3114072d8106e11c9adcd933fe5cf051b551089b0c99",
        "0.116.6+1.21.1", "cc531256ecce945b65b179bcedc45ca40b69d7364b95448d255270bb6fccaac8",
        "6059157dfb4a536ec151697004f74f6004b7d346b289c2f89849e0e585aa36fa")
}

def run(*cmd):
    subprocess.run(list(map(str,cmd)),check=True)

def checksum(file):
    return hashlib.sha256(file.read_bytes()).hexdigest()

def download(cache, filename, url, sha, fallback=None):
    file = cache/"downloads"/filename
    for path in (file, fallback):
        if path and path.is_file() and checksum(path)==sha:
            return path
    print("Fetching", filename, flush=True)
    content = urllib.request.urlopen(url,timeout=100).read()
    if hashlib.sha256(content).hexdigest()!=sha:
        raise RuntimeError("Checksum failed for "+filename)
    file.parent.mkdir(exist_ok=True,parents=True)
    file.write_bytes(content)
    return file

def extract_classes(jar,folder):
    with ZipFile(jar) as z:
        for entry in z.namelist():
            if entry.endswith(".class"):
                z.extract(entry,folder)

def classes_jar(folder,jar):
    with ZipFile(jar,"w") as z:
        for f in sorted(folder.rglob("*.class")):
            z.write(f,f.relative_to(folder))

def jdk_path(config,number):
    key="jdk"+str(number)
    home=config.get(key) or os.getenv("JAVA"+str(number)+"_HOME") or os.getenv("JAVA_HOME")
    exe="java.exe" if os.name=="nt" else "java"
    binary=P(home)/"bin"/exe if home else P(shutil.which("java") or "java")
    info=subprocess.check_output([binary,"-version"],stderr=subprocess.STDOUT,text=True)
    if not re.search(r'version "' + str(number) + r'[."]',info):
        raise RuntimeError(f"Set {key} in local.json to JDK {number}. Found {info.splitlines()[0]}")
    return binary

def remap(java,tr,src,out,mapping,frm,to,*classpath):
    out.mkdir(parents=True,exist_ok=True)
    run(java,"-Xmx1600m","-jar",tr,src,out,mapping,frm,to,*classpath,"--ignoreConflicts")

class Toolchain:
    def __init__(self,config,version,need_fabric=True,need_neo=True):
        self.v=version
        self.old=version==OLDER
        self.java=jdk_path(config,17 if self.old else 21)
        self.lib=lib=P(config['libraries']).resolve()
        self.cache=cache=P(config.get('cache',ROOT/'.cache')).resolve()
        self.home=home=cache/("maps-v1-"+version)
        self.mapping=home/"named.tiny"
        self.deps=[lib/x for x in LIBS[version]]
        self.neo=[]
        self.mc=home/"mc.jar" if self.old else lib/"net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-srg.jar"
        self.api=home/"api.jar"
        if need_neo and not self.old:
            self.neo=[lib/'net/neoforged'/f for f in [
                'neoforge/21.1.219/neoforge-21.1.219-client.jar',
                'neoforge/21.1.219/neoforge-21.1.219-universal.jar',
                'fancymodloader/loader/4.0.42/loader-4.0.42.jar',
                'bus/8.0.5/bus-8.0.5.jar','mergetool/2.0.0/mergetool-2.0.0-api.jar']]
        missing=[str(p) for p in self.deps+self.neo+([] if self.old else [self.mc]) if not p.is_file()]
        if missing:
            raise FileNotFoundError("Incomplete game libraries. Install the versions in README.md.\n"+"\n".join(missing))
        def fabric(path,digest):
            return download(cache,P(path).name,MAVEN+path,digest,lib/"net/fabricmc"/path)
        self.mix=fabric('sponge-mixin/0.15.4+mixin.0.8.7/sponge-mixin-0.15.4+mixin.0.8.7.jar',
            '4631f67da980ae2ac9e6e285a7df4680645e2f37a6a14acc775f97982162c2a2')
        sha,clienthash,api,apihash,interhash=DATA[version]
        self.client=download(cache,version+'/client.jar',CLIENT+sha+'/client.jar',clienthash)
        if not need_fabric: return
        self.loader=fabric('fabric-loader/0.16.10/fabric-loader-0.16.10.jar',
            '23557a7d6da3db971a6f9620cb62e7b6e6d1509f5138ebb87529877d2400e568')
        self.tr=fabric('tiny-remapper/0.10.3/tiny-remapper-0.10.3-fat.jar',
            '95cd1d91d13535d9a8fddfe81d07f19246ab7589fd39e55227441f8475a6713c')
        if all((home/p).is_file() for p in ['ready','api.jar','named.tiny','client-inter.jar']) and self.mc.is_file(): return
        print("Preparing Fabric",version,flush=True)
        inter=fabric(f'intermediary/{version}/intermediary-{version}.jar',interhash)
        api_jar=download(cache,version+'/fabric-api.jar',MAVEN+f'fabric-api/fabric-api/{api}/fabric-api-{api}.jar',apihash)
        home.mkdir(exist_ok=True,parents=True)
        (home/'ready').unlink(missing_ok=True)
        (home/'official.tiny').write_bytes(ZipFile(inter).read('mappings/mappings.tiny'))
        extract_classes(self.client,home/'official')
        def convert(src,dest,mapping,frm,to,*cp):
            remap(self.java,self.tr,home/src,home/dest,home/mapping,frm,to,*[home/p for p in cp])
        convert('official','inter','official.tiny','official','intermediary')
        classes_jar(home/'inter',home/'client-inter.jar')
        if self.old:
            yarn=fabric('yarn/1.20.1+build.10/yarn-1.20.1+build.10-v2.jar',
                '5444b470f35b892862908bb27314c0b5b325369fd60896d8d809e635d5371bea')
            self.mapping.write_bytes(ZipFile(yarn).read('mappings/mappings.tiny'))
            convert('inter','named','named.tiny','intermediary','named')
            classes_jar(home/'named',self.mc)
        else:
            buildmap(lib,inter,self.mapping)
            extract_classes(self.mc,home/'named')
        with ZipFile(api_jar) as bundle, ZipFile(home/'api-inter.jar','w',ZIP_DEFLATED) as api_out:
            for module in bundle.namelist():
                if not module.endswith('.jar'): continue
                with ZipFile(BytesIO(bundle.read(module))) as sub:
                    for entry in sub.namelist():
                        if entry.endswith('.class') and entry not in api_out.NameToInfo:
                            api_out.writestr(entry,sub.read(entry))
        extract_classes(home/'api-inter.jar',home/'apic')
        convert('apic','api','named.tiny','intermediary','named','inter')
        classes_jar(home/'api',self.api)
        (home/'ready').write_text(version)

    def classpath(self,loader):
        extra=[self.api,self.loader] if loader=='fabric' else self.neo
        return [*extra,self.mc,self.mix,*self.deps]

    def production(self,src,out):
        remap(self.java,self.tr,src,out,self.mapping,'named','intermediary',self.home/'named',self.home/'api')


def buildmap(lib,inter,output):
 lines=(lib/'net/minecraft/client/1.21.1/client-1.21.1-mappings.tsrg').read_text('utf8').splitlines()
 m={};obf={};bn={}
 for l in lines:
  if l.startswith((' ','#')):continue
  a,b=l[:-1].replace('.','/').split(' -> ')
  obf[a]=b;bn[b]=a
 t={'void':'V','int':'I','boolean':'Z','long':'J','char':'C','byte':'B','float':'F','double':'D','short':'S'}
 def desc(x):
  while x.endswith('[]'):return '['+desc(x[:-2])
  return t.get(x,'L'+obf.get(x,x)+';')
 for l in lines:
  if l.startswith('#'):continue
  if not l.startswith(' '):
   owner=l[:-1].replace('.','/').split(' -> ')[1];continue
  a,b=l.strip().replace('.','/').split(' -> ')
  ret,rest=a.split(' ');ret=desc(ret.split(':')[-1])
  if '(' in rest:
   meth,params=rest.split('(')
   d='('+''.join(map(desc,filter(None,params.split(')')[0].split(','))))+')'+ret
  else:meth,d=rest,ret
  m[owner,d,b]=meth
 interdata=ZipFile(inter).read('mappings/mappings.tiny').decode().splitlines()[1:]
 classes={l.split('\t')[1]:l.split('\t')[2] for l in interdata if l.startswith('CLASS')}
 md={tuple(v[1:4]):v[4] for v in map(lambda x:x.split('\t'),interdata) if len(v)==5}
 with open(output,'w',encoding='utf8',newline='\n') as out:
  print('v1','official','named','intermediary',sep='\t',file=out)
  for k in sorted(bn.keys()|classes.keys()):
   print('CLASS',k,bn.get(k,k),classes.get(k,k),sep='\t',file=out)
  for k in sorted(md.keys()):
   owner,d,b=k
   if b.startswith('<'):continue
   print('METHOD' if d.startswith('(') else 'FIELD',owner,d,b,m.get(k,b),md.get(k,b),sep='\t',file=out)
