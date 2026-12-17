package dev.undertow;

import dev.undertow.DiveRules.Key;
import dev.undertow.DiveRules.Preset;
import java.util.EnumMap;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** A local draft of the world's rules. Escape discards edits. */
final class DiveSettings extends Screen {
    private final DiveRules rules;
    private final String original;
    private final boolean editable;
    private final EnumMap<Key,ClickableWidget> controls=new EnumMap<>(Key.class);
    private ButtonWidget preset,save;
    private int left,right,top,col;

    DiveSettings(DiveRules rules,boolean editable) {
        super(tr("title"));
        this.rules=rules;
        this.original=rules.token();
        this.editable=editable;
    }

    private static Text tr(String id,Object... args) {
        return Text.translatable("undertow.settings."+id,args);
    }

    private Text label(Key key) {
        Object v=key.toggle()?tr(rules.on(key)?"on":"off"):key.format(rules.get(key));
        return tr(key.name(),v);
    }

    private final class RuleSlider extends SliderWidget {
        private final Key key;
        RuleSlider(Key key,int x,int y) {
            super(x,y,col,20,label(key),fraction(key));
            this.key=key;
        }
        @Override protected void updateMessage(){setMessage(label(key));}
        @Override protected void applyValue() {
            rules.set(key,key.min+(int)Math.round(value*(key.max-key.min)));
            changed();
        }
        void refresh(){value=fraction(key);updateMessage();}
    }

    private double fraction(Key key) {
        return (rules.get(key)-key.min)/(double)(key.max-key.min);
    }

    private ButtonWidget button(int x,int y,int w,Text text,Runnable action) {
        return addDrawableChild(ButtonWidget.builder(text,b->action.run()).dimensions(x,y,w,20).build());
    }

    private void control(Key key,int x,int y) {
        ClickableWidget field;
        if(key.toggle()) {
            field=button(x,top+y,col,label(key),()->{
                rules.set(key,1-rules.get(key));
                controls.get(key).setMessage(label(key));
                changed();
            });
        } else field=addDrawableChild(new RuleSlider(key,x,top+y));
        field.active=editable;
        field.setTooltip(Tooltip.of(tr("tip."+key.name())));
        controls.put(key,field);
    }

    private void changed() {
        preset.setMessage(tr("preset",tr("preset."+rules.presetName())));
        if(editable)save.active=!original.equals(rules.token());
    }

    private void refresh() {
        controls.forEach((k,field)->{
            if(field instanceof RuleSlider s)s.refresh();
            else field.setMessage(label(k));
        });
        changed();
    }

    private void cycle() {
        String selected=rules.presetName();
        Preset[] options=Preset.values();
        int next=0;
        for(Preset p:options)if(p.name().equals(selected))next=(p.ordinal()+1)%options.length;
        rules.preset(options[next]);
        refresh();
    }

    private void submit() {
        if(editable && client!=null && client.getNetworkHandler()!=null && !original.equals(rules.token()))
            client.getNetworkHandler().sendChatCommand("undertow config apply "+original+" "+rules.token());
        close();
    }

    @Override protected void init() {
        controls.clear();
        top=(height-230)/2;
        col=Math.min(184,(width-40)/2);
        left=width/2-col-5;
        right=width/2+5;
        preset=button(right,top+40,col,tr("difficulty"),this::cycle);
        preset.active=editable;
        preset.setTooltip(Tooltip.of(tr("tip.preset")));
        control(Key.lampFailure,left,40);
        control(Key.backupLamp,left,63);
        control(Key.demoLampFailure,left,86);
        control(Key.autoReel,left,125);
        control(Key.reelRadius,left,148);
        control(Key.catchUp,left,171);
        control(Key.snags,right,82);
        control(Key.snagChance,right,105);
        control(Key.snagSeconds,right,128);
        control(Key.struggleSilt,right,151);
        if(editable) {
            int third=(2*col-2)/3;
            button(left,top+202,third,tr("reset"),()->{rules.defaults();refresh();});
            button(width/2-third/2,top+202,third,tr("cancel"),this::close);
            save=button(right+col-third,top+202,third,tr("save"),this::submit);
        } else button(width/2-col/2,top+202,col,tr("close"),this::close);
        changed();
    }

    private void heading(DrawContext g,String id,int x,int y,int color) {
        g.fill(x,top+y,x+2,top+y+8,color);
        g.drawTextWithShadow(textRenderer,tr(id),x+6,top+y,color);
    }

    private String odds(int width) {
        int n=Snag.odds(width,rules.get(Key.snagChance),false);
        return (n%10==0?Integer.toString(n/10):n/10+"."+n%10)+"%";
    }

    @Override public void render(DrawContext g,int mouseX,int mouseY,float delta) {
        renderBackground(g);
        int end=right+col;
        g.fill(left-9,top,end+9,top+230,0xf0091923);
        g.fill(left-9,top,end+9,top+2,0xff66dbd5);
        g.fill(left,top+21,end,top+22,0xff24515b);
        g.fill(left,top+196,end,top+197,0xff24515b);
        g.drawTextWithShadow(textRenderer,getTitle(),left,top+8,0xffebfaf7);
        Text scope=tr(editable?"world":"readOnly");
        g.drawTextWithShadow(textRenderer,scope,end-textRenderer.getWidth(scope),top+8,0xff98b6c2);
        heading(g,"lighting",left,27,0xff8de8e1);
        heading(g,"line",left,112,0xfff7ca73);
        heading(g,"difficulty",right,27,0xff8de8e1);
        heading(g,"passage",right,69,0xfff7ca73);
        if(rules.on(Key.snags)) {
            g.drawCenteredTextWithShadow(textRenderer,tr("byWidth",odds(1),odds(2),odds(3)),right+col/2,top+175,0xffcce5e7);
            g.drawCenteredTextWithShadow(textRenderer,tr("sprint"),right+col/2,top+185,0xfff7ca73);
        } else g.drawCenteredTextWithShadow(textRenderer,tr("disabled"),right+col/2,top+180,0xff98b6c2);
        super.render(g,mouseX,mouseY,delta);
    }
}
