"""Build the full mod and its standalone client subset for every game target."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
import argparse, json, os, re, shutil, subprocess, sys, tempfile
from tools.toolchain import ROOT, OLDER, NEWER, Toolchain, jdk_path, classes_jar, checksum, run, remap

VERSION=(ROOT/"VERSION").read_text().strip()
if not re.fullmatch(r'\d+\.\d+\.\d+(?:-[a-z0-9.]+)?',VERSION):
    raise ValueError("Invalid VERSION")
TARGETS={"1201-fabric":(OLDER,"fabric"),"1211-fabric":(NEWER,"fabric"),"1211-neoforge":(NEWER,"neoforge")}
BUILD=ROOT/"build"
OUT=BUILD/"libs"

def classpath(paths):
    return os.pathsep.join(map(str,paths))

def compile_java(java,srcs,deps,out):
    out.mkdir(parents=True,exist_ok=True)
    sources=[f for path in srcs for f in sorted(path.rglob("*.java"))]
    if not sources: raise ValueError(f"Empty sources in {srcs}")
    args=[java,"-Duser.language=en","-cp",BUILD/"compiler","Compiler",
          classpath(deps) or str(out),out,*sources]
    if subprocess.call(list(map(str,args))): raise SystemExit("Compilation failed in "+str(out.name))

def resources(paths,old,lite):
    files={"LICENSE":(ROOT/"LICENSE").read_bytes()}
    for base in [*([ROOT/"resources"] if not lite else []),ROOT/"ambience/resources",*(p/"src/main/resources" for p in paths)]:
        for f in sorted(base.rglob("*")):
            if not f.is_file() or f.name.startswith('.'):continue
            name=f.relative_to(base).as_posix()
            data=f.read_bytes()
            if name.startswith('data/undertow/recipe/') and old:
                name=name.replace('/recipe/','/recipes/')
                recipe=json.loads(data)
                recipe["result"]["item"]=recipe["result"].pop("id")
                data=(json.dumps(recipe,indent=2,ensure_ascii=False)+"\n").encode()
            if name in ("fabric.mod.json","META-INF/neoforge.mods.toml"):
                data=data.replace(b"@VERSION@",VERSION.encode())
            if name.endswith(('.json','.mcmeta')): json.loads(data)
            if name in files: raise ValueError("Duplicate resource: "+name)
            files[name]=data
    # The client-only edition reuses the recording assets but no gameplay registrations.
    for sound in (ROOT/"resources/assets/undertow/sounds").glob("*.ogg"):
        if not sound.stem.startswith(("pulse","breath")):continue
        key="assets/undertow_ambient/sounds/"+sound.name
        files[key]=sound.read_bytes()
        if not lite:
            del files["assets/undertow/sounds/"+sound.name]
    if not lite:
        key="assets/undertow/sounds.json"
        files[key]=files[key].replace(b'"undertow:breath',b'"undertow_ambient:breath').replace(b'"undertow:pulse',b'"undertow_ambient:pulse')
    return files

def archive(path,files):
    with ZipFile(path,'w') as z:
        for name,data in sorted(files.items()):
            info=ZipInfo(name,(2020,1,1,0,0,0))
            info.compress_type=ZIP_DEFLATED
            info.external_attr=0o100644<<16
            z.writestr(info,data)
    with ZipFile(path) as z:
        if z.testzip():raise RuntimeError("Bad archive: "+str(path))

def test(java,roots,deps,work,extra=(),fabric=None):
    srcs=[p/"src/test/java" for p in roots if (p/"src/test/java").is_dir()]
    compile_java(java,srcs,deps,work)
    if fabric:
        env,jar,core,named=fabric
        prod=work.parent/"runtime-tests"
        remap(java,env.tr,work,prod,env.mapping,"named","intermediary",env.home/"named",named)
        work=prod
        deps=[jar,env.home/"client-inter.jar",env.home/"api-inter.jar",env.loader,env.mix,*env.deps,env.client]
    tests=[".".join(f.relative_to(src).with_suffix("").parts) for src in srcs for f in sorted(src.rglob('*Test.java'))]
    for name in tests:
        print("Testing",name,flush=True)
        run(java,"-ea","-Duser.language=en","-cp",classpath([work,*deps]),name,*extra)

def assemble(env,loader,core,stage,checks,lite=False):
    prefix="undertow-ambient" if lite else "undertow"
    print("Compiling",prefix,env.v,loader,flush=True)
    base=ROOT/("mc-"+env.v)
    roots=([base/"common"] if (base/"common").exists() else [])+[base/loader]
    amb=ROOT/"ambience"/("mc-"+env.v)
    roots=[amb,amb/"lite",amb/loader] if lite else [amb,*roots]
    tmp=stage/(prefix+"-"+env.v+"-"+loader)
    out=tmp/"named"
    compile_java(env.java,[p/"src/main/java" for p in roots],[core,*env.classpath(loader)],out)
    if loader=="fabric":
        env.production(out,tmp/"production")
        out=tmp/"production"
    files=resources(roots,env.old,lite)
    manifest="Manifest-Version: 1.0\r\nImplementation-Version: "+VERSION+"\r\n"
    manifest+="Fabric-Mapping-Namespace: intermediary" if loader=="fabric" else "FMLModType: MOD"
    files["META-INF/MANIFEST.MF"]=(manifest+"\r\n\r\n").encode()
    with ZipFile(core) as jar:
        for name in jar.namelist():
            if not lite or name.startswith("dev/undertow/ambient/"): files[name]=jar.read(name)
    for f in sorted(out.rglob("*.class")):
        name=f.relative_to(out).as_posix()
        if name in files: raise ValueError("Duplicate shared class: "+name)
        files[name]=f.read_bytes()
    metadata="fabric.mod.json" if loader=="fabric" else "META-INF/neoforge.mods.toml"
    if VERSION.encode() not in files[metadata]:raise ValueError("Missing release version")
    if "assets/undertow_ambient/icon.png" not in files:raise ValueError("Missing environment icon")
    if any(n.endswith(("/SiltField.class","/CloudBatch.class","/CloudRenderer.class","/sediment.png")) for n in files):
        raise ValueError("Obsolete persistent cloud content")
    if lite and any(n.startswith(("assets/undertow/","data/")) or (n.endswith(".class") and not n.startswith("dev/undertow/ambient/")) for n in files):
        raise ValueError("Gameplay content in client-only edition")
    path=stage/f"{prefix}-{VERSION}+mc{env.v}-{loader}.jar"
    archive(path,files)
    if checks and any((p/"src/test/java").is_dir() for p in roots):
        named=tmp/"named.jar"
        classes_jar(tmp/"named",named)
        runtime=(env,path,core,tmp/"named") if loader=="fabric" else None
        test(env.java,roots,[core,named,env.mc,*env.deps,env.client],tmp/"checks",[env.client],runtime)
    return path

def main():
    os.chdir(ROOT)
    parser=argparse.ArgumentParser()
    parser.add_argument("--test",action="store_true",help="Run shared and version-specific tests")
    parser.add_argument("--edition",choices=["all","ambient","full"],default="all")
    parser.add_argument("--target",choices=[*TARGETS,"all","core"],default="all")
    for name in ("libraries","cache","jdk17","jdk21"):parser.add_argument("--"+name)
    opt=parser.parse_args()
    config=json.loads(Path('local.json').read_bytes()) if Path('local.json').is_file() else {}
    for k in ("libraries","cache","jdk17","jdk21"):
        if getattr(opt,k):config[k]=getattr(opt,k)
    config.setdefault("libraries",os.getenv("MC_LIBRARIES",""))
    if not config["libraries"] and opt.target!="core":
        parser.error("Set --libraries or MC_LIBRARIES, or create local.json")
    selected=[pair for name,pair in TARGETS.items() if opt.target in ["all",name]]
    BUILD.mkdir(exist_ok=True)
    OUT.mkdir(exist_ok=True)
    java=jdk_path(config,17)
    (BUILD/'compiler').mkdir(exist_ok=True)
    run(java.with_name("javac"+java.suffix),"-proc:none","-d",BUILD/"compiler","tools/Compiler.java")
    with tempfile.TemporaryDirectory(dir=BUILD,prefix="stage-") as name:
        stage=Path(name)
        compile_java(java,[ROOT/"core/src/main/java",ROOT/"ambience/src/main/java"],[],stage/"core")
        core=stage/"shared.jar"
        classes_jar(stage/"core",core)
        if opt.test or opt.target=="core":test(java,[ROOT/"core",ROOT/"ambience"],[core],stage/"test")
        results=[]
        for v in dict.fromkeys(v for v,l in selected):
            env=Toolchain(config,v,(v,"fabric") in selected,(v,"neoforge") in selected)
            for version,loader in selected:
                if version!=v:continue
                for edition in ["ambient","full"]:
                    if opt.edition in ["all",edition]:
                        results.append(assemble(env,loader,core,stage,opt.test,edition=="ambient"))
        # Publish only after every selected target has built and passed its checks.
        for path in results:
            target=OUT/path.name
            path.replace(target)
            print("OK",target.name,checksum(target))
        if not results:print("Shared core passed")
if __name__=="__main__":main()
