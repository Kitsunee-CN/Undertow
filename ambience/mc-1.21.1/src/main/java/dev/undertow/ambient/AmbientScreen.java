package dev.undertow.ambient;

import dev.undertow.ambient.AmbientOptions.Key;
import java.util.EnumMap;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Two pages share a local draft, including after a window resize. Escape discards the draft. */
public final class AmbientScreen extends Screen {
    private static final int TEAL=0xff7be2d7, GOLD=0xffffce81;
    private final AmbientOptions initial;
    private final Consumer<AmbientOptions> commit;
    private final EnumMap<Key,AbstractWidget> fields=new EnumMap<>(Key.class);
    private AmbientOptions draft;
    private boolean sediment;
    private Button save;
    private int top,left,right,col;

    public AmbientScreen(AmbientOptions current,Consumer<AmbientOptions> save) {
        super(tr("title"));
        initial=current.copy();
        draft=initial.copy();
        commit=save;
    }

    private static Component tr(String key,Object... args) {
        return Component.translatable("undertow_ambient.settings."+key,args);
    }
    private Component label(Key key) {
        int n=key.get(draft);
        Object value=key.toggle()?tr(n==1?"on":"off")
            :key.slider?n+"%"
            :tr(key.name()+"."+n);
        return tr(key.name(),value);
    }
    private final class Slider extends AbstractSliderButton {
        private final Key key;
        Slider(Key key,int x,int y){
            super(x,y,col,20,label(key),key.fraction(draft));
            this.key=key;
        }
        @Override protected void updateMessage(){setMessage(label(key));}
        @Override protected void applyValue(){
            key.adjust(draft,value);
            changed();
        }
        void sync(){value=key.fraction(draft);updateMessage();}
    }

    private Button button(int x,int y,int w,Component text,Runnable run) {
        return addRenderableWidget(Button.builder(text,b->run.run()).bounds(x,top+y,w,20).build());
    }
    private void field(Key key,int x,int row) {
        int y=62+row*23;
        AbstractWidget widget=key.slider?addRenderableWidget(new Slider(key,x,top+y))
            :button(x,y,col,label(key),()->{key.cycle(draft);refresh();});
        widget.setTooltip(Tooltip.create(tr("tip."+key.name())));
        fields.put(key,widget);
    }
    private void changed() {
        save.active=!initial.matches(draft);
    }
    private void refresh(){
        fields.forEach((key,widget)->{
            if(widget instanceof Slider s)s.sync();
            else widget.setMessage(label(key));
            widget.active=key.active(draft);
        });
        changed();
    }
    private void page(boolean sediment) {
        if(this.sediment!=sediment){
            this.sediment=sediment;
            rebuildWidgets();
        }
    }

    @Override protected void init() {
        fields.clear();
        top=(height-208)/2;
        col=Math.min(186,(width-40)/2);
        left=width/2-col-5;
        right=width/2+5;
        button(left,23,col,tr("ambience"),()->page(false));
        button(right,23,col,tr("sediment"),()->page(true));
        if(sediment){
            field(Key.silt,left,0);
            field(Key.walls,left,1);
            field(Key.turbidity,left,2);
            field(Key.fog,right,0);
            field(Key.colors,right,1);
            field(Key.quality,right,2);
        }else{
            field(Key.enabled,left,0);
            field(Key.narrow,left,1);
            field(Key.compatibility,left,2);
            field(Key.breath,right,0);
            field(Key.mode,right,1);
            field(Key.volume,right,2);
            field(Key.heartbeat,right,3);
        }
        int third=(2*col-2)/3;
        button(left,180,third,tr("reset"),()->{draft=new AmbientOptions();refresh();})
            .setTooltip(Tooltip.create(tr("tip.reset")));
        button(width/2-third/2,180,third,tr("cancel"),this::onClose);
        save=button(right+col-third,180,third,tr("save"),()->{commit.accept(draft.copy());onClose();});
        refresh();
    }

    private void heading(GuiGraphics g,String id,int x,int color) {
        g.fill(x,top+50,x+2,top+58,color);
        g.drawString(font,tr(id),x+6,top+50,color);
    }

    @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float delta) {
        super.renderBackground(g,mouseX,mouseY,delta);
        int end=right+col;
        g.fill(left-9,top,end+9,top+208,0xf3091923);
        g.fill(left-9,top,end+9,top+2,TEAL);
        int selected=sediment?right:left;
        g.fill(selected,top+43,selected+col,top+45,sediment?GOLD:TEAL);
        g.fill(left,top+174,end,top+175,0xff24515b);
        g.drawString(font,getTitle(),left,top+8,0xffebfaf7);
        Component scope=tr("scope");
        g.drawString(font,scope,end-font.width(scope),top+8,0xff98b6c2);
        heading(g,sediment?"disturbance":"visual",left,TEAL);
        heading(g,sediment?"appearance":"sound",right,GOLD);
        String hint=!draft.enabled?"offHint"
            :sediment?"swimHint"
            :draft.compatibility?"shaderHint":"localHint";
        g.drawCenteredString(font,tr(hint),width/2,top+159,0xffbed8dc);
    }
}
