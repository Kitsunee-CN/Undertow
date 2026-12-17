package dev.undertow.ambient;

import java.nio.file.Files;
import java.nio.file.Path;
import static dev.undertow.ambient.AmbientOptions.Key.*;

public final class AmbientOptionsTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory(Path.of("."),"ambient-options-");
        Path file=dir.resolve("settings.properties");
        try {
            AmbientOptions defaults=new AmbientOptions();
            assert AmbientOptions.load(file).matches(defaults);
            AmbientOptions draft=defaults.copy();
            assert draft.quality==2 && draft.mode==0 && draft.matches(defaults);
            draft.compatibility=true;
            assert !fog.active(draft) && quality.active(draft);
            assert !defaults.compatibility && !draft.matches(defaults);
            draft.silt=false;
            assert !quality.active(draft) && !walls.active(draft);
            assert !colors.active(draft) && !turbidity.active(draft);
            draft.breath=false;
            assert !mode.active(draft) && volume.active(draft);
            draft.heartbeat=false;assert !volume.active(draft);
            draft.enabled=false;
            for(var key:values())assert key.active(draft)==(key==enabled);
            for(var key:values()){
                int n=key.get(defaults);
                key.adjust(draft,0);
                assert key.get(draft)==key.min;
                key.adjust(draft,1);
                assert key.get(draft)==key.max;
                key.set(draft,n==key.min?key.max:key.min);
                assert key.get(draft)!=n;
            }
            assert draft.save(file);
            assert AmbientOptions.load(file).matches(draft);
            assert defaults.save(file) && AmbientOptions.load(file).matches(defaults);
            Files.writeString(file,"duration=9999\nlinger=true\ncurrent=true\nvolume=-1\nturbidity=130\nspread=42\nquality=bad\nnarrow=false\ncolors=unknown\n");
            var fixed=AmbientOptions.load(file);
            assert fixed.volume==0 && fixed.turbidity==1.3f;
            assert fixed.quality==2 && !fixed.narrow && fixed.colors;
            assert fixed.save(file);
            var clean=Files.readString(file);
            for(String old:new String[]{"duration","linger","current","spread"})
                assert !clean.contains(old+"=");
            assert AmbientOptions.load(file).matches(fixed);
            assert !fixed.save(file.resolve("invalid"));
            Files.writeString(file,"narrow=\\uZZZZ");
            assert AmbientOptions.load(file).matches(defaults);
        }finally{
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
        System.out.println("Ambient options passed: legacy migration, draft, constraints, file round-trip and invalid settings.");
    }
}
