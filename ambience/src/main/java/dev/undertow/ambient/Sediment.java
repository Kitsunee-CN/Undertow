package dev.undertow.ambient;

import java.util.Locale;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Optical palette for ordinary swimming. NONE is a solid clean boundary, null means no surface. */
public enum Sediment {
    NONE(0,0), MUD(1,0x876346), CLAY(1,0xc0c5cd), SOUL(.95,0x795849),
    SAND(.9,0xe6ce8f), RED(.9,0xc6784c), GRAVEL(.75,0xa39387),
    EARTH(.70,0x98613e), TUFF(.45,0x89927f), CHALK(.4,0xe1ddd4),
    STONE(.25,0xa8a598), SLATE(.2,0x74737e);
    public final float weight;
    public final int rgb;
    Sediment(double w,int color){weight=(float)w;rgb=color;}

    /** A literal namespace:path=material per line. The colon is part of the block ID. */
    public static Properties overrides(Path file) {
        var result=new Properties();
        try(var in=Files.newBufferedReader(file)){
            String line;
            while((line=in.readLine())!=null){
                line=line.strip();
                int at=line.indexOf('=');
                if(line.startsWith("#") || at<=0)continue;
                result.setProperty(line.substring(0,at).strip(),line.substring(at+1).strip());
            }
        }catch(IOException | SecurityException ignored){}
        return result;
    }

    public static Sediment identify(String id,boolean sand,boolean dirt,boolean stone,Properties overrides){
        String value=overrides.getProperty(id);
        if(value!=null)try{return valueOf(value.strip().toUpperCase(Locale.ROOT));}catch(IllegalArgumentException ignored){}
        String n=id.substring(id.indexOf(':')+1);
        if(n.contains("glass") || n.contains("metal") || n.contains("iron") || n.contains("copper")
                || n.contains("gold") || n.endsWith("_block") && !n.equals("grass_block") && !n.equals("mud_block"))return NONE;
        if(n.equals("soul_sand") || n.equals("soul_soil"))return SOUL;
        if(n.contains("gravel"))return GRAVEL;
        if(n.equals("mud") || n.equals("mud_block") || n.equals("muddy_mangrove_roots"))return MUD;
        if(n.equals("clay") || n.endsWith("_clay"))return CLAY;
        if(n.equals("red_sand") || n.endsWith("_red_sand"))return RED;
        if(sand || n.equals("sand") || n.endsWith("_sand"))return SAND;
        if(dirt || n.contains("dirt") || n.equals("grass_block") || n.contains("soil"))return EARTH;
        if(n.contains("tuff"))return TUFF;
        if(n.contains("calcite") || n.contains("chalk") || n.contains("limestone"))return CHALK;
        if(n.contains("deepslate") || n.contains("basalt"))return SLATE;
        if(stone || n.endsWith("stone") || n.contains("granite") || n.contains("diorite")
                || n.contains("andesite") || n.contains("dripstone") || n.endsWith("_ore"))return STONE;
        return NONE;
    }
}
